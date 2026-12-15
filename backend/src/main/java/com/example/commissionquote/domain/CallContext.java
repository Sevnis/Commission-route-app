package com.example.commissionquote.domain;

import java.util.UUID;

/**
 * Per-call context passed to the vendor port: the correlation ID forwarded on every attempt and the
 * record ID used as the (stable across retries) idempotency key.
 *
 * @param correlationId correlation ID for this request
 * @param recordId record ID for this request, also the vendor idempotency key
 */
public record CallContext(String correlationId, UUID recordId) {}
