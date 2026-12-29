package io.dataease.ai.audit;

import io.dataease.exception.ErrorResponses;
import io.dataease.utils.ServletUtils;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.UrlPathHelper;

import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;

/** Issues lookup keys only for HTTP operations that can refer to AI work. */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 11)
public class AiDiagnosticRequest extends OncePerRequestFilter {
    private static final String ISSUED = AiDiagnosticRequest.class.getName() + ".issued";
    private static final Pattern PATH = Pattern.compile(
            "(?:/(?:casbi/|oidcbi/)?de2api)?(?:/ai/(?:conversations|tasks)(?:/.*)?"
                    + "|/ai/sql/generate|/datasource/metadata/[^/]+/ai/[^/]+)");

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = UrlPathHelper.defaultInstance.getPathWithinApplication(request);
        return !PATH.matcher(path).matches();
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        // Run after the common tracing filter. HTTP response metadata and downstream error bodies share this ID.
        String id = UUID.randomUUID().toString().replace("-", "");
        request.setAttribute(ISSUED, id);
        request.setAttribute(ErrorResponses.REQUEST_ID, id);
        response.setHeader(ErrorResponses.REQUEST_ID, id);
        String previous = MDC.get("requestId");
        MDC.put("requestId", id);
        try {
            chain.doFilter(request, response);
        } finally {
            if (previous == null) MDC.remove("requestId");
            else MDC.put("requestId", previous);
        }
    }

    public static String currentId() {
        var request = ServletUtils.request();
        return request != null && request.getAttribute(ISSUED) instanceof String issued ? issued : null;
    }
}
