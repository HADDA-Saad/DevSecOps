package com.issec.order.service;

import com.issec.order.client.ClientDtos.AvailabilityResponse;
import com.issec.order.client.ClientDtos.PaymentRequest;
import com.issec.order.client.ClientDtos.PaymentResponse;
import com.issec.order.client.ClientDtos.StockRequest;
import com.issec.order.client.InventoryClient;
import com.issec.order.client.PaymentClient;
import com.issec.order.dto.OrderRequest;
import com.issec.order.entity.Order;
import com.issec.order.entity.OrderStatus;
import com.issec.order.repository.OrderRepository;
import feign.FeignException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

@Service
@RequiredArgsConstructor
public class OrderService {

    private final OrderRepository repository;
    private final InventoryClient inventoryClient;
    private final PaymentClient paymentClient;

    /**
     * Workflow : vérifier le stock -> enregistrer la commande -> réserver le stock -> payer.
     * Si le paiement est refusé, le stock réservé est remis (compensation).
     */
    public Order create(OrderRequest request) {
        // 1. Vérification du stock et récupération du prix (404 propagé si le produit n'existe pas)
        AvailabilityResponse availability = inventoryClient.checkAvailability(request.productId(), request.quantity());
        if (!availability.available()) {
            return save(request, null, OrderStatus.OUT_OF_STOCK);
        }

        // 2. Enregistrement de la commande pour obtenir son id (nécessaire au paiement)
        BigDecimal total = availability.unitPrice().multiply(BigDecimal.valueOf(request.quantity()));
        Order order = save(request, total, OrderStatus.PENDING);

        // 3. Réservation du stock (409 si le stock a changé entre-temps)
        StockRequest stock = new StockRequest(request.quantity());
        try {
            inventoryClient.reserve(request.productId(), stock);
        } catch (FeignException.Conflict e) {
            return updateStatus(order, OrderStatus.OUT_OF_STOCK);
        }

        // 4. Paiement ; en cas d'échec, on remet le stock
        PaymentResponse payment = paymentClient.pay(new PaymentRequest(order.getId(), total));
        if (!"SUCCESS".equals(payment.status())) {
            inventoryClient.release(request.productId(), stock);
            return updateStatus(order, OrderStatus.PAYMENT_FAILED);
        }
        return updateStatus(order, OrderStatus.CONFIRMED);
    }

    public List<Order> findAll() {
        return repository.findAll();
    }

    public Order findById(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Commande introuvable : " + id));
    }

    private Order save(OrderRequest request, BigDecimal total, OrderStatus status) {
        return repository.save(Order.builder()
                .productId(request.productId())
                .quantity(request.quantity())
                .totalAmount(total)
                .status(status)
                .createdAt(Instant.now())
                .build());
    }

    private Order updateStatus(Order order, OrderStatus status) {
        order.setStatus(status);
        return repository.save(order);
    }
}
