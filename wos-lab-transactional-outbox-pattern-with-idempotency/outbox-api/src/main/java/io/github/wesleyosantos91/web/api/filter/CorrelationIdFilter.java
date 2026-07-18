package io.github.wesleyosantos91.web.api.filter;

import io.github.wesleyosantos91.shared.correlation.MdcKeys;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;

@Component
public class CorrelationIdFilter extends OncePerRequestFilter {

    public static final String CORRELATION_ID_HEADER = "X-Correlation-Id";
    public static final String CLIENT_ID_HEADER = "X-Client-Id";

    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String correlationId = firstNonBlank(request.getHeader(CORRELATION_ID_HEADER), UUID.randomUUID().toString());
        String clientId = request.getHeader(CLIENT_ID_HEADER);
        try {
            MDC.put(MdcKeys.CORRELATION_ID, correlationId);
            // spanId é sempre gerado aqui: identifica esta requisição específica, não a cadeia inteira
            MDC.put(MdcKeys.SPAN_ID, UUID.randomUUID().toString());
            if (clientId != null && !clientId.isBlank()) {
                MDC.put(MdcKeys.CLIENT_ID, clientId);
            }
            response.setHeader(CORRELATION_ID_HEADER, correlationId);
            filterChain.doFilter(request, response);
        } finally {
            MDC.remove(MdcKeys.CORRELATION_ID);
            MDC.remove(MdcKeys.SPAN_ID);
            MDC.remove(MdcKeys.CLIENT_ID);
        }
    }

    private static String firstNonBlank(String value, String fallback) {
        return (value == null || value.isBlank()) ? fallback : value;
    }
}
