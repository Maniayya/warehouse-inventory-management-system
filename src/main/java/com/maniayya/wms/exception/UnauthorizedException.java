package com.maniayya.wms.exception;

/** Login failed. Becomes HTTP 401. */
public class UnauthorizedException extends RuntimeException {

    public UnauthorizedException(String message) {
        super(message);
    }
}
