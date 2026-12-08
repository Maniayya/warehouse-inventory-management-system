package com.maniayya.wms.exception;

/** The request clashes with existing data, for example a duplicate code (HTTP 409). */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
