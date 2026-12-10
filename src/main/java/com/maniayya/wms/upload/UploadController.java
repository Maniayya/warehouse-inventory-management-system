package com.maniayya.wms.upload;

import com.maniayya.wms.common.PageResponse;
import com.maniayya.wms.upload.dto.UploadJobResponse;
import com.maniayya.wms.upload.entity.UploadStatus;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;

@Tag(name = "Bulk uploads")
@RestController
@RequestMapping("/api/v1/uploads")
@RequiredArgsConstructor
public class UploadController {

    private final UploadService uploadService;

    @Operation(summary = "Upload a products CSV; returns 202 and a job to poll")
    @PostMapping(path = "/products", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<UploadJobResponse> uploadProducts(@RequestPart("file") MultipartFile file) {
        UploadJobResponse job = uploadService.submit(file);
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/v1/uploads/{id}").buildAndExpand(job.id()).toUri();
        return ResponseEntity.accepted().location(location).body(job);
    }

    @GetMapping
    public PageResponse<UploadJobResponse> search(
            @RequestParam(required = false) UploadStatus status,
            @ParameterObject @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC)
            Pageable pageable) {
        return uploadService.search(status, pageable);
    }

    @GetMapping("/{id}")
    public UploadJobResponse get(@PathVariable Long id) {
        return uploadService.get(id);
    }
}
