package com.dsp.orderservice.order.api;

import com.dsp.orderservice.order.application.OrderService;
import com.dsp.orderservice.order.domain.Order;
import com.dsp.orderservice.order.domain.OrderStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/orders")
class OrderController {

    private final OrderService orderService;

    OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    record Accepted(UUID orderId, OrderStatus status) {
    }

    @PostMapping
    ResponseEntity<Accepted> create(
            @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 100) String idempotencyKey,
            @Valid @RequestBody CreateOrderRequest request) {
        Order order = orderService.create(request.toCommand(idempotencyKey));
        return ResponseEntity.accepted()
                .location(URI.create("/api/orders/" + order.id()))
                .body(new Accepted(order.id(), order.status()));
    }

    @GetMapping("/{id}")
    OrderResponse get(@PathVariable UUID id) {
        return OrderResponse.from(orderService.get(id));
    }
}
