package com.skybook.shared.events;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public record SkybookCloudEvent<T>(
        String id,
        String source,
        String type,
        String specversion,
        Instant time,
        String correlationId,
        String traceparent,
        T data
) {
    public SkybookCloudEvent {
        Objects.requireNonNull(id, "CloudEvent id must not be null");
        Objects.requireNonNull(source, "CloudEvent source must not be null");
        Objects.requireNonNull(type, "CloudEvent type must not be null");
        Objects.requireNonNull(specversion, "CloudEvent specversion must not be null");
        Objects.requireNonNull(time, "CloudEvent time must not be null");
        Objects.requireNonNull(data, "CloudEvent data must not be null");
        if (id.isBlank()) {
            throw new IllegalArgumentException("CloudEvent id must not be blank");
        }
        if (source.isBlank()) {
            throw new IllegalArgumentException("CloudEvent source must not be blank");
        }
        if (type.isBlank()) {
            throw new IllegalArgumentException("CloudEvent type must not be blank");
        }
        if (!"1.0".equals(specversion)) {
            throw new IllegalArgumentException("CloudEvent specversion must be 1.0");
        }
    }

    public static <T> SkybookCloudEvent<T> of(
            String source,
            String type,
            String correlationId,
            String traceparent,
            T data
    ) {
        return new SkybookCloudEvent<>(
                UUID.randomUUID().toString(),
                source,
                type,
                "1.0",
                Instant.now(),
                correlationId,
                traceparent,
                data
        );
    }
}
