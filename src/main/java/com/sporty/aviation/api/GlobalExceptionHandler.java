package com.sporty.aviation.api;

import com.sporty.aviation.domain.AirportNotFoundException;
import com.sporty.aviation.domain.InvalidIcaoCodeException;
import com.sporty.aviation.domain.UpstreamServiceException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.time.Duration;
import java.time.Instant;

/**
 * Maps exceptions to RFC 9457 ProblemDetail responses.
 * <p>
 * Extends {@link ResponseEntityExceptionHandler} so standard Spring MVC failures (unknown path, wrong
 * HTTP method, unacceptable media type...) keep their proper 4xx status instead of falling into the
 * catch-all 500 handler below.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(InvalidIcaoCodeException.class)
    ProblemDetail handleInvalidIcao(InvalidIcaoCodeException ex) {
        return problem(HttpStatus.BAD_REQUEST, "Invalid ICAO code", ex.getMessage());
    }

    @ExceptionHandler(AirportNotFoundException.class)
    ProblemDetail handleNotFound(AirportNotFoundException ex) {
        return problem(HttpStatus.NOT_FOUND, "Airport not found", ex.getMessage());
    }

    @ExceptionHandler(UpstreamServiceException.class)
    ResponseEntity<ProblemDetail> handleUpstreamError(UpstreamServiceException ex) {
        ProblemDetail body = switch (ex.getReason()) {
            case TIMEOUT -> problem(HttpStatus.GATEWAY_TIMEOUT, "Upstream timeout",
                    "The aviation data provider did not respond in time");
            case RATE_LIMITED -> problem(HttpStatus.SERVICE_UNAVAILABLE, "Upstream rate limit exceeded",
                    "The aviation data provider is temporarily rate-limiting requests; please retry later");
            case UNAVAILABLE -> problem(HttpStatus.BAD_GATEWAY, "Upstream service unavailable",
                    "The aviation data provider is currently unavailable");
            case INVALID_RESPONSE -> problem(HttpStatus.BAD_GATEWAY, "Invalid upstream response",
                    "The aviation data provider returned a response that could not be processed");
            case CIRCUIT_OPEN -> problem(HttpStatus.SERVICE_UNAVAILABLE, "Upstream temporarily disabled",
                    "Calls to the aviation data provider are paused after repeated failures; please retry later");
        };
        ResponseEntity.BodyBuilder response = ResponseEntity.status(body.getStatus());
        ex.getRetryAfter().ifPresent(delay ->
                response.header(HttpHeaders.RETRY_AFTER, String.valueOf(toWholeSecondsRoundedUp(delay))));
        return response.body(body);
    }

    private static long toWholeSecondsRoundedUp(Duration delay) {
        return Math.max(1, (delay.toMillis() + 999) / 1000);
    }

    @ExceptionHandler(Exception.class)
    ProblemDetail handleUnexpected(Exception ex) {
        log.error("Unhandled exception processing request", ex);
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "Internal server error",
                "An unexpected error occurred");
    }

    private ProblemDetail problem(HttpStatus status, String title, String detail) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(status, detail);
        pd.setTitle(title);
        pd.setProperty("timestamp", Instant.now());
        return pd;
    }
}
