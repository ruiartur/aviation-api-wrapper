package com.sporty.aviation.domain;

public class InvalidIcaoCodeException extends RuntimeException {

    public InvalidIcaoCodeException(String message) {
        super(message);
    }
}
