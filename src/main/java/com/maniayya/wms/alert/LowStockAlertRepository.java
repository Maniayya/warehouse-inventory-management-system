package com.maniayya.wms.alert;

import com.maniayya.wms.alert.entity.AlertStatus;
import com.maniayya.wms.alert.entity.LowStockAlert;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;

public interface LowStockAlertRepository
        extends JpaRepository<LowStockAlert, Long>, JpaSpecificationExecutor<LowStockAlert> {

    @Override
    @EntityGraph(attributePaths = "product")
    Page<LowStockAlert> findAll(Specification<LowStockAlert> filter, Pageable pageable);

    List<LowStockAlert> findByStatus(AlertStatus status);
}
