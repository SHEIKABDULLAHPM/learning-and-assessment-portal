package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.AssessmentSlot;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentSlotRepository;
import com.miniprojects.learnandassessportal.repository.CourseEnrollmentRepository;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import com.miniprojects.learnandassessportal.util.AssessmentSlotTimeUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;

/**
 * Linux assessment environment manager.
 *
 * Each (student, assessment) pair gets an isolated container from the
 * {@code linux-assessment-systemd:latest} image (Ubuntu + systemd + a
 * passwordless-sudo {@code student} user). The student's terminal runs
 * commands inside that container through a long-lived {@code docker exec}
 * shell, so shell state (cwd, exported variables) persists between commands.
 *
 * Lifecycle:
 *   Assessment -> ensureEnvironment (container up) -> executeCommand (terminal)
 *   -> stopEnvironment (container removed) on finish/unmount, plus a periodic
 *   sweep that reclaims stale or orphaned environments.
 *
 * The Docker socket is mounted into the backend container, so these calls go
 * through the host Docker daemon via the {@code docker} CLI.
 */
@Service
public class LinuxEnvironmentService {

    private static final Logger log = LoggerFactory.getLogger(LinuxEnvironmentService.class);

    public static final String IMAGE = "linux-assessment-systemd:latest";
    static final String CONTAINER_PREFIX = "lap-linux-";

    private static final int COMMAND_TIMEOUT_SECONDS = 60;
    private static final int MAX_COMMAND_LENGTH = 4096;
    private static final long CONTAINER_START_TIMEOUT_MS = 45_000;
    private static final long SHELL_READY_TIMEOUT_MS = 10_000;
    private static final long MAX_BUFFER_CHARS = 1_000_000;
    private static final long STALE_AFTER_MINUTES = 30;
    private static final long POLL_INTERVAL_MS = 40;

    private static final Pattern BARE_CD = Pattern.compile("cd(?:\\s+[^;&|<>]+)?");

    private final AssessmentRepository assessmentRepository;
    private final CourseEnrollmentRepository courseEnrollmentRepository;
    private final AssessmentSlotRepository slotRepository;
    private final UserRepository userRepository;

    /** Shell session per assessment:user. */
    private final Map<String, ShellSession> sessions = new ConcurrentHashMap<>();
    /** Container name -> last activity instant (used by the sweep). */
    private final Map<String, Instant> lastActivity = new ConcurrentHashMap<>();

    public LinuxEnvironmentService(AssessmentRepository assessmentRepository,
                                   CourseEnrollmentRepository courseEnrollmentRepository,
                                   AssessmentSlotRepository slotRepository,
                                   UserRepository userRepository) {
        this.assessmentRepository = assessmentRepository;
        this.courseEnrollmentRepository = courseEnrollmentRepository;
        this.slotRepository = slotRepository;
        this.userRepository = userRepository;
    }

    // ─── Public API ───────────────────────────────────────────────

    /**
     * Starts (or reuses) the isolated Linux environment for a student and
     * waits until it is ready to accept commands.
     */
    public Map<String, Object> ensureEnvironment(Long assessmentId, Integer userId) {
        validateStudentAccess(assessmentId, userId);
        String name = containerName(assessmentId, userId);
        startContainerIfNeeded(name);
        waitForExecReady(name);
        touch(name);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("running", true);
        result.put("containerName", name);
        result.put("image", IMAGE);
        result.put("user", "student");
        result.put("workdir", "/home/student");
        return result;
    }

