package com.issec.order.entity;

public enum OrderStatus {
    PENDING,
    CONFIRMED,       // stock réservé et paiement accepté
    OUT_OF_STOCK,
    PAYMENT_FAILED   // paiement refusé, stock remis
}
