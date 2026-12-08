package com.maniayya.wms.warehouse;

import com.maniayya.wms.warehouse.entity.Warehouse;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface WarehouseRepository extends JpaRepository<Warehouse, Long>, JpaSpecificationExecutor<Warehouse> {

    boolean existsByCode(String code);

    boolean existsByCodeAndIdNot(String code, Long id);
}
