package org.yearup.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.UrlPathHelper;

import java.io.IOException;

// Tomcat does not limit JSON bodies. Refuse large ones before reading them.
@Component
public class ChefRequestSizeFilter extends OncePerRequestFilter
{
    // The longest valid request is about 10 KB.
    static final int MAX_BYTES = 32_768;

    // Decodes the path, so that an encoded letter cannot avoid the limit
    private static final UrlPathHelper PATHS = new UrlPathHelper();

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request)
    {
        return !PATHS.getPathWithinApplication(request).startsWith("/chef")
                || !"POST".equals(request.getMethod());
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain chain) throws ServletException, IOException
    {
        long length = request.getContentLengthLong();

        if (length >= 0 && length <= MAX_BYTES)
        {
            chain.doFilter(request, response);
            return;
        }

        response.setStatus(length < 0 ? 411 : 413);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write(length < 0
                ? "{\"status\":411,\"error\":\"Length Required\","
                        + "\"message\":\"The request needs a Content-Length\"}"
                : "{\"status\":413,\"error\":\"Content Too Large\","
                        + "\"message\":\"The request is too large\"}");
    }
}
