package com.maniayya.wms.outbound;

import com.maniayya.wms.outbound.entity.OutboundOrder;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;

import java.util.Optional;

public interface OutboundOrderRepository
        extends JpaRepository<OutboundOrder, Long>, JpaSpecificationExecutor<OutboundOrder> {

    @Override
    @EntityGraph(attributePaths = "warehouse")
    Page<OutboundOrder> findAll(Specification<OutboundOrder> filter, Pageable pageable);

    /** Raises the order's version on every commit, so two requests cannot both act on it. */
    @Lock(LockModeType.OPTIMISTIC_FORCE_INCREMENT)
    Optional<OutboundOrder> findWithLockById(Long id);
}
