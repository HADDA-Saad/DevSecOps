package com.issec.payment.controller;

import com.issec.payment.dto.PaymentRequest;
import com.issec.payment.entity.Payment;
import com.issec.payment.service.PaymentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/payments")
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentService service;

    /** Le statut HTTP 201 indique la création. Le champ status porte le résultat métier. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Payment process(@Valid @RequestBody PaymentRequest request) {
        return service.process(request);
    }

    @GetMapping("/{id}")
    public Payment findById(@PathVariable Long id) {
        return service.findById(id);
    }

    @GetMapping("/order/{orderId}")
    public List<Payment> findByOrderId(@PathVariable Long orderId) {
        return service.findByOrderId(orderId);
    }
}
