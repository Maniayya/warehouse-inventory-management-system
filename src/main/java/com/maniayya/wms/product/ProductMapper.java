package com.maniayya.wms.product;

import com.maniayya.wms.product.dto.ProductRequest;
import com.maniayya.wms.product.dto.ProductResponse;
import com.maniayya.wms.product.entity.Product;
import org.springframework.stereotype.Component;

@Component
public class ProductMapper {

    /** Copies request values onto a new or existing entity. */
    public void apply(ProductRequest request, Product product) {
        product.setSku(request.sku());
        product.setName(request.name());
        product.setDescription(request.description());
        product.setCategory(request.category());
        product.setUnitOfMeasure(request.unitOfMeasure());
        product.setReorderLevel(request.reorderLevel());
        product.setUnitPrice(request.unitPrice());
        if (request.active() != null) {
            product.setActive(request.active());
        }
    }

    public ProductResponse toResponse(Product product) {
        return new ProductResponse(
                product.getId(),
                product.getSku(),
                product.getName(),
                product.getDescription(),
                product.getCategory(),
                product.getUnitOfMeasure(),
                product.getReorderLevel(),
                product.getUnitPrice(),
                product.isActive(),
                product.getCreatedAt(),
                product.getUpdatedAt());
    }
}
