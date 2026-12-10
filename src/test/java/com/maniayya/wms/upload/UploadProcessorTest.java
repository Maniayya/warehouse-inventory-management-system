package com.maniayya.wms.upload;

import com.maniayya.wms.exception.ConflictException;
import com.maniayya.wms.product.ProductService;
import com.maniayya.wms.product.dto.ProductRequest;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** One bad row must not stop the others, and a job must never be left half-finished. */
@ExtendWith(MockitoExtension.class)
class UploadProcessorTest {

    private static final String HEADER = "sku,name,unitOfMeasure,reorderLevel,unitPrice\n";
    private static ValidatorFactory validatorFactory;

    @Mock ProductService productService;
    @Mock UploadJobTracker tracker;
    @Captor ArgumentCaptor<List<String>> errors;

    private UploadProcessor processor;

    @BeforeAll
    static void startValidator() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
    }

    @AfterAll
    static void stopValidator() {
        validatorFactory.close();
    }

    @BeforeEach
    void setUp() {
        processor = new UploadProcessor(new ProductCsvReader(), productService,
                validatorFactory.getValidator(), tracker);
    }

    private void process(String csv) {
        processor.process(1L, csv.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void goodRowsAreImportedAndBadOnesReported() {
        process(HEADER + "A,Alpha,EA,1,1\nB,,EA,-5,1\nC,Gamma,EA,xx,1\nD,Delta,EA,1,1\n");

        verify(productService, times(2)).create(any());
        verify(tracker).start(1L, 4);
        verify(tracker).complete(eq(1L), eq(2), eq(2), errors.capture());
        assertThat(errors.getValue()).hasSize(2);
        assertThat(errors.getValue().get(0)).startsWith("Row 3:").contains("name:").contains("reorderLevel:");
        assertThat(errors.getValue().get(1)).startsWith("Row 4:").contains("not a whole number");
    }

    @Test
    void existingSkuFailsThatRowOnly() {
        when(productService.create(argThat((ProductRequest p) -> p != null && p.sku().equals("A"))))
                .thenThrow(new ConflictException("A product with SKU A already exists"));
        when(productService.create(argThat((ProductRequest p) -> p != null && p.sku().equals("B"))))
                .thenReturn(null);

        process(HEADER + "A,Alpha,EA,1,1\nB,Beta,EA,1,1\n");

        verify(tracker).complete(eq(1L), eq(1), eq(1), errors.capture());
        assertThat(errors.getValue()).containsExactly("Row 2: A product with SKU A already exists");
    }

    @Test
    void unreadableFileFailsTheJob() {
        process("only,two\n1,2\n");

        verify(tracker).fail(eq(1L), argThat(reason -> reason.startsWith("Missing column")));
        verify(tracker, never()).complete(any(), anyInt(), anyInt(), any());
    }

    @Test
    void unexpectedErrorFailsTheJobInsteadOfLeavingItProcessing() {
        when(productService.create(any())).thenThrow(new IllegalStateException("database gone"));

        process(HEADER + "A,Alpha,EA,1,1\n");

        verify(tracker).fail(1L, "Unexpected error while processing the file");
    }

    @Test
    void progressIsSavedDuringLongFilesAndErrorsAreCapped() {
        int rows = 250;
        process(HEADER + "A,Alpha,EA,bad,1\n".repeat(rows));

        verify(tracker, times(2)).progress(eq(1L), eq(0), anyInt(), any());   // after 100 and 200 rows
        verify(tracker).complete(eq(1L), eq(0), eq(rows), errors.capture());
        assertThat(errors.getValue()).hasSize(UploadProcessor.MAX_ERRORS_KEPT + 1);
        assertThat(errors.getValue().getLast()).isEqualTo("... and 150 more failed rows");
    }
}
