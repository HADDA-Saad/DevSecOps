package com.issec.order.client;

import java.math.BigDecimal;

/**
 * Copies locales des formats échangés avec les autres services.
 * Chaque microservice définit ses propres DTO : aucun code partagé, couplage minimal.
 */
public final class ClientDtos {

    private ClientDtos() {
    }

    public record AvailabilityResponse(Long productId, boolean available, Integer stock, BigDecimal unitPrice) {
    }

    public record StockRequest(Integer quantity) {
    }

    public record PaymentRequest(Long orderId, BigDecimal amount) {
    }

    public record PaymentResponse(Long id, Long orderId, BigDecimal amount, String status) {
    }
}
