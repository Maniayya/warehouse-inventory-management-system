package com.maniayya.wms.upload;

import com.maniayya.wms.upload.entity.UploadJob;
import com.maniayya.wms.upload.entity.UploadStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Collection;
import java.util.List;

public interface UploadJobRepository extends JpaRepository<UploadJob, Long>, JpaSpecificationExecutor<UploadJob> {

    List<UploadJob> findByStatusIn(Collection<UploadStatus> statuses);
}
