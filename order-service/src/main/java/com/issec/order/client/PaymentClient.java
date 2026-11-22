package com.issec.order.client;

import com.issec.order.client.ClientDtos.PaymentRequest;
import com.issec.order.client.ClientDtos.PaymentResponse;
import com.issec.order.security.PaymentCredentials;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

@FeignClient(configuration = PaymentCredentials.class, name = "payment-service", url = "${services.payment.url}")
public interface PaymentClient {

    @PostMapping("/api/payments")
    PaymentResponse pay(@RequestBody PaymentRequest request);
}
