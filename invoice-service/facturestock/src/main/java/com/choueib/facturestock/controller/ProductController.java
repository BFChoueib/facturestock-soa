package com.choueib.facturestock.controller;

import com.choueib.facturestock.client.DownstreamUnavailableException;
import com.choueib.facturestock.client.StockClient;
import com.choueib.facturestock.model.Product;
import com.choueib.facturestock.repository.ProductRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.math.BigDecimal;
import java.net.URI;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/v1/products")
@Tag(name = "Products", description = "Manage the product catalog (stock quantities live in stock-service)")
public class ProductController {

    private static final Logger log = LoggerFactory.getLogger(ProductController.class);

    // Same JSON as before: id, name, price, stock
    public record ProductResponse(Long id, String name, BigDecimal price, int stock) {
        static ProductResponse of(Product p, int stock) {
            return new ProductResponse(p.getId(), p.getName(), p.getPrice(), stock);
        }
    }

    private final ProductRepository repository;
    private final StockClient stockClient;

    public ProductController(ProductRepository repository, StockClient stockClient) {
        this.repository = repository;
        this.stockClient = stockClient;
    }

    @GetMapping
    @Operation(summary = "List all products with their stock (read from stock-service over gRPC streaming)")
    public List<ProductResponse> getAll() {
        Map<Long, Integer> levels = levelsOrEmpty();
        return repository.findAll().stream()
                .map(p -> ProductResponse.of(p, levels.getOrDefault(p.getId(), p.getStock())))
                .toList();
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get one product by id (404 if it does not exist)")
    public ProductResponse getOne(@PathVariable Long id) {
        Product product = repository.findById(id).orElseThrow(() -> notFound(id));
        return ProductResponse.of(product, levelsOrEmpty().getOrDefault(id, product.getStock()));
    }

    @PostMapping
    @Operation(summary = "Create a product (201 + Location header, 400 if invalid, 503 if stock-service is down)")
    public ResponseEntity<ProductResponse> create(@Valid @RequestBody Product product) {
        product.setId(null);
        Product saved = repository.save(product);
        try {
            stockClient.set(saved.getId(), saved.getStock());
        } catch (RuntimeException e) {
            repository.deleteById(saved.getId());   // no product without a stock record
            throw e;
        }
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(saved.getId()).toUri();
        return ResponseEntity.created(location).body(ProductResponse.of(saved, saved.getStock()));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update a product and set its stock (404 if unknown, 400 if invalid)")
    public ProductResponse update(@PathVariable Long id, @Valid @RequestBody Product product) {
        if (!repository.existsById(id)) {
            throw notFound(id);
        }
        stockClient.set(id, product.getStock());
        product.setId(id);
        Product saved = repository.save(product);
        return ProductResponse.of(saved, saved.getStock());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete a product (204, 404 if unknown, 409 if used by an invoice)")
    public void delete(@PathVariable Long id) {
        if (!repository.existsById(id)) {
            throw notFound(id);
        }
        repository.deleteById(id);
    }

    @PostMapping("/sync-stock")
    @Operation(summary = "One-time migration: creates in stock-service the stock records that are missing")
    public Map<String, Integer> syncStock() {
        Map<Long, Integer> levels = stockClient.levels();   // fails with 503 if stock-service is down
        int created = 0;
        for (Product p : repository.findAll()) {
            if (!levels.containsKey(p.getId())) {
                stockClient.set(p.getId(), p.getStock());
                created++;
            }
        }
        return Map.of("created", created);
    }

    // Degraded mode: if stock-service is down, the page still loads with the last local values
    private Map<Long, Integer> levelsOrEmpty() {
        try {
            return stockClient.levels();
        } catch (DownstreamUnavailableException e) {
            log.warn("Stock service unavailable, showing local stock values");
            return Collections.emptyMap();
        }
    }

    private ResponseStatusException notFound(Long id) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Product " + id + " not found");
    }
}