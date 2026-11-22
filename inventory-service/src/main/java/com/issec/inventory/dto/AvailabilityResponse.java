package com.issec.inventory.dto;

import java.math.BigDecimal;

public record AvailabilityResponse(Long productId, boolean available, Integer stock, BigDecimal unitPrice) {
}
