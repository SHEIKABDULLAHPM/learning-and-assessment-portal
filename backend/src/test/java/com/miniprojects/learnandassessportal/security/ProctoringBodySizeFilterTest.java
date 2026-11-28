package com.miniprojects.learnandassessportal.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * The proctoring endpoints carry base64 frames/audio in the request body and nothing in
 * the stack bounded them: Tomcat does not cap JSON bodies, the per-minute rate limiter
 * counts requests (not bytes), and every service-level guard runs AFTER the body has been
 * parsed. This filter is the only thing standing between one authenticated student and an
 * unbounded heap write, so its contract is pinned here.
 */
class ProctoringBodySizeFilterTest {

    private static final long LIMIT = 1024L;

    @Test
    void declaredContentLengthOverTheCapIsRejectedBeforeAnythingReadsTheBody() throws Exception {
        ProctoringBodySizeFilter filter = new ProctoringBodySizeFilter(LIMIT);
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/proctoring/sessions/abc/analyze-frame") {
            @Override
            public long getContentLengthLong() {
                // Java never allocates this; the header alone must be refused so nothing
                // has to be buffered to find out how big the body is.
                return 999_999_999L;
            }
        };
        request.setContent(new byte[0]);
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(request, response, chain);

        assertEquals(413, response.getStatus());
        assertTrue(response.getContentAsString().contains("too large"));
        verify(chain, never()).doFilter(any(), any());
    }

    @Test
    void anOverCapChunkedBodyIsRejectedEvenWithoutADeclaredLength() throws Exception {
        // Chunked requests declare no Content-Length, so the cap must also be enforced
        // while reading: read at most limit+1 and stop.
        ProctoringBodySizeFilter filter = new ProctoringBodySizeFilter(LIMIT);
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/proctoring/violation/event") {
            @Override
            public long getContentLengthLong() {
                return -1L;
            }
        };
        request.setContent(new byte[(int) LIMIT + 512]);
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(request, response, chain);

        assertEquals(413, response.getStatus());
        verify(chain, never()).doFilter(any(), any());
    }

    @Test
    void aBodyInsideTheCapReachesTheControllerIntact() throws Exception {
        ProctoringBodySizeFilter filter = new ProctoringBodySizeFilter(LIMIT);
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/proctoring/sessions/abc/analyze-frame");
        byte[] payload = "{\"frameBase64\":\"AAAA\"}".getBytes(StandardCharsets.UTF_8);
        request.setContent(payload);
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<byte[]> seenByController = new AtomicReference<>();
        FilterChain chain = (req, res) -> seenByController.set(
                ((HttpServletRequest) req).getInputStream().readAllBytes());

        filter.doFilter(request, response, chain);

        assertEquals(200, response.getStatus());
        assertEquals(new String(payload, StandardCharsets.UTF_8),
                new String(seenByController.get(), StandardCharsets.UTF_8));
    }

    @Test
    void aNonProctoringPostIsNotTouched() {
        ProctoringBodySizeFilter filter = new ProctoringBodySizeFilter(LIMIT);
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/student/bookings");

        // Everything outside /api/proctoring keeps its previous behaviour, so this filter
        // can never change an unrelated flow.
        assertTrue(filter.shouldNotFilter(request));
    }

    @Test
    void aGetIsNotTouched() {
        ProctoringBodySizeFilter filter = new ProctoringBodySizeFilter(LIMIT);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/proctoring/sessions/abc/status");

        assertTrue(filter.shouldNotFilter(request));
    }

    @Test
    void aProctoringPostIsFiltered() {
        ProctoringBodySizeFilter filter = new ProctoringBodySizeFilter(LIMIT);
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/proctoring/sessions/abc/analyze-frame");

        assertFalse(filter.shouldNotFilter(request));
    }

    @Test
    void aNonPositiveConfiguredLimitFallsBackToTheDefaultInsteadOfBlockingEverything() throws Exception {
        // An operator typo (0) must not turn every frame into a 413 — and must not remove
        // the cap either.
        ProctoringBodySizeFilter filter = new ProctoringBodySizeFilter(0);
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/proctoring/sessions/abc/analyze-frame");
        request.setContent("{}".getBytes(StandardCharsets.UTF_8));
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(request, response, chain);

        assertEquals(200, response.getStatus());
        verify(chain).doFilter(any(), any());
    }
}
