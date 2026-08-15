package com.miniprojects.learnandassessportal.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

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
}
