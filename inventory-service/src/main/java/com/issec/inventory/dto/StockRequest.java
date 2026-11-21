package com.issec.inventory.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/** Corps des requêtes reserve/release : quantité à retirer ou à remettre en stock. */
public record StockRequest(@NotNull @Positive Integer quantity) {
}
