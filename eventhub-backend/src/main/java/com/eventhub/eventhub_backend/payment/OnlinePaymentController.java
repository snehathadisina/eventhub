package com.eventhub.eventhub_backend.payment;

import com.eventhub.eventhub_backend.dto.PaymentResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequiredArgsConstructor
public class OnlinePaymentController {

    private final OnlinePaymentService onlinePaymentService;

    // Lets the checkout page choose between the Razorpay window and the test card form
    @GetMapping("/api/payments/config")
    public Map<String, Boolean> config() {
        return Map.of("razorpay", onlinePaymentService.isEnabled());
    }

    @PostMapping("/api/bookings/{bookingId}/razorpay/order")
    public OrderInfo order(@PathVariable Long bookingId, @AuthenticationPrincipal Jwt jwt) {
        return onlinePaymentService.createOrder(bookingId, Long.valueOf(jwt.getSubject()));
    }

    @PostMapping("/api/bookings/{bookingId}/razorpay/verify")
    public PaymentResponse verify(@PathVariable Long bookingId,
                                  @Valid @RequestBody VerifyRequest request,
                                  @AuthenticationPrincipal Jwt jwt) {
        return onlinePaymentService.verify(bookingId, Long.valueOf(jwt.getSubject()),
                request.razorpayOrderId(), request.razorpayPaymentId(), request.razorpaySignature());
    }
}