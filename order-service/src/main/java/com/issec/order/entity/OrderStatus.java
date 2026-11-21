package com.issec.order.entity;

public enum OrderStatus {
    PENDING,         // commande enregistrée, traitement en cours
    CONFIRMED,       // stock réservé et paiement accepté
    OUT_OF_STOCK,    // stock insuffisant
    PAYMENT_FAILED   // paiement refusé, stock remis
}
