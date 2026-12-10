package com.maniayya.wms.inventory;

import com.maniayya.wms.inventory.entity.Inventory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import com.maniayya.wms.warehouse.entity.LocationType;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface InventoryRepository extends JpaRepository<Inventory, Long>, JpaSpecificationExecutor<Inventory> {

    /** The entity graph loads product, location and warehouse in the same query (no N+1 queries). */
    @Override
    @EntityGraph(attributePaths = {"product", "location", "location.warehouse"})
    Page<Inventory> findAll(Specification<Inventory> filter, Pageable pageable);

    Optional<Inventory> findByProductIdAndLocationId(Long productId, Long locationId);

    /** Stock that can be promised to an order, oldest inventory row first (FIFO). */
    @Query("""
            select i from Inventory i
            where i.product.id = :productId
              and i.location.warehouse.id = :warehouseId
              and i.location.type in :types
              and i.location.active = true
              and i.quantityOnHand > i.quantityReserved
            order by i.createdAt asc, i.id asc
            """)
    List<Inventory> findAllocatable(@Param("productId") Long productId,
                                    @Param("warehouseId") Long warehouseId,
                                    @Param("types") Collection<LocationType> types);

    /** Everything physically in stock, for reports. A null warehouse means all of them. */
    @Query("""
            select i from Inventory i
            join fetch i.product
            join fetch i.location l
            join fetch l.warehouse w
            where i.quantityOnHand > 0
              and (:warehouseId is null or w.id = :warehouseId)
            """)
    List<Inventory> findStock(@Param("warehouseId") Long warehouseId);

    // Used to block deactivating something that still holds stock
    boolean existsByProductIdAndQuantityOnHandGreaterThan(Long productId, int quantity);

    boolean existsByLocationIdAndQuantityOnHandGreaterThan(Long locationId, int quantity);

    boolean existsByLocationWarehouseIdAndQuantityOnHandGreaterThan(Long warehouseId, int quantity);
}
