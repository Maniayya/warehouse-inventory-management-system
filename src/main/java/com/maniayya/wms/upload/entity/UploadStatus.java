package com.maniayya.wms.upload.entity;

/** PENDING -> PROCESSING -> COMPLETED or FAILED. */
public enum UploadStatus {
    PENDING,
    PROCESSING,
    /** The whole file was read. Individual rows may still have failed. */
    COMPLETED,
    /** The file itself could not be processed. */
    FAILED
}
