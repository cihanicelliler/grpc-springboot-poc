package com.example.grpcpoc.rest;

import com.example.grpcpoc.metrics.MetricsCollector;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Spring MVC interceptor that measures REST call metrics:
 *   - Latency: time between preHandle and afterCompletion
 *   - Request size: Content-Length header (or 0 for GET/DELETE)
 *   - Response size: Content-Length header set by the controller
 *
 * Registered via {@link com.example.grpcpoc.config.WebMvcConfig} for /api/products/**
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class RestMetricsInterceptor implements HandlerInterceptor {

    private static final String START_TIME_ATTR = "REST_METRICS_START_NS";

    private final MetricsCollector metricsCollector;

    @Override
    public boolean preHandle(HttpServletRequest request,
                              HttpServletResponse response,
                              Object handler) {
        request.setAttribute(START_TIME_ATTR, System.nanoTime());
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request,
                                HttpServletResponse response,
                                Object handler,
                                Exception ex) {
        Object startAttr = request.getAttribute(START_TIME_ATTR);
        if (startAttr == null) return;

        long latencyNs = System.nanoTime() - (long) startAttr;

        // Request bytes: use Content-Length header; -1 means unknown (treat as 0)
        int reqBytes = Math.max(0, request.getContentLength());

        // Response bytes: use Content-Length response header if set
        int respBytes = 0;
        String respContentLength = response.getHeader("Content-Length");
        if (respContentLength != null) {
            try {
                respBytes = Integer.parseInt(respContentLength);
            } catch (NumberFormatException ignored) {}
        }

        String method = request.getMethod() + " " + request.getRequestURI();
        boolean success = response.getStatus() < 400;

        metricsCollector.recordCall("REST", method, latencyNs, reqBytes, respBytes, success);

        log.debug("[REST] {} | latency={}ms | req={}B | resp={}B | status={}",
                method,
                String.format("%.2f", latencyNs / 1_000_000.0),
                reqBytes, respBytes, response.getStatus());
    }
}
