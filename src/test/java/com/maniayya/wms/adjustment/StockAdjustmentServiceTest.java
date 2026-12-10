package com.maniayya.wms.adjustment;

import com.maniayya.wms.adjustment.dto.AdjustmentRequest;
import com.maniayya.wms.adjustment.dto.AdjustmentResponse;
import com.maniayya.wms.adjustment.entity.AdjustmentStatus;
import com.maniayya.wms.adjustment.entity.StockAdjustment;
import com.maniayya.wms.exception.BusinessRuleException;
import com.maniayya.wms.exception.NotFoundException;
import com.maniayya.wms.inventory.StockService;
import com.maniayya.wms.product.ProductRepository;
import com.maniayya.wms.product.entity.Product;
import com.maniayya.wms.warehouse.LocationRepository;
import com.maniayya.wms.warehouse.entity.Location;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Rules 1, 6 and 8 for adjustments: the approval threshold and the PENDING-only decisions. */
@ExtendWith(MockitoExtension.class)
class StockAdjustmentServiceTest {

    private static final int THRESHOLD = 10;

    @Mock StockAdjustmentRepository adjustmentRepository;
    @Mock ProductRepository productRepository;
    @Mock LocationRepository locationRepository;
    @Mock StockService stockService;
    @Spy StockAdjustmentMapper mapper;

    private StockAdjustmentService service;
    private Product widget;
    private Location bin;

    @BeforeEach
    void setUp() {
        service = new StockAdjustmentService(adjustmentRepository, productRepository, locationRepository,
                stockService, mapper, new AdjustmentProperties(THRESHOLD));
        widget = new Product();
        widget.setSku("WIDGET");
        ReflectionTestUtils.setField(widget, "id", 5L);
        bin = new Location();
        bin.setCode("A-01");
        ReflectionTestUtils.setField(bin, "id", 10L);
    }

    // ------------------------------------------------------------ request

    @Test
    void smallAdjustmentIsAppliedImmediately() {
        givenProductAndLocation();
        givenSavedGetsId(1L);

        AdjustmentResponse response = service.request(new AdjustmentRequest(5L, 10L, 4, "found 4 extra"));

        assertThat(response.status()).isEqualTo(AdjustmentStatus.APPROVED);
        assertThat(response.reviewedBy()).isEqualTo("AUTO");
        assertThat(response.reviewedAt()).isNotNull();
        verify(stockService).adjust(widget, bin, 4, "ADJ-1");
    }

    @Test
    void adjustmentExactlyAtThresholdIsStillAutomatic() {
        givenProductAndLocation();
        givenSavedGetsId(1L);

        AdjustmentResponse response = service.request(new AdjustmentRequest(5L, 10L, -THRESHOLD, "damaged"));

        assertThat(response.status()).isEqualTo(AdjustmentStatus.APPROVED);
        verify(stockService).adjust(widget, bin, -THRESHOLD, "ADJ-1");
    }

    @Test
    void largeIncreaseWaitsForApprovalAndLeavesStockAlone() {
        givenProductAndLocation();
        givenSavedGetsId(1L);

        AdjustmentResponse response = service.request(new AdjustmentRequest(5L, 10L, THRESHOLD + 1, "recount"));

        assertThat(response.status()).isEqualTo(AdjustmentStatus.PENDING);
        assertThat(response.reviewedBy()).isNull();
        verifyNoInteractions(stockService);
    }

    @Test
    void largeDecreaseAlsoWaitsForApproval() {
        givenProductAndLocation();
        givenSavedGetsId(1L);

        AdjustmentResponse response = service.request(new AdjustmentRequest(5L, 10L, -(THRESHOLD + 1), "lost pallet"));

        assertThat(response.status()).isEqualTo(AdjustmentStatus.PENDING);
        verifyNoInteractions(stockService);
    }

    @Test
    void zeroChangeIsRejected() {
        assertThatThrownBy(() -> service.request(new AdjustmentRequest(5L, 10L, 0, "nothing")))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("cannot be 0");
        verify(adjustmentRepository, never()).save(any());
    }

