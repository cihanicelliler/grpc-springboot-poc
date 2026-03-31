package com.example.grpcpoc.rest;

import com.example.grpcpoc.domain.Product;
import com.example.grpcpoc.dto.ProductDTO;
import com.example.grpcpoc.service.ProductService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

/**
 * REST controller exposing the same 5 CRUD operations as the gRPC service.
 *
 * Base path: /api/products
 *
 * Endpoints:
 *   POST   /api/products          → Create product
 *   GET    /api/products/{id}     → Get product by ID
 *   GET    /api/products          → Get all products
 *   PUT    /api/products/{id}     → Update product
 *   DELETE /api/products/{id}     → Delete product
 */
@RestController
@RequestMapping("/api/products")
@RequiredArgsConstructor
@Slf4j
public class ProductRestController {

    private final ProductService productService;

    // ─────────────────────────────────────────────
    //  POST /api/products
    // ─────────────────────────────────────────────

    @PostMapping
    public ResponseEntity<?> createProduct(@RequestBody ProductDTO dto) {
        try {
            log.info("[REST] POST /api/products — name={}, category={}", dto.getName(), dto.getCategory());
            Product product = productService.create(dto);
            return ResponseEntity.status(HttpStatus.CREATED).body(toDTO(product));
        } catch (Exception e) {
            log.error("[REST] CreateProduct failed", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", e.getMessage()));
        }
    }

    // ─────────────────────────────────────────────
    //  GET /api/products/{id}
    // ─────────────────────────────────────────────

    @GetMapping("/{id}")
    public ResponseEntity<?> getProduct(@PathVariable Long id) {
        try {
            log.info("[REST] GET /api/products/{}", id);
            Product product = productService.findById(id);
            return ResponseEntity.ok(toDTO(product));
        } catch (NoSuchElementException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            log.error("[REST] GetProduct failed", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", e.getMessage()));
        }
    }

    // ─────────────────────────────────────────────
    //  GET /api/products
    // ─────────────────────────────────────────────

    @GetMapping
    public ResponseEntity<?> getAllProducts() {
        try {
            log.info("[REST] GET /api/products");
            List<ProductDTO> products = productService.findAll().stream()
                    .map(this::toDTO)
                    .toList();
            return ResponseEntity.ok(Map.of(
                    "success", true,
                    "count", products.size(),
                    "products", products
            ));
        } catch (Exception e) {
            log.error("[REST] GetAllProducts failed", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", e.getMessage()));
        }
    }

    // ─────────────────────────────────────────────
    //  PUT /api/products/{id}
    // ─────────────────────────────────────────────

    @PutMapping("/{id}")
    public ResponseEntity<?> updateProduct(@PathVariable Long id, @RequestBody ProductDTO dto) {
        try {
            log.info("[REST] PUT /api/products/{}", id);
            Product updated = productService.update(id, dto);
            return ResponseEntity.ok(toDTO(updated));
        } catch (NoSuchElementException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            log.error("[REST] UpdateProduct failed", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", e.getMessage()));
        }
    }

    // ─────────────────────────────────────────────
    //  DELETE /api/products/{id}
    // ─────────────────────────────────────────────

    @DeleteMapping("/{id}")
    public ResponseEntity<?> deleteProduct(@PathVariable Long id) {
        try {
            log.info("[REST] DELETE /api/products/{}", id);
            productService.delete(id);
            return ResponseEntity.ok(Map.of(
                    "success", true,
                    "message", "Product with id " + id + " deleted successfully"
            ));
        } catch (NoSuchElementException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            log.error("[REST] DeleteProduct failed", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", e.getMessage()));
        }
    }

    // ─────────────────────────────────────────────
    //  Helper: JPA Product → ProductDTO
    // ─────────────────────────────────────────────

    private ProductDTO toDTO(Product p) {
        return ProductDTO.builder()
                .id(p.getId())
                .name(p.getName())
                .description(p.getDescription())
                .price(p.getPrice())
                .category(p.getCategory())
                .createdAt(p.getCreatedAt())
                .build();
    }
}
