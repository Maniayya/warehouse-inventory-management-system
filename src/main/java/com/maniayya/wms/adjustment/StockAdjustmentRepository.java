package com.maniayya.wms.adjustment;

import com.maniayya.wms.adjustment.entity.StockAdjustment;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface StockAdjustmentRepository
        extends JpaRepository<StockAdjustment, Long>, JpaSpecificationExecutor<StockAdjustment> {

    @Override
    @EntityGraph(attributePaths = {"product", "location"})
    Page<StockAdjustment> findAll(Specification<StockAdjustment> filter, Pageable pageable);
}
