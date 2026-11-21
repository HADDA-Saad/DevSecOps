package com.issec.inventory.config;

import com.issec.inventory.entity.Product;
import com.issec.inventory.repository.ProductRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.math.BigDecimal;
import java.util.List;

/** Insère quelques produits de test au démarrage si la table est vide. */
@Configuration
public class DataInitializer {

    @Bean
    CommandLineRunner seedProducts(ProductRepository repository) {
        return args -> {
            if (repository.count() == 0) {
                repository.saveAll(List.of(
                        Product.builder().name("Laptop").price(new BigDecimal("1200.00")).quantity(10).build(),
                        Product.builder().name("Smartphone").price(new BigDecimal("800.00")).quantity(25).build(),
                        Product.builder().name("Casque audio").price(new BigDecimal("150.00")).quantity(0).build()));
            }
        };
    }
}
