package com.issec.order.client;

import com.issec.order.client.ClientDtos.AvailabilityResponse;
import com.issec.order.client.ClientDtos.StockRequest;
import com.issec.order.security.InventoryCredentials;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.*;

@FeignClient(configuration = InventoryCredentials.class, name = "inventory-service", url = "${services.inventory.url}")
public interface InventoryClient {

    @GetMapping("/api/products/{id}/availability")
    AvailabilityResponse checkAvailability(@PathVariable("id") Long id, @RequestParam("quantity") int quantity);

    @PostMapping("/api/products/{id}/reserve")
    void reserve(@PathVariable("id") Long id, @RequestBody StockRequest request);

    @PostMapping("/api/products/{id}/release")
    void release(@PathVariable("id") Long id, @RequestBody StockRequest request);
}
