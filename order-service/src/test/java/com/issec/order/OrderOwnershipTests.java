package com.issec.order;

import com.issec.order.entity.Order;
import com.issec.order.repository.OrderRepository;
import com.issec.order.service.OrderService;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class OrderOwnershipTests {
    @Test
    void accesSelonLeProprietaireEtLeRole() {
        OrderRepository repo = mock(OrderRepository.class);
        OrderService service = new OrderService(repo, null, null);
        Order order = Order.builder().ownerId("alice").build();
        when(repo.findById(1L)).thenReturn(Optional.of(order));
        assertThat(service.findById(1L, "alice", false)).isSameAs(order);
        assertThatThrownBy(() -> service.findById(1L, "carol", false)).isInstanceOfSatisfying(
                ResponseStatusException.class, ex -> assertThat(ex.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
        assertThat(service.findById(1L, "bob", true)).isSameAs(order);
        order.setOwnerId(null);
        assertThatThrownBy(() -> service.findById(1L, "alice", false)).isInstanceOfSatisfying(
                ResponseStatusException.class, ex -> assertThat(ex.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
        assertThat(service.findById(1L, "bob", true)).isSameAs(order);
    }
}
