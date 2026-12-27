package com.eventhub.eventhub_backend.payment;

import com.eventhub.eventhub_backend.dto.PaymentResponse;
import com.eventhub.eventhub_backend.service.PaymentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;

@Slf4j
@Service
@RequiredArgsConstructor
public class OnlinePaymentService {

    private final PaymentService paymentService;
    private final RazorpayClient razorpay;

    public boolean isEnabled() {
        return razorpay.isConfigured();
    }

    public OrderInfo createOrder(Long bookingId, Long userId) {
        requireEnabled();
        BigDecimal amount = paymentService.payableAmount(bookingId, userId);
        long paise = PaymentService.toPaise(amount);
        if (paise < 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This booking does not need an online payment");
        }
        RazorpayClient.Order order = razorpay.createOrder(paise, receipt(bookingId));
        return new OrderInfo(order.id(), razorpay.keyId(), paise, "INR");
    }

    public PaymentResponse verify(Long bookingId, Long userId, String orderId, String paymentId, String signature) {
        requireEnabled();

        // 1. Only Razorpay can create a matching signature
        if (!razorpay.verifySignature(orderId, paymentId, signature)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "We could not verify this payment");
        }
        // 2. Ask Razorpay which booking and amount this order was created for
        RazorpayClient.Order order = razorpay.fetchOrder(orderId);
        if (!receipt(bookingId).equals(order.receipt()) || order.amount() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This payment belongs to a different booking");
        }

        try {
            // 3. Confirm the booking
            return paymentService.confirmOnline(bookingId, userId, paymentId, order.amount());
        } catch (ResponseStatusException e) {
            if (e.getStatusCode().value() != HttpStatus.CONFLICT.value()) {
                throw e;
            }
            // Paid too late, paid twice, or the booking was cancelled: give the money back
            throw refundUnconfirmed(bookingId, paymentId, order.amount(), e.getReason());
        }
    }

    private ResponseStatusException refundUnconfirmed(Long bookingId, String paymentId, long paise, String reason) {
        String refundId;
        try {
            refundId = razorpay.refund(paymentId, paise);
        } catch (RuntimeException e) {
            log.error("Could not auto-refund payment {} for booking {}", paymentId, bookingId, e);
            return new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "We could not confirm your booking or refund your payment automatically. "
                            + "Please contact support and quote payment " + paymentId);
        }
        try {
            paymentService.recordAutoRefund(bookingId, paymentId, BigDecimal.valueOf(paise, 2), refundId, reason);
        } catch (RuntimeException e) {
            log.error("Refunded payment {} but could not record it", paymentId, e);
        }
        return new ResponseStatusException(HttpStatus.CONFLICT, reason + ". Your payment was refunded automatically.");
    }

    private void requireEnabled() {
        if (!razorpay.isConfigured()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Online payments are not configured on this server");
        }
    }

    private static String receipt(Long bookingId) {
        return "booking-" + bookingId;
    }
}