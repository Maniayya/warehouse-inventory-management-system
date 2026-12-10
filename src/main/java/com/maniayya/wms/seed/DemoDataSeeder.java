package com.maniayya.wms.seed;

import com.maniayya.wms.inventory.StockService;
import com.maniayya.wms.product.ProductRepository;
import com.maniayya.wms.product.entity.Product;
import com.maniayya.wms.user.UserRepository;
import com.maniayya.wms.user.entity.Role;
import com.maniayya.wms.user.entity.User;
import com.maniayya.wms.warehouse.LocationRepository;
import com.maniayya.wms.warehouse.WarehouseRepository;
import com.maniayya.wms.warehouse.entity.Location;
import com.maniayya.wms.warehouse.entity.LocationType;
import com.maniayya.wms.warehouse.entity.Warehouse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Demo data: 2 warehouses with 10 locations each, 50 products, stock for them, and a manager
 * and an operator. Stock is added through StockService, so every unit has a RECEIPT movement
 * like real goods. Runs only when wms.seed.enabled=true, and only once.
 */
@Slf4j
@Component
@Order(2)   // after AdminBootstrap, which creates the admin only while there are no users
@ConditionalOnProperty(name = "wms.seed.enabled", havingValue = "true")
@RequiredArgsConstructor
public class DemoDataSeeder implements ApplicationRunner {

    private static final String FIRST_WAREHOUSE = "CHN-DC";

    private static final List<String> CATEGORIES =
            List.of("Electronics", "Fasteners", "Packaging", "Safety", "Tools");

    private final WarehouseRepository warehouseRepository;
    private final LocationRepository locationRepository;
    private final ProductRepository productRepository;
    private final UserRepository userRepository;
    private final StockService stockService;
    private final PasswordEncoder passwordEncoder;
    private final SeedProperties properties;

    /** One transaction: either all the demo data is there or none of it. */
    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        createUser("manager", Role.MANAGER);
        createUser("operator", Role.OPERATOR);

        if (warehouseRepository.existsByCode(FIRST_WAREHOUSE)) {
            log.info("Demo data is already there, nothing to load");
            return;
        }
        List<Location> bins = new ArrayList<>();
        bins.addAll(createWarehouse(FIRST_WAREHOUSE, "Chennai Distribution Centre", "Sriperumbudur, Chennai"));
        bins.addAll(createWarehouse("BLR-DC", "Bengaluru Distribution Centre", "Hoskote, Bengaluru"));
        createProductsWithStock(bins);
        log.info("Loaded demo data: 2 warehouses, 20 locations, 50 products");
    }

    /** Returns the storage bins, where the demo stock goes. */
    private List<Location> createWarehouse(String code, String name, String address) {
        Warehouse warehouse = new Warehouse();
        warehouse.setCode(code);
        warehouse.setName(name);
        warehouse.setAddress(address);
        warehouseRepository.save(warehouse);

        createLocation(warehouse, "RCV-01", LocationType.RECEIVING);
        createLocation(warehouse, "PCK-01", LocationType.PICKING);
        createLocation(warehouse, "SHP-01", LocationType.SHIPPING);
        List<Location> storage = new ArrayList<>();
        for (int bin = 1; bin <= 7; bin++) {
            storage.add(createLocation(warehouse, "A-%02d".formatted(bin), LocationType.STORAGE));
        }
        return storage;
    }

    private Location createLocation(Warehouse warehouse, String code, LocationType type) {
        Location location = new Location();
        location.setWarehouse(warehouse);
        location.setCode(code);
        location.setType(type);
        location.setCapacity(1000);
        return locationRepository.save(location);
    }

    private void createProductsWithStock(List<Location> bins) {
        for (int i = 0; i < 50; i++) {
            String category = CATEGORIES.get(i % CATEGORIES.size());
            Product product = new Product();
            product.setSku("%s-%03d".formatted(category.substring(0, 3).toUpperCase(), i + 1));
            product.setName(category + " item " + (i + 1));
            product.setCategory(category);
            product.setUnitOfMeasure("EA");
            product.setReorderLevel(20);
            product.setUnitPrice(BigDecimal.valueOf(100 + i * 35L, 2));   // 1.00 to 18.15
            productRepository.save(product);

            // every 8th product is nearly out, so the low-stock report has something to show
            int quantity = i % 8 == 0 ? 5 : 40 + (i % 5) * 30;
            stockService.receive(product, bins.get(i % bins.size()), quantity, "SEED");
        }
    }

    private void createUser(String username, Role role) {
        String password = properties.userPassword();
        if (password == null || password.isBlank() || userRepository.existsByUsername(username)) {
            return;
        }
        User user = new User();
        user.setUsername(username);
        user.setEmail(username + "@wms.local");
        user.setPasswordHash(passwordEncoder.encode(password));
        user.setRole(role);
        userRepository.save(user);
        log.info("Created demo user '{}' with role {}", username, role);
    }
}
