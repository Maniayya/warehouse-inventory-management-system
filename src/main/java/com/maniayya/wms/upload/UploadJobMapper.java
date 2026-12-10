package com.maniayya.wms.upload;

import com.maniayya.wms.upload.dto.UploadJobResponse;
import com.maniayya.wms.upload.entity.UploadJob;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class UploadJobMapper {

    public UploadJobResponse toResponse(UploadJob job) {
        List<String> errors = job.getErrorDetails() == null ? List.of() : job.getErrorDetails().lines().toList();
        return new UploadJobResponse(job.getId(), job.getFileName(), job.getStatus(), job.getTotalRows(),
                job.getSuccessRows(), job.getFailedRows(), errors, job.getCreatedBy(), job.getCreatedAt(),
                job.getStartedAt(), job.getCompletedAt());
    }
}
