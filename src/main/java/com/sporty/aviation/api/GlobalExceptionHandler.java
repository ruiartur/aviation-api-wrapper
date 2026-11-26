package com.sporty.aviation.api;

import com.sporty.aviation.domain.AirportNotFoundException;
import com.sporty.aviation.domain.InvalidIcaoCodeException;
import com.sporty.aviation.domain.UpstreamServiceException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.Instant;

@RestControllerAdvice
public class GlobalExceptionHandler {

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
    ProblemDetail handleUpstreamError(UpstreamServiceException ex) {
        return switch (ex.getReason()) {
            case TIMEOUT -> problem(HttpStatus.GATEWAY_TIMEOUT, "Upstream timeout",
                    "The aviation data provider did not respond in time");
            case RATE_LIMITED -> problem(HttpStatus.SERVICE_UNAVAILABLE, "Upstream rate limit exceeded",
                    "The aviation data provider is temporarily rate-limiting requests; please retry later");
            case UNAVAILABLE -> problem(HttpStatus.BAD_GATEWAY, "Upstream service unavailable",
                    "The aviation data provider is currently unavailable");
        };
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
