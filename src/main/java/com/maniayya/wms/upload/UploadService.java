package com.maniayya.wms.upload;

import com.maniayya.wms.common.CurrentUser;
import com.maniayya.wms.common.Filters;
import com.maniayya.wms.common.PageResponse;
import com.maniayya.wms.exception.BusinessRuleException;
import com.maniayya.wms.exception.NotFoundException;
import com.maniayya.wms.upload.dto.UploadJobResponse;
import com.maniayya.wms.upload.entity.UploadJob;
import com.maniayya.wms.upload.entity.UploadStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Locale;

/** Accepts a file, records a job, hands the work to the background thread, and answers at once. */
@Slf4j
@Service
@RequiredArgsConstructor
public class UploadService {

    private final UploadJobRepository jobRepository;
    private final UploadJobTracker tracker;
    private final UploadProcessor processor;
    private final UploadJobMapper mapper;

    /**
     * Deliberately NOT @Transactional: save() must commit before the background thread starts,
     * or that thread would not find the job.
     */
    public UploadJobResponse submit(MultipartFile file) {
        String fileName = cleanName(file.getOriginalFilename());
        if (file.isEmpty()) {
            throw new BusinessRuleException("The file is empty");
        }
        if (!fileName.toLowerCase(Locale.ROOT).endsWith(".csv")) {
            throw new BusinessRuleException("Only .csv files are accepted");
        }
        byte[] content = readNow(file);   // the temporary file is deleted when this request ends

        UploadJob job = new UploadJob();
        job.setFileName(fileName);
        job.setCreatedBy(CurrentUser.name());   // read here: the background thread has no logged-in user
        jobRepository.save(job);

        // taken before the hand-over, so the answer always says PENDING
        UploadJobResponse accepted = mapper.toResponse(job);
        try {
            processor.process(job.getId(), content);
        } catch (TaskRejectedException e) {
            tracker.fail(job.getId(), "The server was too busy; upload the file again later");
            throw e;
        }
        log.info("Upload job {} accepted ({}, {} bytes)", job.getId(), fileName, content.length);
        return accepted;
    }

    public PageResponse<UploadJobResponse> search(UploadStatus status, Pageable pageable) {
        return PageResponse.from(jobRepository.findAll(Filters.equalTo("status", status), pageable)
                .map(mapper::toResponse));
    }

    public UploadJobResponse get(Long id) {
        return jobRepository.findById(id).map(mapper::toResponse)
                .orElseThrow(() -> new NotFoundException("Upload job not found: " + id));
    }

    /** Browsers may send a full path; keep the last part and fit it into the column. */
    private String cleanName(String original) {
        if (original == null) {
            return "";
        }
        String name = original.substring(Math.max(original.lastIndexOf('/'), original.lastIndexOf('\\')) + 1);
        return name.length() > 255 ? name.substring(name.length() - 255) : name;
    }

    private byte[] readNow(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
