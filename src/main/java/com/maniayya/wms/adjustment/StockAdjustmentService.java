package com.maniayya.wms.adjustment;

import com.maniayya.wms.adjustment.dto.AdjustmentRequest;
import com.maniayya.wms.adjustment.dto.AdjustmentResponse;
import com.maniayya.wms.adjustment.entity.AdjustmentStatus;
import com.maniayya.wms.adjustment.entity.StockAdjustment;
import com.maniayya.wms.common.CurrentUser;
import com.maniayya.wms.common.Filters;
import com.maniayya.wms.common.PageResponse;
import com.maniayya.wms.exception.BusinessRuleException;
import com.maniayya.wms.exception.NotFoundException;
import com.maniayya.wms.inventory.StockService;
import com.maniayya.wms.product.ProductRepository;
import com.maniayya.wms.product.entity.Product;
import com.maniayya.wms.warehouse.LocationRepository;
import com.maniayya.wms.warehouse.entity.Location;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.resilience.annotation.Retryable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/**
 * Rule 6. A small adjustment is applied at once. A big one (more than the threshold,
 * up or down) waits as PENDING until a manager approves or rejects it.
 * Nothing touches stock until the adjustment is APPROVED.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StockAdjustmentService {

    /** Shown as "reviewed by" when no human needed to approve. */
    static final String AUTO_APPROVER = "AUTO";

    private final StockAdjustmentRepository adjustmentRepository;
    private final ProductRepository productRepository;
    private final LocationRepository locationRepository;
    private final StockService stockService;
    private final StockAdjustmentMapper mapper;
    private final AdjustmentProperties properties;

    public PageResponse<AdjustmentResponse> search(
            AdjustmentStatus status, Long productId, Long locationId, Pageable pageable) {
        Specification<StockAdjustment> filter = Specification.allOf(List.of(
                Filters.equalTo("status", status),
                Filters.equalTo("product.id", productId),
                Filters.equalTo("location.id", locationId)));
        return PageResponse.from(adjustmentRepository.findAll(filter, pageable).map(mapper::toResponse));
    }

    public AdjustmentResponse get(Long id) {
        return mapper.toResponse(find(id));
    }

    // ------------------------------------------------------------ request

    @Retryable(includes = {ConcurrencyFailureException.class, DataIntegrityViolationException.class},
            maxRetries = 1, delay = 50)
    @Transactional
    public AdjustmentResponse request(AdjustmentRequest request) {
        if (request.quantityChange() == 0) {
            throw new BusinessRuleException("Quantity change cannot be 0");
        }
        Product product = productRepository.findById(request.productId())
                .orElseThrow(() -> new NotFoundException("Product not found: " + request.productId()));
        Location location = locationRepository.findById(request.locationId())
                .orElseThrow(() -> new NotFoundException("Location not found: " + request.locationId()));
        if (!product.isActive()) {
            throw new BusinessRuleException("Product " + product.getSku() + " is inactive");
        }
        if (!location.isActive()) {
            throw new BusinessRuleException("Location " + location.getCode() + " is inactive");
        }

        StockAdjustment adjustment = new StockAdjustment();
        adjustment.setProduct(product);
        adjustment.setLocation(location);
        adjustment.setQuantityChange(request.quantityChange());
        adjustment.setReason(request.reason());
        adjustment.setRequestedBy(CurrentUser.name());
        adjustmentRepository.save(adjustment);   // gives it an id for the movement reference

        if (needsApproval(adjustment)) {
            log.info("Adjustment {} ({} {}) waits for manager approval",
                    adjustment.getId(), adjustment.getQuantityChange(), product.getSku());
        } else {
            applyToStock(adjustment, AUTO_APPROVER);
        }
        return saved(adjustment);
    }

    // ------------------------------------------------------------ approve / reject

    /**
     * PENDING -> APPROVED. Changes the stock now. If the stock cannot take it any more
     * (for example it was already picked) the request fails and stays PENDING.
     * Two approvals at once: the entity's version makes the second one fail, and the retry
     * then sees APPROVED and answers 422.
     */
    @Retryable(includes = {ConcurrencyFailureException.class, DataIntegrityViolationException.class},
            maxRetries = 1, delay = 50)
    @Transactional
    public AdjustmentResponse approve(Long id) {
        StockAdjustment adjustment = find(id);
        requirePending(adjustment, "approve");
        applyToStock(adjustment, CurrentUser.name());
        return saved(adjustment);
    }

    /** PENDING -> REJECTED. Stock is not touched. */
    @Retryable(includes = {ConcurrencyFailureException.class, DataIntegrityViolationException.class},
            maxRetries = 1, delay = 50)
    @Transactional
    public AdjustmentResponse reject(Long id) {
        StockAdjustment adjustment = find(id);
        requirePending(adjustment, "reject");
        review(adjustment, AdjustmentStatus.REJECTED, CurrentUser.name());
        log.info("Adjustment {} rejected by {}", id, adjustment.getReviewedBy());
        return saved(adjustment);
    }

    // ------------------------------------------------------------ helpers

    private boolean needsApproval(StockAdjustment adjustment) {
        return Math.abs(adjustment.getQuantityChange()) > properties.approvalThreshold();
    }

    private void applyToStock(StockAdjustment adjustment, String reviewer) {
        stockService.adjust(adjustment.getProduct(), adjustment.getLocation(),
                adjustment.getQuantityChange(), "ADJ-" + adjustment.getId());
        review(adjustment, AdjustmentStatus.APPROVED, reviewer);
        log.info("Adjustment {} approved by {}", adjustment.getId(), reviewer);
    }

    private void review(StockAdjustment adjustment, AdjustmentStatus status, String reviewer) {
        adjustment.setStatus(status);
        adjustment.setReviewedBy(reviewer);
        adjustment.setReviewedAt(Instant.now());
    }

    /** Rule 8: only a PENDING adjustment can be decided. */
    private void requirePending(StockAdjustment adjustment, String action) {
        if (adjustment.getStatus() != AdjustmentStatus.PENDING) {
            throw new BusinessRuleException("Cannot " + action + " adjustment " + adjustment.getId()
                    + ": status is " + adjustment.getStatus() + ", expected PENDING");
        }
    }

    private AdjustmentResponse saved(StockAdjustment adjustment) {
        adjustmentRepository.flush();   // write now so the response shows the new updatedAt
        return mapper.toResponse(adjustment);
    }

    private StockAdjustment find(Long id) {
        return adjustmentRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Adjustment not found: " + id));
    }
}
