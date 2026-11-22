package com.issec.order.client;

import java.math.BigDecimal;

/** Contrats HTTP des services Inventory et Payment utilisés par Order. */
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
