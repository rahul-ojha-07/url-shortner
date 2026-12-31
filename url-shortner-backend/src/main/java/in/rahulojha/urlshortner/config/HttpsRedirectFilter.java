package in.rahulojha.urlshortner.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.net.URI;
import java.util.List;

/**
 * Uses a configured public origin for HTTPS redirects. Only an explicitly
 * trusted immediate peer may signal that TLS terminated upstream.
 */
final class HttpsRedirectFilter extends OncePerRequestFilter {
    private final URI publicOrigin;
    private final List<String> trustedProxies;

    HttpsRedirectFilter(String publicOrigin, List<String> trustedProxies) {
        this.publicOrigin = URI.create(publicOrigin);
        this.trustedProxies = trustedProxies;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (request.isSecure()) {
            chain.doFilter(request, response);
        } else if (trustedProxies.contains(request.getRemoteAddr()) && forwardedHttps(request)) {
            chain.doFilter(new HttpServletRequestWrapper(request) {
                @Override public boolean isSecure() { return true; }
                @Override public String getScheme() { return "https"; }
                @Override public String getServerName() { return publicOrigin.getHost(); }
                @Override public int getServerPort() { return publicOrigin.getPort() < 0 ? 443 : publicOrigin.getPort(); }
            }, response);
        } else {
            String query = request.getQueryString();
            String path = request.getRequestURI();
            String location = publicOrigin + (path.startsWith("/") ? path : "/" + path);
            response.setStatus(HttpStatus.PERMANENT_REDIRECT.value());
            response.setHeader("Location", query == null ? location : location + "?" + query);
        }
    }

    private boolean forwardedHttps(HttpServletRequest request) {
        var values = request.getHeaders("X-Forwarded-Proto");
        return values.hasMoreElements() && "https".equalsIgnoreCase(values.nextElement()) && !values.hasMoreElements();
    }
}
