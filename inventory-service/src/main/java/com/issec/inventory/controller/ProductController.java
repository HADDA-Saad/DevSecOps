package com.issec.inventory.controller;

import com.issec.inventory.dto.AvailabilityResponse;
import com.issec.inventory.dto.ProductRequest;
import com.issec.inventory.dto.StockRequest;
import com.issec.inventory.entity.Product;
import com.issec.inventory.service.ProductService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/products")
@RequiredArgsConstructor
public class ProductController {

    private final ProductService service;

    @GetMapping
    public List<Product> findAll() {
        return service.findAll();
    }

    @GetMapping("/{id}")
    public Product findById(@PathVariable Long id) {
        return service.findById(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Product create(@Valid @RequestBody ProductRequest request) {
        return service.create(request);
    }

    @GetMapping("/{id}/availability")
    public AvailabilityResponse availability(@PathVariable Long id, @RequestParam int quantity) {
        return service.checkAvailability(id, quantity);
    }

    @PostMapping("/{id}/reserve")
    public Product reserve(@PathVariable Long id, @Valid @RequestBody StockRequest request) {
        return service.reserve(id, request.quantity());
    }

    @PostMapping("/{id}/release")
    public Product release(@PathVariable Long id, @Valid @RequestBody StockRequest request) {
        return service.release(id, request.quantity());
    }
}
