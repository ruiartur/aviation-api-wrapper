package com.sporty.aviation.domain;

/**
 * Domain exception representing a failure communicating with an upstream airport data provider.
 */
public class UpstreamServiceException extends RuntimeException {

    public enum Reason {
        TIMEOUT,
        RATE_LIMITED,
        UNAVAILABLE
    }

    private final Reason reason;

    public UpstreamServiceException(Reason reason, String message, Throwable cause) {
        super(message, cause);
        this.reason = reason;
    }

    public Reason getReason() {
        return reason;
    }
}
