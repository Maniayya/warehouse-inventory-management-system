package com.maniayya.wms.inventory;

import com.maniayya.wms.inventory.entity.Inventory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Optional;

public interface InventoryRepository extends JpaRepository<Inventory, Long>, JpaSpecificationExecutor<Inventory> {

    /** The entity graph loads product, location and warehouse in the same query (no N+1 queries). */
    @Override
    @EntityGraph(attributePaths = {"product", "location", "location.warehouse"})
    Page<Inventory> findAll(Specification<Inventory> filter, Pageable pageable);

    Optional<Inventory> findByProductIdAndLocationId(Long productId, Long locationId);

    // Used to block deactivating something that still holds stock
    boolean existsByProductIdAndQuantityOnHandGreaterThan(Long productId, int quantity);

    boolean existsByLocationIdAndQuantityOnHandGreaterThan(Long locationId, int quantity);

    boolean existsByLocationWarehouseIdAndQuantityOnHandGreaterThan(Long warehouseId, int quantity);
}
