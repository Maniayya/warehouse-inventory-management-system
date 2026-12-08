package com.maniayya.wms.inventory;

import com.maniayya.wms.common.Filters;
import com.maniayya.wms.common.PageResponse;
import com.maniayya.wms.inventory.dto.StockMovementResponse;
import com.maniayya.wms.inventory.entity.MovementType;
import com.maniayya.wms.inventory.entity.StockMovement;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StockMovementService {

    private final StockMovementRepository movementRepository;
    private final InventoryMapper inventoryMapper;

    public PageResponse<StockMovementResponse> search(
            Long productId, MovementType type, Instant from, Instant to, Pageable pageable) {
        Specification<StockMovement> filter = Specification.allOf(List.of(
                Filters.equalTo("product.id", productId),
                Filters.equalTo("type", type),
                createdFrom(from),
                createdTo(to)));
        return PageResponse.from(movementRepository.findAll(filter, pageable).map(inventoryMapper::toResponse));
    }

    private Specification<StockMovement> createdFrom(Instant from) {
        if (from == null) {
            return Specification.unrestricted();
        }
        return (root, query, builder) -> builder.greaterThanOrEqualTo(root.get("createdAt"), from);
    }

    private Specification<StockMovement> createdTo(Instant to) {
        if (to == null) {
            return Specification.unrestricted();
        }
        return (root, query, builder) -> builder.lessThanOrEqualTo(root.get("createdAt"), to);
    }
}
