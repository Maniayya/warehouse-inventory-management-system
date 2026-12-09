package com.maniayya.wms.inbound;

import com.maniayya.wms.inbound.entity.InboundOrder;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;

import java.util.Optional;

public interface InboundOrderRepository
        extends JpaRepository<InboundOrder, Long>, JpaSpecificationExecutor<InboundOrder> {

    @Override
    @EntityGraph(attributePaths = "warehouse")
    Page<InboundOrder> findAll(Specification<InboundOrder> filter, Pageable pageable);

    /**
     * Loads the order and always raises its version when the transaction commits.
     * If two requests work on the same order, the second one fails and is retried,
     * and then sees the new status.
     */
    @Lock(LockModeType.OPTIMISTIC_FORCE_INCREMENT)
    Optional<InboundOrder> findWithLockById(Long id);
}
