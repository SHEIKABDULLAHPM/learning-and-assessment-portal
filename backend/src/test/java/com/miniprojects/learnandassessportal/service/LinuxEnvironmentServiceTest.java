package com.miniprojects.learnandassessportal.service;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Unit tests for the pure helpers of {@link LinuxEnvironmentService}
 * (container naming, done-marker parsing, shell escaping, error tidying).
 * The docker-backed integration paths are exercised by running the app with a
 * live Docker daemon; these tests lock the deterministic parsing/formatting.
 */
class LinuxEnvironmentServiceTest {

    @Test
    void containerNameIsDeterministicPerAssessmentAndStudent() {
        assertEquals("lap-linux-101-7", LinuxEnvironmentService.containerName(101L, 7));
        assertEquals("lap-linux-42-99", LinuxEnvironmentService.containerName(42L, 99));
    }

    @Test
    void parseExitCodeReadsDigitsAfterDoneMarker() {
        String marker = "__LAP_DONE_abc__";
        assertEquals(0, LinuxEnvironmentService.parseExitCode("output" + marker + "0", marker));
        assertEquals(42, LinuxEnvironmentService.parseExitCode(marker + "42", marker));
        assertEquals(2, LinuxEnvironmentService.parseExitCode(marker + "2 trailing text", marker));
        assertEquals(-1, LinuxEnvironmentService.parseExitCode("line without marker", marker));
        assertEquals(-1, LinuxEnvironmentService.parseExitCode(marker + "no digits", marker));
    }

    @Test
    void shellEscapeSingleQuotesEmbeddedQuotes() {
        assertEquals("echo '\\''hi'\\''", LinuxEnvironmentService.shellEscape("echo 'hi'"));
        assertEquals("plain", LinuxEnvironmentService.shellEscape("plain"));
    }

    @Test
    void firstLineSkipsBlankLinesAndHandlesNull() {
        assertEquals("", LinuxEnvironmentService.firstLine(null));
        assertEquals("", LinuxEnvironmentService.firstLine(""));
        assertEquals("Error: xyz", LinuxEnvironmentService.firstLine("  \nError: xyz\nsecond line"));
        assertEquals("Error: xyz", LinuxEnvironmentService.firstLine("Error: xyz\nsecond line"));
    }

    // ── Container privilege posture ──────────────────────────────────────
    // The student has passwordless root inside this container, so any host
    // privilege granted to the container is a privilege the student can use.

    @Test
    void theContainerIsNeverStartedPrivileged() {
        List<String> args = LinuxEnvironmentService.containerRunArgs("lap-linux-1-2");
        assertFalse(args.contains("--privileged"),
                "a --privileged container exposes the host's block devices to the student's shell");
        assertFalse(args.contains("--cap-add=ALL"),
                "adding every capability is equivalent to --privileged for this threat model");
    }

    @Test
    void dangerousCapabilitiesAreDroppedExplicitly() {
        List<String> args = LinuxEnvironmentService.containerRunArgs("lap-linux-1-2");
        for (String dropped : List.of("MKNOD", "SYS_RAWIO", "SYS_MODULE", "SYS_BOOT")) {
            assertTrue(args.contains("--cap-drop=" + dropped),
                    dropped + " must be dropped so the student cannot recreate host device nodes or touch raw devices");
        }
    }

    // ── Network posture ──────────────────────────────────────────────────
    // Every container runs systemd+sshd as passwordless root, so two containers
    // on the same bridge means one candidate can log into another's exam.

    @Test
    void eachEnvironmentGetsItsOwnNetwork() {
        List<String> first = LinuxEnvironmentService.containerRunArgs("lap-linux-1-2");
        List<String> second = LinuxEnvironmentService.containerRunArgs("lap-linux-1-3");

        int idx = first.indexOf("--network");
        assertTrue(idx >= 0, "the default bridge would put every student container on one network");
        assertEquals("lap-linux-net-1-2", first.get(idx + 1));
        assertNotEquals(first.get(idx + 1), second.get(idx + 1),
                "two environments must never share a network");
        assertFalse(List.of("bridge", "host", "none").contains(first.get(idx + 1)),
                "an explicit per-environment network is required, not a shared built-in one");
    }

    @Test
    void theEnvironmentNetworkNameIsDerivedFromTheContainerName() {
        assertEquals("lap-linux-net-6098-60",
                LinuxEnvironmentService.networkName(LinuxEnvironmentService.containerName(6098L, 60)));
    }

    @Test
    void theContainerKeepsTheResourceLimits() {
        List<String> args = LinuxEnvironmentService.containerRunArgs("lap-linux-1-2");
        assertTrue(args.contains("--memory") && args.contains("512m"));
        assertTrue(args.contains("--cpus") && args.contains("1.0"));
        assertTrue(args.contains("--pids-limit") && args.contains("512"));
        assertEquals(LinuxEnvironmentService.IMAGE, args.get(args.size() - 1),
                "the image must be the final argument");
        assertTrue(args.contains("lap-linux-1-2"));
    }
}
