package com.maniayya.wms.upload;

import com.maniayya.wms.exception.BusinessRuleException;
import com.maniayya.wms.upload.dto.UploadJobResponse;
import com.maniayya.wms.upload.entity.UploadJob;
import com.maniayya.wms.upload.entity.UploadStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class UploadServiceTest {

    @Mock UploadJobRepository jobRepository;
    @Mock UploadJobTracker tracker;
    @Mock UploadProcessor processor;
    @Spy UploadJobMapper mapper;

    private UploadService service;

    @BeforeEach
    void setUp() {
        service = new UploadService(jobRepository, tracker, processor, mapper);
    }

    private MockMultipartFile file(String name, String content) {
        return new MockMultipartFile("file", name, "text/csv", content.getBytes());
    }

    private void savedJobGetsId() {
        doAnswer(call -> {
            ReflectionTestUtils.setField((UploadJob) call.getArgument(0), "id", 7L);
            return call.getArgument(0);
        }).when(jobRepository).save(any(UploadJob.class));
    }

    @Test
    void savesAPendingJobAndHandsTheBytesToTheProcessor() {
        savedJobGetsId();

        UploadJobResponse response = service.submit(file("C:\\temp\\products.csv", "sku\n"));

        assertThat(response.id()).isEqualTo(7L);
        assertThat(response.status()).isEqualTo(UploadStatus.PENDING);
        assertThat(response.fileName()).isEqualTo("products.csv");
        assertThat(response.createdBy()).isEqualTo("system");
        verify(processor).process(7L, "sku\n".getBytes());
    }

    @Test
    void emptyFileIsRefused() {
        assertThatThrownBy(() -> service.submit(file("a.csv", ""))).isInstanceOf(BusinessRuleException.class);
        verifyNoInteractions(jobRepository, processor);
    }

    @Test
    void onlyCsvFilesAreAccepted() {
        assertThatThrownBy(() -> service.submit(file("a.xlsx", "x")))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining(".csv");
        verifyNoInteractions(jobRepository, processor);
    }

    @Test
    void fullQueueMarksTheJobFailed() {
        savedJobGetsId();
        doThrow(new TaskRejectedException("full")).when(processor).process(eq(7L), any());

        assertThatThrownBy(() -> service.submit(file("a.csv", "x"))).isInstanceOf(TaskRejectedException.class);

        verify(tracker).fail(eq(7L), anyString());
    }
}
