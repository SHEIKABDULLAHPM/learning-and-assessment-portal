package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.BookingSlot;
import com.miniprojects.learnandassessportal.model.StudentBooking;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentSectionRepository;
import com.miniprojects.learnandassessportal.repository.StudentBookingRepository;
import com.miniprojects.learnandassessportal.repository.CourseEnrollmentRepository;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import java.time.LocalDateTime;
import com.miniprojects.learnandassessportal.util.AssessmentSlotTimeUtil;
import com.miniprojects.learnandassessportal.util.QuestionFormatResolver;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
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
 *   Assessment -> start (container up, bounded wait) -> executeCommand (terminal)
 *   -> stopEnvironment (container removed) on finish/unmount, plus a periodic
 *   sweep that reclaims stale or orphaned environments.
 *
 * Container startup is a separate step from command execution: /start creates
 * (or reuses) the container and waits until it accepts {@code docker exec};
 * /exec reuses the persistent shell and never blocks on a fresh container
 * create (it reports {@code needsStart} if the container is gone). Every docker
 * call is bounded by an enforced timeout, so a slow or failed Docker daemon
 * surfaces a clear error instead of hanging the terminal request.
 *
 * The Docker socket is mounted into the backend container, so these calls go
 * through the host Docker daemon via the {@code docker} CLI.
 */
@Service
public class LinuxEnvironmentService {

    private static final Logger log = LoggerFactory.getLogger(LinuxEnvironmentService.class);

    public static final String IMAGE = "linux-assessment-systemd:latest";
    static final String CONTAINER_PREFIX = "lap-linux-";
    /** Per-environment network prefix; see {@link #networkName(String)}. */
    static final String NETWORK_PREFIX = "lap-linux-net-";

    private static final int COMMAND_TIMEOUT_SECONDS = 60;
    /** Bound for the {@code timeout} wrapper applied to finish-time marked-sheet evaluation. */
    private static final int MARKED_SHEET_TIMEOUT_SECONDS = 120;
    private static final int MAX_COMMAND_LENGTH = 4096;
    /** How long {@code docker run} may take (covers a first-time image pull from a registry). */
    private static final long DOCKER_RUN_TIMEOUT_SECONDS = 60;
    /** Default bound for short docker calls (inspect / ps / exec / rm). */
    private static final long DOCKER_OP_TIMEOUT_SECONDS = 10;
    private static final long SHELL_READY_TIMEOUT_MS = 10_000;
    private static final long MAX_BUFFER_CHARS = 1_000_000;
    private static final long STALE_AFTER_MINUTES = 30;
    private static final long POLL_INTERVAL_MS = 40;

    private static final Pattern BARE_CD = Pattern.compile("cd(?:\\s+[^;&|<>]+)?");

    private final AssessmentRepository assessmentRepository;
    private final CourseEnrollmentRepository courseEnrollmentRepository;
    private final StudentBookingRepository studentBookingRepository;
    private final UserRepository userRepository;
    private final AssessmentSectionRepository sectionRepository;

    /** Shell session per assessment:user. */
    private final Map<String, ShellSession> sessions = new ConcurrentHashMap<>();
    /** Container name -> last activity instant (used by the sweep). */
    private final Map<String, Instant> lastActivity = new ConcurrentHashMap<>();

    private final AssessmentAttendanceService assessmentAttendanceService;

    public LinuxEnvironmentService(AssessmentRepository assessmentRepository,
                                   CourseEnrollmentRepository courseEnrollmentRepository,
                                   StudentBookingRepository studentBookingRepository,
                                   UserRepository userRepository,
                                   AssessmentSectionRepository sectionRepository,
                                   AssessmentAttendanceService assessmentAttendanceService) {
        this.assessmentRepository = assessmentRepository;
        this.courseEnrollmentRepository = courseEnrollmentRepository;
        this.studentBookingRepository = studentBookingRepository;
        this.userRepository = userRepository;
        this.sectionRepository = sectionRepository;
        this.assessmentAttendanceService = assessmentAttendanceService;
    }

    // ─── Public API ───────────────────────────────────────────────

