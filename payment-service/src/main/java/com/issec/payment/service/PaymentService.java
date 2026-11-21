package com.issec.payment.service;

import com.issec.payment.dto.PaymentRequest;
import com.issec.payment.entity.Payment;
import com.issec.payment.entity.PaymentStatus;
import com.issec.payment.repository.PaymentRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

@Service
public class PaymentService {

    private final PaymentRepository repository;
    private final BigDecimal maxAmount;

    public PaymentService(PaymentRepository repository, @Value("${payment.max-amount}") BigDecimal maxAmount) {
        this.repository = repository;
        this.maxAmount = maxAmount;
    }

    /** Simule un paiement : accepté si le montant ne dépasse pas le plafond, refusé sinon. */
    public Payment process(PaymentRequest request) {
        PaymentStatus status = request.amount().compareTo(maxAmount) <= 0
                ? PaymentStatus.SUCCESS
                : PaymentStatus.FAILED;

        Payment payment = Payment.builder()
                .orderId(request.orderId())
                .amount(request.amount())
                .status(status)
                .createdAt(Instant.now())
                .build();
        return repository.save(payment);
    }

    public Payment findById(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Paiement introuvable : " + id));
    }

    public List<Payment> findByOrderId(Long orderId) {
        return repository.findByOrderId(orderId);
    }
}