    @Test
    void unknownProductIsNotFound() {
        when(productRepository.findById(5L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.request(new AdjustmentRequest(5L, 10L, 1, "x")))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void inactiveLocationIsRejected() {
        givenProductAndLocation();
        bin.setActive(false);

        assertThatThrownBy(() -> service.request(new AdjustmentRequest(5L, 10L, 1, "x")))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("inactive");
        verify(adjustmentRepository, never()).save(any());
    }

    /** Rule 1: the stock layer refuses to go negative, and the adjustment is not saved as approved. */
    @Test
    void autoAdjustmentThatWouldGoNegativeFails() {
        givenProductAndLocation();
        givenSavedGetsId(1L);
        doThrow(new BusinessRuleException("Not enough stock"))
                .when(stockService).adjust(any(), any(), anyInt(), anyString());

        assertThatThrownBy(() -> service.request(new AdjustmentRequest(5L, 10L, -3, "damaged")))
                .isInstanceOf(BusinessRuleException.class);
    }

    // ------------------------------------------------------------ approve

    @Test
    void approveAppliesStockAndRecordsReviewer() {
        StockAdjustment pending = pending(7L, 25);

        AdjustmentResponse response = service.approve(7L);

        assertThat(response.status()).isEqualTo(AdjustmentStatus.APPROVED);
        assertThat(response.reviewedBy()).isEqualTo("system");   // CurrentUser until Phase 7
        assertThat(pending.getReviewedAt()).isNotNull();
        verify(stockService).adjust(widget, bin, 25, "ADJ-7");
    }

    @Test
    void approveThatStockCannotTakeStaysPending() {
        StockAdjustment pending = pending(7L, -25);
        doThrow(new BusinessRuleException("Not enough stock"))
                .when(stockService).adjust(any(), any(), anyInt(), anyString());

        assertThatThrownBy(() -> service.approve(7L)).isInstanceOf(BusinessRuleException.class);

        // the exception rolls the transaction back, so the database row is untouched;
        // here we only check the service never reached the "saved" step
        verify(adjustmentRepository, never()).flush();
        assertThat(pending.getReviewedBy()).isNull();
    }

    @Test
    void approveTwiceIsRejected() {
        pending(7L, 25).setStatus(AdjustmentStatus.APPROVED);

        assertThatThrownBy(() -> service.approve(7L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("status is APPROVED");
        verifyNoInteractions(stockService);
    }

    @Test
    void approveRejectedAdjustmentIsNotAllowed() {
        pending(7L, 25).setStatus(AdjustmentStatus.REJECTED);

        assertThatThrownBy(() -> service.approve(7L)).isInstanceOf(BusinessRuleException.class);
        verifyNoInteractions(stockService);
    }

    @Test
    void approveUnknownIdIsNotFound() {
        when(adjustmentRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.approve(99L)).isInstanceOf(NotFoundException.class);
    }

    // ------------------------------------------------------------ reject

    @Test
    void rejectChangesStatusAndNeverTouchesStock() {
        pending(7L, 25);

        AdjustmentResponse response = service.reject(7L);

        assertThat(response.status()).isEqualTo(AdjustmentStatus.REJECTED);
        assertThat(response.reviewedBy()).isEqualTo("system");
        verifyNoInteractions(stockService);
    }

    @Test
    void rejectAfterApprovalIsNotAllowed() {
        pending(7L, 25).setStatus(AdjustmentStatus.APPROVED);

        assertThatThrownBy(() -> service.reject(7L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("expected PENDING");
    }

    @Test
    void rejectTwiceIsNotAllowed() {
        pending(7L, 25).setStatus(AdjustmentStatus.REJECTED);

        assertThatThrownBy(() -> service.reject(7L)).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void savedAdjustmentCarriesTheRequester() {
        givenProductAndLocation();
        givenSavedGetsId(1L);

        service.request(new AdjustmentRequest(5L, 10L, 50, "pallet"));

        ArgumentCaptor<StockAdjustment> saved = ArgumentCaptor.forClass(StockAdjustment.class);
        verify(adjustmentRepository).save(saved.capture());
        assertThat(saved.getValue().getRequestedBy()).isEqualTo("system");
        assertThat(saved.getValue().getQuantityChange()).isEqualTo(50);
        verify(stockService, never()).adjust(any(), any(), eq(50), anyString());
    }

    // ------------------------------------------------------------ helpers

    private void givenProductAndLocation() {
        when(productRepository.findById(5L)).thenReturn(Optional.of(widget));
        when(locationRepository.findById(10L)).thenReturn(Optional.of(bin));
    }

    /** The real repository fills in the id on save; the mock has to do it by hand. */
    private void givenSavedGetsId(long id) {
        doAnswer(call -> {
            StockAdjustment adjustment = call.getArgument(0);
            ReflectionTestUtils.setField(adjustment, "id", id);
            return adjustment;
        }).when(adjustmentRepository).save(any(StockAdjustment.class));
    }

    private StockAdjustment pending(long id, int change) {
        StockAdjustment adjustment = new StockAdjustment();
        ReflectionTestUtils.setField(adjustment, "id", id);
        adjustment.setProduct(widget);
        adjustment.setLocation(bin);
        adjustment.setQuantityChange(change);
        adjustment.setReason("test");
        when(adjustmentRepository.findById(id)).thenReturn(Optional.of(adjustment));
        return adjustment;
    }
}
