package com.issec.inventory.dto;

import java.math.BigDecimal;

/** Réponse renvoyée à Order Service : le stock suffit-il, et à quel prix unitaire ? */
public record AvailabilityResponse(Long productId, boolean available, Integer stock, BigDecimal unitPrice) {
}
