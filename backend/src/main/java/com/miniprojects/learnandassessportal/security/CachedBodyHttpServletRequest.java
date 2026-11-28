package com.miniprojects.learnandassessportal.security;

import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;

public class CachedBodyHttpServletRequest extends HttpServletRequestWrapper {

    private final byte[] cachedBody;

    public CachedBodyHttpServletRequest(HttpServletRequest request) throws IOException {
        super(request);
        this.cachedBody = request.getInputStream().readAllBytes();
    }

    /**
     * Reuses a body that a preceding filter has already read (and bounded).
     *
     * <p>{@link ProctoringBodySizeFilter} must inspect the stream before anything else
     * consumes it, so it reads the body once under its size cap and hands the bytes here.
     * Wrapping with this constructor keeps the later readers (the AI-ingest HMAC filter and
     * the controller) working from the same bytes instead of an exhausted stream.</p>
     */
    public CachedBodyHttpServletRequest(HttpServletRequest request, byte[] cachedBody) {
        super(request);
        this.cachedBody = cachedBody != null ? cachedBody : new byte[0];
    }

    @Override
    public ServletInputStream getInputStream() {
        return new ServletInputStream() {
            private final InputStream bis = new ByteArrayInputStream(cachedBody);

            @Override
            public int read() throws IOException {
                return bis.read();
            }

            @Override
            public boolean isFinished() {
                return false;
            }

            @Override
            public boolean isReady() {
                return true;
            }

            @Override
            public void setReadListener(jakarta.servlet.ReadListener listener) {
            }
        };
    }
}
