package com.maniayya.wms.inventory;

import com.maniayya.wms.inventory.entity.StockMovement;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface StockMovementRepository
        extends JpaRepository<StockMovement, Long>, JpaSpecificationExecutor<StockMovement> {

    @Override
    @EntityGraph(attributePaths = {"product", "fromLocation", "toLocation"})
    Page<StockMovement> findAll(Specification<StockMovement> filter, Pageable pageable);

    /** Movements in [from, to), with what the reports read, in one query. */
    @Query("""
            select m from StockMovement m
            join fetch m.product
            left join fetch m.fromLocation
            left join fetch m.toLocation
            where m.createdAt >= :from and m.createdAt < :to
            """)
    List<StockMovement> findBetween(@Param("from") Instant from, @Param("to") Instant to);
}
