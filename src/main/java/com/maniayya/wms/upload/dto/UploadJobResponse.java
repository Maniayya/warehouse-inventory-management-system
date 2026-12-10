package com.maniayya.wms.upload.dto;

import com.maniayya.wms.upload.entity.UploadStatus;

import java.time.Instant;
import java.util.List;

public record UploadJobResponse(
        Long id,
        String fileName,
        UploadStatus status,
        int totalRows,
        int successRows,
        int failedRows,
        List<String> errors,
        String createdBy,
        Instant createdAt,
        Instant startedAt,
        Instant completedAt
) {
}
