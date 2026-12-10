package com.maniayya.wms.upload;

import com.maniayya.wms.exception.BusinessRuleException;
import com.maniayya.wms.exception.ConflictException;
import com.maniayya.wms.product.ProductService;
import com.maniayya.wms.product.dto.ProductRequest;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Imports one file on a background thread.
 *
 * Each product is saved in its own transaction (ProductService.create), so a bad row is
 * reported and skipped without undoing the good ones.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class UploadProcessor {

    static final int PROGRESS_EVERY = 100;
    static final int MAX_ERRORS_KEPT = 100;

    private final ProductCsvReader reader;
    private final ProductService productService;
    private final Validator validator;
    private final UploadJobTracker tracker;

    @Async(UploadConfig.EXECUTOR)
    public void process(Long jobId, byte[] content) {
        try {
            importRows(jobId, reader.read(content));
        } catch (CsvFileException e) {
            log.warn("Upload job {} rejected: {}", jobId, e.getMessage());
            tracker.fail(jobId, e.getMessage());
        } catch (Exception e) {
            // nobody is waiting for this thread: without this the job would stay PROCESSING forever
            log.error("Upload job {} failed", jobId, e);
            tracker.fail(jobId, "Unexpected error while processing the file");
        }
    }

    private void importRows(Long jobId, List<CsvRow> rows) {
        tracker.start(jobId, rows.size());
        int succeeded = 0;
        int failed = 0;
        List<String> errors = new ArrayList<>();

        for (CsvRow row : rows) {
            String problem = importRow(row);
            if (problem == null) {
                succeeded++;
            } else {
                failed++;
                if (errors.size() < MAX_ERRORS_KEPT) {
                    errors.add("Row " + row.rowNumber() + ": " + problem);
                }
            }
            if ((succeeded + failed) % PROGRESS_EVERY == 0) {
                tracker.progress(jobId, succeeded, failed, errors);
            }
        }

        if (failed > errors.size()) {
            errors.add("... and " + (failed - errors.size()) + " more failed rows");
        }
        tracker.complete(jobId, succeeded, failed, errors);
        log.info("Upload job {} done: {} imported, {} failed", jobId, succeeded, failed);
    }

    /** Returns null if the row was imported, otherwise what is wrong with it. */
    private String importRow(CsvRow row) {
        if (row.error() != null) {
            return row.error();
        }
        String violations = validator.validate(row.product()).stream()
                .map(violation -> violation.getPropertyPath() + ": " + violation.getMessage())
                .sorted()
                .collect(Collectors.joining("; "));
        if (!violations.isEmpty()) {
            return violations;
        }
        return create(row.product());
    }

    private String create(ProductRequest product) {
        try {
            productService.create(product);
            return null;
        } catch (ConflictException | BusinessRuleException e) {
            return e.getMessage();
        } catch (DataIntegrityViolationException e) {
            return "conflicts with existing data (SKU " + product.sku() + ")";
        }
    }
}
