package com.skybook.shared.exception;

import com.skybook.shared.security.TraceCorrelationFilter;
import java.time.Instant;
import java.util.Map;
import org.slf4j.MDC;

public record ApiErrorResponse(
        Instant timestamp,
        int status,
        String code,
        String message,
        String path,
        String traceId,
        Map<String, String> fieldErrors
) {
    public static ApiErrorResponse of(int status, String code, String message, String path) {
        return new ApiErrorResponse(
                Instant.now(),
                status,
                code,
                message,
                path,
                MDC.get(TraceCorrelationFilter.MDC_TRACE_ID),
                null
        );
    }

    public static ApiErrorResponse withFields(
            int status, String code, String message, String path, Map<String, String> fieldErrors
    ) {
        return new ApiErrorResponse(
                Instant.now(),
                status,
                code,
                message,
                path,
                MDC.get(TraceCorrelationFilter.MDC_TRACE_ID),
                fieldErrors
        );
    }
}
