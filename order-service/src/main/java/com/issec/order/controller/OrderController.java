package com.issec.order.controller;

import com.issec.order.dto.OrderRequest;
import com.issec.order.entity.Order;
import com.issec.order.service.OrderService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

@RestController
@RequestMapping("/api/orders")
@RequiredArgsConstructor
public class OrderController {

    private final OrderService service;

    /** Le statut HTTP 201 indique la création. Le champ status porte le résultat métier. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Order create(@Valid @RequestBody OrderRequest request, JwtAuthenticationToken caller) {
        return service.create(request, caller.getToken().getSubject());
    }

    @GetMapping
    public List<Order> findAll() {
        return service.findAll();
    }

    @GetMapping("/{id}")
    public Order findById(@PathVariable Long id, JwtAuthenticationToken caller) {
        boolean admin = caller.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_admin"));
        return service.findById(id, caller.getToken().getSubject(), admin);
    }
}