    /**
     * Runs a single command line inside the student's persistent shell and
     * returns its output, exit code and current working directory.
     */
    public Map<String, Object> executeCommand(Long assessmentId, Integer userId, String command) {
        validateStudentAccess(assessmentId, userId);
        if (command == null) command = "";
        command = command.trim();
        if (command.isEmpty()) {
            return commandResult(assessmentId, userId, "", 0, null, false);
        }
        if (command.length() > MAX_COMMAND_LENGTH) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Command too long (max " + MAX_COMMAND_LENGTH + " characters)");
        }
        if (command.indexOf('\n') >= 0 || command.indexOf('\r') >= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "One command per line");
        }

        if ("exit".equals(command) || "logout".equals(command) || "quit".equals(command)) {
            return commandResult(assessmentId, userId,
                    "Use the Restart button (or save & submit) to leave the environment.", 0, null, false);
        }

        String name = containerName(assessmentId, userId);
        String key = sessionKey(assessmentId, userId);
        ShellSession session = sessions.get(key);
        if (session == null || !session.alive.get()) {
            if (session != null) closeQuietly(session);
            if (!isContainerRunning(name)) {
                // Container was removed (finish/cleanup) — bring it back for this command.
                startContainerIfNeeded(name);
                waitForExecReady(name);
            }
            try {
                session = startShell(name);
            } catch (IOException e) {
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                        "Could not start the Linux environment shell: " + e.getMessage());
            }
            sessions.put(key, session);
        }

        String nonce = randomHex(10);
        String doneMarker = "__LAP_DONE_" + nonce + "__";
        String pwdMarker = "__LAP_PWD_" + nonce + "__";
        StringBuilder send = new StringBuilder();
        if (BARE_CD.matcher(command).matches()) {
            // Bare cd runs directly in the persistent shell so it persists.
            send.append(command).append('\n');
            send.append("RC=$?\n");
            send.append("echo ").append(pwdMarker).append("$(pwd)\n");
            send.append("echo ").append(doneMarker).append("$RC\n");
        } else {
            // Everything else runs under a hard timeout wrapper.
            send.append("timeout ").append(COMMAND_TIMEOUT_SECONDS).append("s bash -c '")
                    .append(shellEscape(command)).append("'\n");
            send.append("echo ").append(doneMarker).append("$?\n");
        }

        ExecOutput out;
        synchronized (session.lock) {
            clearBuffers(session);
            try {
                session.stdin.write(send.toString().getBytes(StandardCharsets.UTF_8));
                session.stdin.flush();
            } catch (IOException e) {
                closeQuietly(session);
                sessions.remove(key, session);
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                        "Terminal session lost. Please retry the command.");
            }
            out = awaitDone(session, doneMarker, pwdMarker);
        }
        if (out.timedOut) {
            // The timeout wrapper should normally handle hangs; this is the
            // backstop for a wedged shell — drop the session, it restarts next time.
            closeQuietly(session);
            sessions.remove(key, session);
            throw new ResponseStatusException(HttpStatus.GATEWAY_TIMEOUT,
                    "Command timed out after " + COMMAND_TIMEOUT_SECONDS + "s — the environment session was reset. Please retry.");
        }
        touch(name);
        return commandResult(assessmentId, userId, out.output, out.exitCode, out.cwd, false);
    }

    public Map<String, Object> getStatus(Long assessmentId, Integer userId) {
        String name = containerName(assessmentId, userId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("assessmentId", assessmentId);
        result.put("running", isContainerRunning(name));
        result.put("containerName", name);
        result.put("image", IMAGE);
        return result;
    }

    /** Stops the environment: kills the shell and removes the container. */
    public void stopEnvironment(Long assessmentId, Integer userId) {
        String key = sessionKey(assessmentId, userId);
        ShellSession session = sessions.remove(key);
        if (session != null) closeQuietly(session);
        String name = containerName(assessmentId, userId);
        lastActivity.remove(name);
        try {
            docker(List.of("docker", "rm", "-f", name), 30);
        } catch (Exception e) {
            log.warn("Failed to remove Linux environment {}: {}", name, e.getMessage());
        }
    }

    /**
     * Reclaims environments that are no longer needed: assessments that ended
     * or disappeared, or sessions idle for over {@value #STALE_AFTER_MINUTES}
     * minutes. Runs every 10 minutes.
     */
    @Scheduled(fixedDelay = 600_000, initialDelay = 300_000)
    public void sweepStaleEnvironments() {
        Map<String, String> r;
        try {
            r = docker(List.of("docker", "ps", "-a", "--filter", "name=" + CONTAINER_PREFIX,
                    "--format", "{{.Names}}\t{{.Status}}"), 30);
        } catch (Exception e) {
            return;
        }
        if (!"0".equals(r.get("exit"))) return;
        Instant now = Instant.now();
        for (String line : r.get("out").split("\n")) {
            if (line.isBlank()) continue;
            String name = line.split("\t")[0];
            if (!name.startsWith(CONTAINER_PREFIX)) continue;
            Long assessmentId;
            Integer userId;
            try {
                String[] parts = name.substring(CONTAINER_PREFIX.length()).split("-");
                assessmentId = Long.parseLong(parts[0]);
                userId = Integer.parseInt(parts[1]);
            } catch (Exception e) {
                assessmentId = null;
                userId = null;
            }
            boolean ended = assessmentId == null
                    || !assessmentRepository.existsById(assessmentId)
                    || assessmentRepository.findById(assessmentId)
                            .map(a -> a.getStatus() != Assessment.AssessmentStatus.SCHEDULED)
                            .orElse(true);
            boolean stale = lastActivity.getOrDefault(name, Instant.EPOCH)
                    .isBefore(now.minusSeconds(STALE_AFTER_MINUTES * 60));
            if (ended || stale) {
                log.info("Sweeping stale Linux environment {} (ended={}, stale={})", name, ended, stale);
                if (userId != null) {
                    ShellSession session = sessions.remove(sessionKey(assessmentId, userId));
                    if (session != null) closeQuietly(session);
                }
                lastActivity.remove(name);
                try {
                    docker(List.of("docker", "rm", "-f", name), 30);
                } catch (Exception e) {
                    log.warn("Sweep failed to remove {}: {}", name, e.getMessage());
                }
            }
        }
    }

    // ─── Access validation (mirrors the existing assessment slot rules) ──

    private void validateStudentAccess(Long assessmentId, Integer userId) {
        Assessment assessment = assessmentRepository.findById(assessmentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Assessment not found"));
        if (!"linux".equals(determineAssessmentKind(assessment))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "This assessment does not use a Linux environment");
        }
        User student = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Student not found"));
        if (student.getRole() != User.Role.STUDENT) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Student role required");
        }
        if (assessment.getCourse() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Assessment is not linked to a course");
        }
        if (!courseEnrollmentRepository.existsByCourse_CourseIdAndStudent_UserId(
                assessment.getCourse().getCourseId(), userId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not enrolled in this course");
        }
        enforceSlotTime(assessment, userId);
    }

    private void enforceSlotTime(Assessment assessment, Integer userId) {
        List<AssessmentSlot.SlotStatus> activeStatuses = List.of(
                AssessmentSlot.SlotStatus.BOOKED,
                AssessmentSlot.SlotStatus.CONFIRMED,
                AssessmentSlot.SlotStatus.IN_PROGRESS);
        AssessmentSlot slot = slotRepository
                .findTopByAssessment_AssessmentIdAndStudent_UserIdAndSlotDateAndStatusIn(
                        assessment.getAssessmentId(), userId, AssessmentSlotTimeUtil.today(), activeStatuses)
                .orElse(null);
        if (slot == null || assessment.getSlotStartHour() == null) {
            return;
        }
        int slotMinutes = assessment.getDurationMinutes() != null && assessment.getDurationMinutes() > 0
                ? assessment.getDurationMinutes() : 60;
        LocalTime slotEnd = slot.getSlotTime().plusMinutes(slotMinutes);
        boolean wrapsMidnight = slotEnd.isBefore(slot.getSlotTime()) || slotEnd.equals(slot.getSlotTime());
        if (!wrapsMidnight && AssessmentSlotTimeUtil.now().isAfter(slotEnd)) {
            slot.setStatus(AssessmentSlot.SlotStatus.COMPLETED);
            slotRepository.save(slot);
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Exam slot has ended. Submission is closed.");
        }
    }

    private String determineAssessmentKind(Assessment assessment) {
        String category = assessment.getCategory() != null ? assessment.getCategory().getName().toLowerCase() : "";
        String type = assessment.getType() != null ? assessment.getType().getName().toLowerCase() : "";
        if (category.contains("mcq") || category.contains("objective") || category.contains("multiple choice")
                || type.contains("mcq") || type.contains("objective") || type.contains("multiple choice")) {
            return "mcq";
        }
        if (category.contains("linux") || type.contains("linux")
                || type.contains("command line") || type.contains("system administration")) {
            return "linux";
        }
        return "coding";
    }

    // ─── Container lifecycle ──────────────────────────────────────

    private void startContainerIfNeeded(String name) {
        if (isContainerRunning(name)) return;
        if (containerExists(name)) {
            try {
                docker(List.of("docker", "rm", "-f", name), 30);
            } catch (Exception e) {
                log.warn("Could not remove stale container {}: {}", name, e.getMessage());
            }
        }
        docker(List.of("docker", "run", "-d", "--name", name,
                "--privileged", "--cgroupns=host",
                "-v", "/sys/fs/cgroup:/sys/fs/cgroup:rw",
                IMAGE), 120);
        log.info("Started Linux environment container {}", name);
    }

    private boolean containerExists(String name) {
        try {
            Map<String, String> r = docker(List.of("docker", "ps", "-a",
                    "--filter", "name=^/" + name + "$", "--format", "{{.Names}}"), 20);
            return "0".equals(r.get("exit")) && r.get("out").contains(name);
        } catch (Exception e) {
            return false;
        }
    }

    private boolean isContainerRunning(String name) {
        try {
            Map<String, String> r = docker(List.of("docker", "inspect", "-f", "{{.State.Running}}", name), 20);
            return "0".equals(r.get("exit")) && "true".equals(r.get("out"));
        } catch (Exception e) {
            return false;
        }
    }

    private void waitForExecReady(String name) {
        long deadline = System.currentTimeMillis() + CONTAINER_START_TIMEOUT_MS;
        while (System.currentTimeMillis() < deadline) {
            try {
                Map<String, String> r = docker(List.of("docker", "exec", name, "/bin/true"), 20);
                if ("0".equals(r.get("exit"))) return;
            } catch (Exception ignored) {
                // container still starting
            }
            sleep(1000);
        }
        throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "Linux environment did not become ready in time");
    }

    // ─── Persistent shell ─────────────────────────────────────────

    private ShellSession startShell(String containerName) throws IOException {
        ProcessBuilder pb = new ProcessBuilder(
                "docker", "exec", "-i", "-u", "student", "-w", "/home/student",
                containerName, "/bin/bash");
        pb.redirectErrorStream(false);
        Process process = pb.start();
        ShellSession session = new ShellSession(process);

        Thread outThread = new Thread(() -> readLoop(session, session.stdinReader, session.stdoutBuf),
                "lap-shell-out-" + containerName);
        Thread errThread = new Thread(() -> readLoop(session, session.stderrReader, session.stderrBuf),
                "lap-shell-err-" + containerName);
        outThread.setDaemon(true);
        errThread.setDaemon(true);
        outThread.start();
        errThread.start();

        // Handshake: make sure bash is actually responding before use.
        String nonce = randomHex(6);
        String readyMarker = "__LAP_READY_" + nonce + "__";
        session.stdin.write(("echo " + readyMarker + "\n").getBytes(StandardCharsets.UTF_8));
        session.stdin.flush();
        long deadline = System.currentTimeMillis() + SHELL_READY_TIMEOUT_MS;
        while (System.currentTimeMillis() < deadline) {
            synchronized (session.stdoutBuf) {
                if (session.stdoutBuf.toString().contains(readyMarker)) {
                    session.stdoutBuf.setLength(0);
                    return session;
                }
            }
            sleep(50);
        }
        closeQuietly(session);
        throw new IOException("shell handshake timed out");
    }

    private void readLoop(ShellSession session, BufferedReader reader, StringBuilder buffer) {
        try {
            String line;
            while ((line = reader.readLine()) != null) {
                synchronized (buffer) {
                    appendCapped(buffer, line);
                }
            }
        } catch (IOException ignored) {
            // stream closed
        } finally {
            session.alive.set(false);
        }
    }

    private ExecOutput awaitDone(ShellSession session, String doneMarker, String pwdMarker) {
        long deadline = System.currentTimeMillis() + (COMMAND_TIMEOUT_SECONDS + 20) * 1000L;
        int exitCode = -1;
        String cwd = null;
        StringBuilder out = new StringBuilder();
        List<String> consumed = new ArrayList<>();
        boolean done = false;
        while (System.currentTimeMillis() < deadline && !done) {
            consumed.clear();
            List<String> lines;
            synchronized (session.stdoutBuf) {
                lines = splitLines(session.stdoutBuf.toString());
            }
            for (String line : lines) {
                consumed.add(line);
                int didx = line.indexOf(doneMarker);
                if (didx >= 0) {
                    String before = line.substring(0, didx);
                    if (!before.isEmpty()) appendCapped(out, before);
                    exitCode = parseExitCode(line, doneMarker);
                    done = true;
                    break;
                }
                int pidx = line.indexOf(pwdMarker);
                if (pidx >= 0) {
                    cwd = line.substring(pidx + pwdMarker.length()).trim();
                    continue;
                }
                appendCapped(out, line);
            }
            if (!done && !session.alive.get()) {
                break; // shell exited before completing
            }
            if (!done) {
                synchronized (session.stdoutBuf) {
                    removeConsumed(session.stdoutBuf, consumed);
                }
                sleep(POLL_INTERVAL_MS);
            }
        }
        synchronized (session.stdoutBuf) {
            removeConsumed(session.stdoutBuf, consumed);
            session.stdoutBuf.setLength(0);
        }
        if (!done) {
            return new ExecOutput(out.toString(), exitCode, cwd, true);
        }
        // Small grace so trailing stderr is captured.
        sleep(150);
        synchronized (session.stderrBuf) {
            if (session.stderrBuf.length() > 0) {
                appendCapped(out, session.stderrBuf.toString());
                session.stderrBuf.setLength(0);
            }
        }
        return new ExecOutput(out.toString(), exitCode, cwd, false);
    }

    private static List<String> splitLines(String text) {
        List<String> lines = new ArrayList<>();
        int start = 0;
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) == '\n') {
                lines.add(text.substring(start, i));
                start = i + 1;
            }
        }
        if (start < text.length()) {
            lines.add(text.substring(start));
        }
        return lines;
    }

    /** Removes the first {@code consumed.size()} lines from the buffer (best-effort prefix match). */
    private static void removeConsumed(StringBuilder buffer, List<String> consumed) {
        if (consumed.isEmpty()) return;
        StringBuilder rebuilt = new StringBuilder();
        int matched = 0;
        int idx = 0;
        while (idx < buffer.length() && matched < consumed.size()) {
            int nl = buffer.indexOf("\n", idx);
            String line = nl < 0 ? buffer.substring(idx) : buffer.substring(idx, nl);
            if (consumed.get(matched).equals(line)) {
                matched++;
                idx = nl < 0 ? buffer.length() : nl + 1;
            } else {
                break;
            }
        }
        if (matched > 0) {
            rebuilt.append(buffer.substring(idx));
            buffer.setLength(0);
            buffer.append(rebuilt);
        }
    }

    private static int parseExitCode(String line, String doneMarker) {
        int idx = line.indexOf(doneMarker);
        if (idx < 0) return -1;
        String rest = line.substring(idx + doneMarker.length());
        StringBuilder digits = new StringBuilder();
        for (char c : rest.toCharArray()) {
            if (Character.isDigit(c)) {
                digits.append(c);
            } else {
                break;
            }
        }
        try {
            return digits.length() > 0 ? Integer.parseInt(digits.toString()) : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static void appendCapped(StringBuilder buffer, String text) {
        if (text == null || text.isEmpty()) return;
        buffer.append(text).append('\n');
        int overflow = buffer.length() - (int) MAX_BUFFER_CHARS;
        if (overflow > 0) {
            buffer.delete(0, overflow);
            buffer.insert(0, "... [output truncated] ...\n");
        }
    }

    private static void clearBuffers(ShellSession session) {
        synchronized (session.stdoutBuf) {
            session.stdoutBuf.setLength(0);
        }
        synchronized (session.stderrBuf) {
            session.stderrBuf.setLength(0);
        }
    }

    private static void closeQuietly(ShellSession session) {
        try {
            session.process.destroyForcibly();
        } catch (Exception ignored) {
        }
        try {
            session.stdin.close();
        } catch (Exception ignored) {
        }
    }

    // ─── Docker CLI helper ────────────────────────────────────────

    private Map<String, String> docker(List<String> args, long timeoutSeconds) {
        try {
            ProcessBuilder pb = new ProcessBuilder(args);
            pb.redirectErrorStream(true);
            Process process = pb.start();
            String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
            if (!process.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                throw new IOException("docker command timed out: " + args.get(0));
            }
            Map<String, String> result = new LinkedHashMap<>();
            result.put("exit", String.valueOf(process.exitValue()));
            result.put("out", output);
            return result;
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Linux environment backend is unavailable: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Interrupted while managing environment");
        }
    }

    // ─── Helpers ──────────────────────────────────────────────────

    private Map<String, Object> commandResult(Long assessmentId, Integer userId, String output,
                                              int exitCode, String cwd, boolean timedOut) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("output", output);
        result.put("exitCode", exitCode);
        result.put("cwd", cwd);
        result.put("timedOut", timedOut);
        return result;
    }

    static String containerName(Long assessmentId, Integer userId) {
        return CONTAINER_PREFIX + assessmentId + "-" + userId;
    }

    private static String sessionKey(Long assessmentId, Integer userId) {
        return assessmentId + ":" + userId;
    }

    private static String randomHex(int length) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < length; i++) {
            sb.append(Integer.toHexString((int) (Math.random() * 16)));
        }
        return sb.toString();
    }

    /** Single-quotes a command for the `timeout ... bash -c '...'` wrapper. */
    private static String shellEscape(String command) {
        return command.replace("'", "'\\''");
    }

    private void touch(String containerName) {
        lastActivity.put(containerName, Instant.now());
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    // ─── Session state ────────────────────────────────────────────

    private static final class ShellSession {
        final Process process;
        final OutputStream stdin;
        final BufferedReader stdinReader;
        final BufferedReader stderrReader;
        final StringBuilder stdoutBuf = new StringBuilder();
        final StringBuilder stderrBuf = new StringBuilder();
        final Object lock = new Object();
        final AtomicBoolean alive = new AtomicBoolean(true);

        ShellSession(Process process) {
            this.process = process;
            InputStream in = process.getInputStream();
            InputStream err = process.getErrorStream();
            this.stdin = process.getOutputStream();
            this.stdinReader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            this.stderrReader = new BufferedReader(new InputStreamReader(err, StandardCharsets.UTF_8));
        }
    }

    private static final class ExecOutput {
        final String output;
        final int exitCode;
        final String cwd;
        final boolean timedOut;

        ExecOutput(String output, int exitCode, String cwd, boolean timedOut) {
            this.output = output;
            this.exitCode = exitCode;
            this.cwd = cwd;
            this.timedOut = timedOut;
        }
    }
}
