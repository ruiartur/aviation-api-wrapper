package com.sporty.aviation.domain;

import java.time.Duration;
import java.util.Optional;

/**
 * Domain exception representing a failure communicating with an upstream airport data provider.
 */
public class UpstreamServiceException extends RuntimeException {

    /**
     * Why the upstream call failed. {@code transientFailure} marks the failures where an immediate
     * retry has a realistic chance of succeeding.
     */
    public enum Reason {
        /** Connect/read timeout. */
        TIMEOUT(true),
        /** Upstream 5xx or network/I/O error. */
        UNAVAILABLE(true),
        /** Upstream 429: retrying immediately would only make the throttling worse. */
        RATE_LIMITED(false),
        /** Upstream 4xx (other than 429) or a body that cannot be parsed: retrying returns the same answer. */
        INVALID_RESPONSE(false),
        /** Our circuit breaker is open and the upstream was not called at all. */
        CIRCUIT_OPEN(false);

        private final boolean transientFailure;

        Reason(boolean transientFailure) {
            this.transientFailure = transientFailure;
        }

        public boolean isTransient() {
            return transientFailure;
        }
    }

    private final Reason reason;
    private final Duration retryAfter;

    public UpstreamServiceException(Reason reason, String message, Throwable cause) {
        this(reason, message, cause, null);
    }

    public UpstreamServiceException(Reason reason, String message, Throwable cause, Duration retryAfter) {
        super(message, cause);
        this.reason = reason;
        this.retryAfter = retryAfter;
    }

    public Reason getReason() {
        return reason;
    }

    /** How long the caller should wait before trying again, when known. */
    public Optional<Duration> getRetryAfter() {
        return Optional.ofNullable(retryAfter);
    }
}
