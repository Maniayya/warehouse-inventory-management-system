package com.maniayya.wms.product;

import com.maniayya.wms.product.entity.Product;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;

/** Spring writes the SQL from the method names. */
public interface ProductRepository extends JpaRepository<Product, Long>, JpaSpecificationExecutor<Product> {

    boolean existsBySku(String sku);

    /** Products that can ever be "low": a reorder level of 0 means nobody wants an alert. */
    List<Product> findByActiveTrueAndReorderLevelGreaterThan(int reorderLevel);

    boolean existsBySkuAndIdNot(String sku, Long id);
}
