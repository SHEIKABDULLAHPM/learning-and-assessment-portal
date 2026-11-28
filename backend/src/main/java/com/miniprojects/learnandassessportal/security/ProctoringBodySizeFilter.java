package com.miniprojects.learnandassessportal.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.io.InputStream;

/**
 * Caps the size of a proctoring request body before anything reads it.
 *
 * <p>The frame and audio endpoints carry base64 JPEG/PCM payloads, and the AI ingest
 * endpoint carries another copy of the same frame. Nothing in the stack bounded those:
 * Tomcat does not limit JSON bodies, a servlet-sized body was accepted and buffered whole,
 * and the per-minute rate limiter counts <em>requests</em>, not bytes — so one authenticated
 * student could push multi-hundred-megabyte bodies (a handful per minute is enough) and
 * exhaust the heap for everyone on the instance. The service-level guards all run after the
 * body has already been parsed, so they could never have prevented it.</p>
 *
 * <p>The filter therefore runs first: it inspects the declared {@code Content-Length}, then
 * reads at most {@code limit + 1} bytes and refuses with a {@code 413} when the cap is
 * exceeded. A rejected request never reaches the controller, and its body is never buffered
 * beyond the cap. A body inside the cap is wrapped in a cached request so the downstream
 * {@link AiIngestFilter} and the controllers still read it normally.</p>
 */
@Component
public class ProctoringBodySizeFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(ProctoringBodySizeFilter.class);

    /** 8 MiB: comfortably above a 1080p JPEG frame plus its JSON envelope. */
    private static final long DEFAULT_MAX_BYTES = 8L * 1024L * 1024L;

    private final long maxRequestBytes;

    public ProctoringBodySizeFilter(
            @Value("${proctoring.max-request-bytes:8388608}") long maxRequestBytes) {
        this.maxRequestBytes = maxRequestBytes > 0 ? maxRequestBytes : DEFAULT_MAX_BYTES;
    }

    /**
     * Only the proctoring body-carrying methods are bounded. Everything else in the
     * application keeps its previous behaviour, so this cannot change an unrelated flow.
     */
    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        boolean carriesBody = HttpMethod.POST.matches(request.getMethod())
                || HttpMethod.PATCH.matches(request.getMethod());
        if (!carriesBody) {
            return true;
        }
        String uri = request.getRequestURI();
        return uri == null || !uri.startsWith("/api/proctoring/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {

        long declaredLength = request.getContentLengthLong();
        if (declaredLength > maxRequestBytes) {
            reject(request, response, declaredLength);
            return;
        }

        byte[] body;
        try (InputStream in = request.getInputStream()) {
            // +1 so an over-cap body is detectable without buffering the whole thing.
            body = in.readNBytes((int) Math.min(maxRequestBytes + 1L, Integer.MAX_VALUE));
        }
        if (body.length > maxRequestBytes) {
            reject(request, response, -1L);
            return;
        }

        filterChain.doFilter(new CachedBodyHttpServletRequest(request, body), response);
    }

    private void reject(HttpServletRequest request, HttpServletResponse response, long declaredLength)
            throws IOException {
        // Log the shape, never the payload: a rejection is what an operator needs to see,
        // and the body is exactly the thing we refused to keep.
        log.warn("Rejected oversized proctoring request: uri={} contentLength={} limit={}",
                request.getRequestURI(),
                declaredLength >= 0 ? String.valueOf(declaredLength) : "chunked/unknown",
                maxRequestBytes);
        response.setContentType("application/json");
        response.setStatus(HttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE);
        response.getWriter().write("{\"message\":\"Request body is too large for a proctoring request\"}");
    }
}
