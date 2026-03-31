package com.example.grpcpoc.service;

import com.example.grpcpoc.domain.Product;
import com.example.grpcpoc.dto.ProductDTO;
import com.example.grpcpoc.repository.ProductRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.NoSuchElementException;

/**
 * Business logic layer — shared by both gRPC and REST endpoints.
 * All database interactions go through this service.
 */
@Service
@RequiredArgsConstructor
public class ProductService {

    private final ProductRepository repository;

    // ─────────────────────────────────────────────
    //  Create
    // ─────────────────────────────────────────────

    @Transactional
    public Product create(ProductDTO dto) {
        Product product = Product.builder()
                .name(dto.getName())
                .description(dto.getDescription())
                .price(dto.getPrice())
                .category(dto.getCategory())
                .build();
        return repository.save(product);
    }

    // ─────────────────────────────────────────────
    //  Read
    // ─────────────────────────────────────────────

    @Transactional(readOnly = true)
    public Product findById(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Product not found with id: " + id));
    }

    @Transactional(readOnly = true)
    public List<Product> findAll() {
        return repository.findAll();
    }

    // ─────────────────────────────────────────────
    //  Update
    // ─────────────────────────────────────────────

    @Transactional
    public Product update(Long id, ProductDTO dto) {
        Product product = findById(id);

        if (dto.getName() != null && !dto.getName().isBlank()) {
            product.setName(dto.getName());
        }
        if (dto.getDescription() != null) {
            product.setDescription(dto.getDescription());
        }
        if (dto.getPrice() != null && dto.getPrice().compareTo(BigDecimal.ZERO) > 0) {
            product.setPrice(dto.getPrice());
        }
        if (dto.getCategory() != null && !dto.getCategory().isBlank()) {
            product.setCategory(dto.getCategory());
        }

        return repository.save(product);
    }

    // ─────────────────────────────────────────────
    //  Delete
    // ─────────────────────────────────────────────

    @Transactional
    public void delete(Long id) {
        if (!repository.existsById(id)) {
            throw new NoSuchElementException("Product not found with id: " + id);
        }
        repository.deleteById(id);
    }
}
