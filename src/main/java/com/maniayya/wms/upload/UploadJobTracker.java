package com.maniayya.wms.upload;

import com.maniayya.wms.exception.NotFoundException;
import com.maniayya.wms.upload.entity.UploadJob;
import com.maniayya.wms.upload.entity.UploadStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/**
 * Writes a job's progress. Each method is its own short transaction, so someone polling
 * GET /uploads/{id} sees the numbers while the file is still being processed.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class UploadJobTracker {

    private final UploadJobRepository jobRepository;

    public void start(Long jobId, int totalRows) {
        UploadJob job = find(jobId);
        job.setStatus(UploadStatus.PROCESSING);
        job.setTotalRows(totalRows);
        job.setStartedAt(Instant.now());
    }

    public void progress(Long jobId, int successRows, int failedRows, List<String> errors) {
        UploadJob job = find(jobId);
        job.setSuccessRows(successRows);
        job.setFailedRows(failedRows);
        job.setErrorDetails(errors.isEmpty() ? null : String.join("\n", errors));
    }

    public void complete(Long jobId, int successRows, int failedRows, List<String> errors) {
        progress(jobId, successRows, failedRows, errors);
        UploadJob job = find(jobId);
        job.setStatus(UploadStatus.COMPLETED);
        job.setCompletedAt(Instant.now());
    }

    /** Keeps the counts reached so far and adds the reason. */
    public void fail(Long jobId, String reason) {
        UploadJob job = find(jobId);
        job.setStatus(UploadStatus.FAILED);
        job.setErrorDetails(job.getErrorDetails() == null ? reason : job.getErrorDetails() + "\n" + reason);
        job.setCompletedAt(Instant.now());
    }

    /** The queue lives in memory, so after a restart nobody will ever finish these jobs. */
    public void failUnfinished() {
        List<UploadJob> unfinished = jobRepository.findByStatusIn(
                List.of(UploadStatus.PENDING, UploadStatus.PROCESSING));
        for (UploadJob job : unfinished) {
            log.warn("Upload job {} was interrupted by a restart", job.getId());
            fail(job.getId(), "Interrupted by an application restart; upload the file again");
        }
    }

    private UploadJob find(Long id) {
        return jobRepository.findById(id).orElseThrow(() -> new NotFoundException("Upload job not found: " + id));
    }
}
