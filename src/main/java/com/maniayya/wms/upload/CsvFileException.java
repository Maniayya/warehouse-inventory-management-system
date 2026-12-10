package com.maniayya.wms.upload;

/** The file as a whole cannot be processed (not a CSV, wrong columns, too big). */
public class CsvFileException extends RuntimeException {

    public CsvFileException(String message) {
        super(message);
    }
}
