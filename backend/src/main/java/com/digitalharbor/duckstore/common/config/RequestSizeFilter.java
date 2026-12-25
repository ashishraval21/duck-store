package com.digitalharbor.duckstore.common.config;

import com.digitalharbor.duckstore.common.exception.RequestTooLargeException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Caps the request body. The servlet container has no such limit for JSON. The cap is applied
 * while reading, so it also covers chunked requests, which declare no length.
 */
@Component
class RequestSizeFilter extends OncePerRequestFilter {

    private final long maxBytes;

    RequestSizeFilter(@Value("${app.max-request-bytes}") long maxBytes) {
        this.maxBytes = maxBytes;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
            FilterChain chain) throws ServletException, IOException {
        chain.doFilter(new HttpServletRequestWrapper(request) {
            @Override
            public ServletInputStream getInputStream() throws IOException {
                if (getContentLengthLong() > maxBytes) {
                    throw new RequestTooLargeException();
                }
                return limited(super.getInputStream());
            }
        }, response);
    }

    private ServletInputStream limited(ServletInputStream body) {
        return new ServletInputStream() {
            private long count;

            @Override
            public int read() throws IOException {
                int next = body.read();
                if (next >= 0) {
                    add(1);
                }
                return next;
            }

            @Override
            public int read(byte[] buffer, int offset, int length) throws IOException {
                int read = body.read(buffer, offset, length);
                if (read > 0) {
                    add(read);
                }
                return read;
            }

            private void add(int read) throws RequestTooLargeException {
                count += read;
                if (count > maxBytes) {
                    throw new RequestTooLargeException();
                }
            }

            @Override
            public boolean isFinished() {
                return body.isFinished();
            }

            @Override
            public boolean isReady() {
                return body.isReady();
            }

            @Override
            public void setReadListener(ReadListener listener) {
                body.setReadListener(listener);
            }
        };
    }
}
