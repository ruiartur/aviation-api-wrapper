package com.sporty.aviation.service;

import com.sporty.aviation.domain.UpstreamServiceException;

import java.util.function.Predicate;

/**
 * Resilience4j retry predicate: only upstream failures marked as transient are retried.
 * Not-found, invalid input, rate limiting, unreadable responses and an open circuit are never retried.
 */
public class TransientUpstreamFailure implements Predicate<Throwable> {

    @Override
    public boolean test(Throwable throwable) {
        return throwable instanceof UpstreamServiceException ex && ex.getReason().isTransient();
    }
}
