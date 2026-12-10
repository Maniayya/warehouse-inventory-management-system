package com.maniayya.wms.upload.entity;

import com.maniayya.wms.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

/** One uploaded file and how far its processing got. */
@Getter
@Setter
@Entity
@Table(name = "upload_jobs")
public class UploadJob extends BaseEntity {

    @Column(nullable = false)
    private String fileName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private UploadStatus status = UploadStatus.PENDING;

    @Column(nullable = false)
    private int totalRows;

    @Column(nullable = false)
    private int successRows;

    @Column(nullable = false)
    private int failedRows;

    /** One problem per line. */
    @Column(columnDefinition = "text")
    private String errorDetails;

    @Column(length = 50)
    private String createdBy;

    private Instant startedAt;

    private Instant completedAt;
}
