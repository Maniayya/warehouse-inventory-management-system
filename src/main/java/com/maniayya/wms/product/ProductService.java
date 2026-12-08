package com.maniayya.wms.product;

import com.maniayya.wms.common.Filters;
import com.maniayya.wms.common.PageResponse;
import com.maniayya.wms.exception.BusinessRuleException;
import com.maniayya.wms.exception.ConflictException;
import com.maniayya.wms.exception.NotFoundException;
import com.maniayya.wms.inventory.InventoryRepository;
import com.maniayya.wms.product.dto.ProductRequest;
import com.maniayya.wms.product.dto.ProductResponse;
import com.maniayya.wms.product.entity.Product;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor   // Lombok writes the constructor Spring uses for injection
@Transactional(readOnly = true)
public class ProductService {

    private final ProductRepository productRepository;
    private final ProductMapper productMapper;
    private final InventoryRepository inventoryRepository;

    public PageResponse<ProductResponse> search(
            String sku, String name, String category, Boolean active, Pageable pageable) {
        Specification<Product> filter = Specification.allOf(List.of(
                Filters.contains("sku", sku),
                Filters.contains("name", name),
                Filters.contains("category", category),
                Filters.equalTo("active", active)));
        return PageResponse.from(productRepository.findAll(filter, pageable).map(productMapper::toResponse));
    }

    public ProductResponse get(Long id) {
        return productMapper.toResponse(find(id));
    }

    @Transactional
    public ProductResponse create(ProductRequest request) {
        if (productRepository.existsBySku(request.sku())) {
            throw duplicateSku(request.sku());
        }
        Product product = new Product();
        productMapper.apply(request, product);
        productRepository.save(product);
        log.info("Created product {} (id={})", product.getSku(), product.getId());
        return productMapper.toResponse(product);
    }

    @Transactional
    public ProductResponse update(Long id, ProductRequest request) {
        Product product = find(id);
        if (productRepository.existsBySkuAndIdNot(request.sku(), id)) {
            throw duplicateSku(request.sku());
        }
        if (Boolean.FALSE.equals(request.active())) {
            requireNoStock(product);
        }
        productMapper.apply(request, product);
        productRepository.flush();   // write now so the response shows the new updatedAt
        log.info("Updated product {} (id={})", product.getSku(), id);
        return productMapper.toResponse(product);
    }

    /** Soft delete: stock history will refer to this product, so the row must stay. */
    @Transactional
    public void deactivate(Long id) {
        Product product = find(id);
        requireNoStock(product);
        product.setActive(false);
        log.info("Deactivated product {} (id={})", product.getSku(), id);
    }

    private void requireNoStock(Product product) {
        if (inventoryRepository.existsByProductIdAndQuantityOnHandGreaterThan(product.getId(), 0)) {
            throw new BusinessRuleException(
                    "Cannot deactivate product " + product.getSku() + " while it still has stock");
        }
    }

    private Product find(Long id) {
        return productRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Product not found: " + id));
    }

    private ConflictException duplicateSku(String sku) {
        return new ConflictException("A product with SKU " + sku + " already exists");
    }
}