    /**
     * Starts (or reuses) the isolated Linux environment for a student.
     *
     * <p>Non-blocking by design: {@code docker run} returns as soon as the container
     * is created and the request completes immediately. Readiness is reported via
     * {@link #getStatus} (which probes {@code docker exec} once), so the terminal
     * can be rendered as soon as the request returns and poll for readiness while
     * the container boots — no more "environment waits 400000 ms then Unavailable".
     */
    public Map<String, Object> ensureEnvironment(Long assessmentId, Integer userId) {
        validateStudentAccess(assessmentId, userId);
        String name = containerName(assessmentId, userId);
        startContainerIfNeeded(name);
        touch(name);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("running", true);
        result.put("ready", isExecReady(name));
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
                // Container startup is a separate step (POST /start). Never block
                // command execution on a fresh container create; tell the terminal
                // to start the environment and retry the command instead.
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("needsStart", true);
                result.put("message", "Linux environment is not running — start it and retry the command.");
                return result;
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

    /**
     * Runs the assessment's marked sheet (bash) inside the student's container and
     * returns the captured output + exit code, or {@code null} when the environment
     * is not currently running (e.g. already stopped or never started). Used by
     * finish-time scoring of Linux questions.
     *
     * <p>The script is streamed to a fresh {@code bash -s} as the {@code student}
     * user (cwd {@code /home/student}) so it sees the filesystem state the student's
     * terminal session left behind. It is bounded by {@link #MARKED_SHEET_TIMEOUT_SECONDS}
     * via a {@code timeout} wrapper inside the container; the outer docker call is
     * bounded by the standard command timeout. Best-effort: a missing container
     * returns {@code null} so the caller can skip evaluation rather than fail the
     * student.
     */
    public Map<String, Object> runMarkedSheet(Long assessmentId, Integer userId, String script) {
        if (script == null || script.isBlank()) return null;
        String name = containerName(assessmentId, userId);
        if (!isContainerRunning(name)) return null;
        try {
            // Run the script exactly once: `bash -s` consumes the script from stdin
            // (piped below). The `-c` argument carries ONLY the timeout wrapper so
            // the script body is never re-executed as trailing `-c` lines (the old
            // construction appended the script after `bash -s`, running it twice).
            String wrapped = "timeout " + MARKED_SHEET_TIMEOUT_SECONDS + "s bash -s";
            Map<String, String> r = dockerWithStdin(List.of("docker", "exec", "-i",
                    "-u", "student", "-w", "/home/student", name, "/bin/bash", "-c", wrapped),
                    script.replaceAll("\r\n", "\n"), COMMAND_TIMEOUT_SECONDS + 30);
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("output", r.get("out") == null ? "" : r.get("out"));
            result.put("exitCode", r.get("exit") == null ? -1 : safeParseInt(r.get("exit")));
            return result;
        } catch (Exception e) {
            log.warn("runMarkedSheet failed for {}: {}", name, e.getMessage());
            return null;
        }
    }

    public Map<String, Object> getStatus(Long assessmentId, Integer userId) {
        validateStudentAccess(assessmentId, userId);
        String name = containerName(assessmentId, userId);
        boolean running = isContainerRunning(name);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("assessmentId", assessmentId);
        result.put("running", running);
        // /start is non-blocking now, so "running" is not "ready": probe once whether
        // the container actually accepts `docker exec` yet. The terminal polls this.
        result.put("ready", running && isExecReady(name));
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
        removeNetwork(name);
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
                removeNetwork(name);
            }
        }
    }

    // ─── Access validation (mirrors the existing assessment slot rules) ──

    private void validateStudentAccess(Long assessmentId, Integer userId) {
        Assessment assessment = assessmentRepository.findById(assessmentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Assessment not found"));
        if (!usesLinuxEnvironment(assessment)) {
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
        StudentBooking booking = enforceSlotTime(assessment, userId);
        // The Linux terminal is part of the assessment, so it must obey the same launch
        // gate as every other exam resource: instructor attendance is the single source of
        // truth. Without this, a booked student who is ABSENT (or not yet rolled call)
        // could open a root shell in the exam environment before being cleared to sit.
        // Deliberately gated on the SAME booking the slot window was validated against,
        // so a concurrent re-booking cannot slip a different seat between the two checks.
        assessmentAttendanceService.assertPresentForLaunch(booking);
    }

    /**
     * Enforces the active-booking + slot-window rule and returns the booking it validated,
     * so callers can gate further decisions on the same row instead of re-querying.
     */
    private StudentBooking enforceSlotTime(Assessment assessment, Integer userId) {
        StudentBooking booking = studentBookingRepository
                .findActiveBooking(userId, assessment.getAssessmentId())
                .stream().findFirst().orElse(null);
        if (booking == null || booking.getSlot() == null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "No active booking for this assessment. Please book a slot first.");
        }
        BookingSlot bs = booking.getSlot();
        LocalDateTime nowDateTime = AssessmentSlotTimeUtil.nowDateTime();
        if (nowDateTime.isBefore(bs.getStartDateTime())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "You can only start the exam after the booking window opens at " + bs.getStartDateTime()
                            + ". Current time: " + nowDateTime);
        }
        if (nowDateTime.isAfter(bs.getEndDateTime())) {
            booking.setStatus(StudentBooking.BookingStatus.COMPLETED);
            booking.setUpdatedAt(nowDateTime);
            studentBookingRepository.save(booking);
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Exam slot has ended. Submission is closed.");
        }
        return booking;
    }
    /**
     * The container is a per-(assessment, student) resource, so the gate is "does this
     * assessment contain a Linux section at all" — the assessment itself being Linux, or
     * any one of its sections being Linux. This previously used the single
     * assessment-level format, which made a Linux section inside a mixed
     (Coding/MCQ-typed) assessment return 400 "This assessment does not use a Linux
     * environment" even though the assessment clearly did have one.
     */
    private boolean usesLinuxEnvironment(Assessment assessment) {
        if (assessment == null) return false;
        return QuestionFormatResolver.isLinuxCapable(assessment,
                this.sectionRepository.findByAssessment_AssessmentIdOrderByDisplayOrderAsc(assessment.getAssessmentId()));
    }

    // ─── Container lifecycle ──────────────────────────────────────

    private void startContainerIfNeeded(String name) {
        if (isContainerRunning(name)) return;
        if (containerExists(name)) {
            try {
                docker(List.of("docker", "rm", "-f", name), DOCKER_OP_TIMEOUT_SECONDS);
            } catch (Exception e) {
                log.warn("Could not remove stale container {}: {}", name, e.getMessage());
            }
        }
        // Isolated per-(assessment, student) container with CPU/memory/process
        // limits. Exec-time is bounded per command by the `timeout` wrapper in
        // executeCommand(). Fails fast (bounded `docker run`) instead of hanging.
        // The flag set lives in containerRunArgs() so the security posture is
        // unit-tested (see LinuxEnvironmentServiceTest).
        ensureNetwork(name);
        Map<String, String> run = docker(containerRunArgs(name), DOCKER_RUN_TIMEOUT_SECONDS);
        if (!"0".equals(run.get("exit"))) {
            log.warn("Could not start Linux environment container {}: {}", name, run.get("out"));
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Could not start the Linux environment: " + firstLine(run.get("out")));
        }
        log.info("Started Linux environment container {}", name);
    }

    /**
     * Docker arguments for a student's assessment container.
     *
     * <p><b>Security posture.</b> This container runs code the student fully
     * controls as a passwordless-root user inside it, so the host privilege it
     * carries IS the student's privilege. It is deliberately NOT
     * {@code --privileged}: a privileged container is handed every capability
     * plus the host's {@code /dev}, which let a student read the host's block
     * devices (verified: {@code /dev/nvme0n1} visible, ext4 superblock readable)
     * and therefore the host filesystem, the Docker volumes and every other
     * student's data. The capability set below is the minimum systemd needs to
     * boot in this image ({@code --privileged} is not required for that) and the
     * dangerous ones are dropped explicitly:
     * <ul>
     *   <li>{@code MKNOD} — without it a student cannot recreate the host block
     *       device nodes that are no longer exposed.</li>
     *   <li>{@code SYS_RAWIO} / {@code SYS_MODULE} / {@code SYS_BOOT} — no raw
     *       device I/O, no kernel module loading, no reboot.</li>
     * </ul>
     * <p><b>Network posture.</b> Each environment is attached to its OWN
     * user-defined network ({@link #networkName(String)}) instead of the shared
     * default bridge. Two consequences matter:
     * <ul>
     *   <li>Students cannot reach each other. On the default bridge every
     *       student container could connect to every other one — and each of
     *       them runs systemd plus sshd as passwordless root — so one candidate
     *       could log into a classmate's environment and read or alter their
     *       work mid-exam. A dedicated network has exactly one member.</li>
     *   <li>The platform's own services stay unreachable. The backend, MySQL and
     *       Judge0 live on the compose network (and publish on loopback only),
     *       and nothing joins this network, so a student shell has no route to
     *       them by name or address.</li>
     * </ul>
     * Internet egress is preserved (a user-defined bridge still masquerades),
     * because networking assessments need it. That egress is the documented
     * residual exposure, not this: the container keeps network egress so
     * networking assessments work, and the host cgroup tree is still mounted
     * read-write because this image's systemd refuses to start otherwise (a
     * denial-of-service surface, not a root escalation on cgroup v2). See the
     * audit report.
     */
    static List<String> containerRunArgs(String name) {
        return List.of("docker", "run", "-d", "--name", name,
                "--network", networkName(name),
                "--cgroupns=host",
                "--cap-add=SYS_ADMIN",
                "--cap-add=NET_ADMIN",
                "--cap-add=SYS_TIME",
                "--cap-add=CHOWN",
                "--cap-add=DAC_OVERRIDE",
                "--cap-add=SETUID",
                "--cap-add=SETGID",
                "--cap-add=KILL",
                "--cap-add=AUDIT_WRITE",
                "--cap-drop=MKNOD",
                "--cap-drop=SYS_RAWIO",
                "--cap-drop=SYS_MODULE",
                "--cap-drop=SYS_BOOT",
                "-v", "/sys/fs/cgroup:/sys/fs/cgroup:rw",
                "--tmpfs", "/run",
                "--tmpfs", "/run/lock",
                "--memory", "512m",
                "--cpus", "1.0",
                "--pids-limit", "512",
                IMAGE);
    }

    /**
     * Creates the environment's private network if it does not exist yet.
     * Best-effort: an existing network is the normal case after a restart, and a
     * failure here is reported by {@code docker run} itself rather than guessed at.
     */
    private void ensureNetwork(String containerName) {
        String network = networkName(containerName);
        try {
            Map<String, String> r = docker(List.of("docker", "network", "create", network),
                    DOCKER_OP_TIMEOUT_SECONDS);
            if (!"0".equals(r.get("exit"))
                    && !r.get("out").toLowerCase(java.util.Locale.ROOT).contains("already exists")) {
                log.warn("Could not create network {} for {}: {}", network, containerName,
                        firstLine(r.get("out")));
            }
        } catch (Exception e) {
            log.warn("Could not create network {} for {}: {}", network, containerName, e.getMessage());
        }
    }

    /** Removes an environment's private network (best-effort; the container is already gone). */
    private void removeNetwork(String containerName) {
        String network = networkName(containerName);
        try {
            docker(List.of("docker", "network", "rm", network), DOCKER_OP_TIMEOUT_SECONDS);
        } catch (Exception e) {
            log.debug("Could not remove network {}: {}", network, e.getMessage());
        }
    }

    private boolean containerExists(String name) {
        try {
            Map<String, String> r = docker(List.of("docker", "ps", "-a",
                    "--filter", "name=^/" + name + "$", "--format", "{{.Names}}"), DOCKER_OP_TIMEOUT_SECONDS);
            return "0".equals(r.get("exit")) && r.get("out").contains(name);
        } catch (Exception e) {
            return false;
        }
    }

    private boolean isContainerRunning(String name) {
        try {
            Map<String, String> r = docker(List.of("docker", "inspect", "-f", "{{.State.Running}}", name), DOCKER_OP_TIMEOUT_SECONDS);
            return "0".equals(r.get("exit")) && "true".equals(r.get("out"));
        } catch (Exception e) {
            return false;
        }
    }

    /** Single bounded probe: does the container accept {@code docker exec} yet? */
    private boolean isExecReady(String name) {
        try {
            Map<String, String> r = docker(List.of("docker", "exec", name, "/bin/true"), 5);
            return "0".equals(r.get("exit"));
        } catch (Exception e) {
            return false;
        }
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

    static int parseExitCode(String line, String doneMarker) {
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
        try {
            session.stdinReader.close();
        } catch (Exception ignored) {
        }
        try {
            session.stderrReader.close();
        } catch (Exception ignored) {
        }
    }

    // ─── Docker CLI helper ────────────────────────────────────────

    /**
     * Runs a docker CLI command with an enforced timeout. Output is drained on a
     * daemon thread while we wait, so a wedged docker daemon can never block the
     * HTTP request past {@code timeoutSeconds}. (The old implementation read the
     * process output synchronously BEFORE {@code waitFor}, so every docker call
     * could hang the terminal until the infra-level request timeout.)
     */
    private Map<String, String> docker(List<String> args, long timeoutSeconds) {
        return dockerWithStdin(args, null, timeoutSeconds);
    }

    /**
     * Like {@link #docker(List, long)} but streams {@code stdin} bytes to the child
     * process (used to feed a marked sheet to {@code bash -s}). The pipe is closed
     * before waiting, so bash reads EOF and runs the script to completion.
     */
    private Map<String, String> dockerWithStdin(List<String> args, String stdin, long timeoutSeconds) {
        try {
            ProcessBuilder pb = new ProcessBuilder(args);
            pb.redirectErrorStream(true);
            Process process = pb.start();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            Thread reader = new Thread(() -> {
                try (InputStream is = process.getInputStream()) {
                    is.transferTo(out);
                } catch (IOException ignored) {
                    // process was destroyed
                }
            }, "docker-read-" + args.get(0));
            reader.setDaemon(true);
            reader.start();
            if (stdin != null) {
                try (OutputStream os = process.getOutputStream()) {
                    os.write(stdin.getBytes(StandardCharsets.UTF_8));
                }
            } else {
                process.getOutputStream().close();
            }
            boolean finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS);
            if (!finished) {
                process.destroyForcibly();
                joinQuietly(reader);
                throw new IOException("docker command timed out after " + timeoutSeconds + "s: " + String.join(" ", args));
            }
            joinQuietly(reader);
            Map<String, String> result = new LinkedHashMap<>();
            result.put("exit", String.valueOf(process.exitValue()));
            result.put("out", out.toString(StandardCharsets.UTF_8).trim());
            return result;
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Docker operation failed: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Interrupted while managing the environment");
        }
    }

    private static int safeParseInt(String text) {
        try {
            return Integer.parseInt(text.trim());
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static void joinQuietly(Thread thread) {
        try {
            thread.join(2000);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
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

    /**
     * The dedicated network for one environment. Derived from the container name
     * so it is deterministic (an environment is re-created with the same network)
     * and unique per (assessment, student) pair.
     */
    static String networkName(String containerName) {
        return NETWORK_PREFIX + containerName.substring(CONTAINER_PREFIX.length());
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
    static String shellEscape(String command) {
        return command.replace("'", "'\\''");
    }

    /** First non-blank line of a docker error output (short, readable messages). */
    static String firstLine(String text) {
        if (text == null) return "";
        for (String line : text.split("\\n")) {
            if (!line.isBlank()) return line.trim();
        }
        return "";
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

        // Lifetime-bound to the shell process: these readers must stay open while the
        // terminal session lives (reader threads drain them continuously) and are closed
        // together with the process in closeQuietly(Session), which every teardown path
        // calls (stopEnvironment, command timeout/IO-error backstops, stale sweep).
        // try-with-resources here would kill the live terminal, so the resource-ownership
        // warning is suppressed narrowly for this constructor only.
        @SuppressWarnings("resource")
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
