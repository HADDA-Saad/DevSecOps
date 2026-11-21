package com.issec.inventory.service;

import com.issec.inventory.dto.AvailabilityResponse;
import com.issec.inventory.dto.ProductRequest;
import com.issec.inventory.entity.Product;
import com.issec.inventory.repository.ProductRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
@RequiredArgsConstructor
public class ProductService {

    private final ProductRepository repository;

    public List<Product> findAll() {
        return repository.findAll();
    }

    public Product findById(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Produit introuvable : " + id));
    }

    public Product create(ProductRequest request) {
        Product product = Product.builder()
                .name(request.name())
                .price(request.price())
                .quantity(request.quantity())
                .build();
        return repository.save(product);
    }

    public AvailabilityResponse checkAvailability(Long id, int quantity) {
        Product product = findById(id);
        return new AvailabilityResponse(id, product.getQuantity() >= quantity, product.getQuantity(), product.getPrice());
    }

    /** Retire la quantité du stock. Renvoie 409 si le stock est insuffisant. */
    @Transactional
    public Product reserve(Long id, int quantity) {
        Product product = findById(id);
        if (product.getQuantity() < quantity) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Stock insuffisant pour le produit " + id);
        }
        product.setQuantity(product.getQuantity() - quantity);
        return product; // @Transactional : la modification est enregistrée automatiquement en fin de méthode
    }

    /** Remet la quantité en stock (compensation si le paiement échoue). */
    @Transactional
    public Product release(Long id, int quantity) {
        Product product = findById(id);
        product.setQuantity(product.getQuantity() + quantity);
        return product;
    }
}
