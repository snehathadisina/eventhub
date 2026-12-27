package com.eventhub.eventhub_backend.payment;

import com.eventhub.eventhub_backend.dto.PaymentResponse;
import com.eventhub.eventhub_backend.service.PaymentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OnlinePaymentServiceTest {

    private PaymentService paymentService;
    private RazorpayClient razorpay;
    private OnlinePaymentService service;

    private static final String SIG = "a".repeat(64);

    @BeforeEach
    void setUp() {
        paymentService = mock(PaymentService.class);
        razorpay = mock(RazorpayClient.class);
        when(razorpay.isConfigured()).thenReturn(true);
        when(razorpay.keyId()).thenReturn("rzp_test_abc");
        service = new OnlinePaymentService(paymentService, razorpay);
    }

    @Test
    void theOrderIsCreatedInPaise() {
        when(paymentService.payableAmount(7L, 3L)).thenReturn(new BigDecimal("499.50"));
        when(razorpay.createOrder(49950L, "booking-7"))
                .thenReturn(new RazorpayClient.Order("order_1", 49950L, "booking-7", "created"));

        OrderInfo info = service.createOrder(7L, 3L);

        assertThat(info.orderId()).isEqualTo("order_1");
        assertThat(info.keyId()).isEqualTo("rzp_test_abc");
        assertThat(info.amount()).isEqualTo(49950L);
        assertThat(info.currency()).isEqualTo("INR");
    }

    @Test
    void aFreeBookingNeedsNoOnlinePayment() {
        when(paymentService.payableAmount(7L, 3L)).thenReturn(BigDecimal.ZERO);

        assertFailure(400, () -> service.createOrder(7L, 3L));
        verify(razorpay, never()).createOrder(anyLong(), anyString());
    }

    @Test
    void withoutKeys_nothingHappens() {
        when(razorpay.isConfigured()).thenReturn(false);

        assertFailure(503, () -> service.createOrder(7L, 3L));
        assertFailure(503, () -> service.verify(7L, 3L, "order_1", "pay_1", SIG));
        verify(paymentService, never()).payableAmount(anyLong(), anyLong());
    }

    @Test
    void aBadSignatureIsRejectedBeforeAnythingElse() {
        when(razorpay.verifySignature("order_1", "pay_1", SIG)).thenReturn(false);

        assertFailure(400, () -> service.verify(7L, 3L, "order_1", "pay_1", SIG));
        verify(razorpay, never()).fetchOrder(anyString());
        verify(paymentService, never()).confirmOnline(anyLong(), anyLong(), anyString(), anyLong());
    }

    @Test
    void anOrderMadeForAnotherBookingIsRejected() {
        when(razorpay.verifySignature("order_1", "pay_1", SIG)).thenReturn(true);
        when(razorpay.fetchOrder("order_1"))
                .thenReturn(new RazorpayClient.Order("order_1", 50000L, "booking-99", "paid"));

        assertFailure(400, () -> service.verify(7L, 3L, "order_1", "pay_1", SIG));
        verify(paymentService, never()).confirmOnline(anyLong(), anyLong(), anyString(), anyLong());
    }

    @Test
    void aVerifiedPaymentConfirmsTheBooking() {
        PaymentResponse confirmed = new PaymentResponse(true, "Payment successful", "pay_1", null);
        when(razorpay.verifySignature("order_1", "pay_1", SIG)).thenReturn(true);
        when(razorpay.fetchOrder("order_1"))
                .thenReturn(new RazorpayClient.Order("order_1", 50000L, "booking-7", "paid"));
        when(paymentService.confirmOnline(7L, 3L, "pay_1", 50000L)).thenReturn(confirmed);

        assertThat(service.verify(7L, 3L, "order_1", "pay_1", SIG)).isSameAs(confirmed);
        verify(razorpay, never()).refund(anyString(), anyLong());
    }

    @Test
    void aPaymentThatArrivesTooLateIsRefundedAutomatically() {
        when(razorpay.verifySignature("order_1", "pay_1", SIG)).thenReturn(true);
        when(razorpay.fetchOrder("order_1"))
                .thenReturn(new RazorpayClient.Order("order_1", 50000L, "booking-7", "paid"));
        when(paymentService.confirmOnline(7L, 3L, "pay_1", 50000L)).thenThrow(new ResponseStatusException(
                HttpStatus.CONFLICT, "The payment window has expired and the tickets were released"));
        when(razorpay.refund("pay_1", 50000L)).thenReturn("rfnd_1");

        assertThatThrownBy(() -> service.verify(7L, 3L, "order_1", "pay_1", SIG))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> {
                    assertThat(e.getStatusCode().value()).isEqualTo(409);
                    assertThat(e.getReason()).contains("refunded automatically");
                });
        verify(paymentService).recordAutoRefund(eq(7L), eq("pay_1"),
                argThat(amount -> amount.compareTo(new BigDecimal("500")) == 0), eq("rfnd_1"), anyString());
    }

    @Test
    void ifTheAutomaticRefundFails_thePaymentIdIsReported() {
        when(razorpay.verifySignature("order_1", "pay_1", SIG)).thenReturn(true);
        when(razorpay.fetchOrder("order_1"))
                .thenReturn(new RazorpayClient.Order("order_1", 50000L, "booking-7", "paid"));
        when(paymentService.confirmOnline(7L, 3L, "pay_1", 50000L))
                .thenThrow(new ResponseStatusException(HttpStatus.CONFLICT, "This booking is already paid"));
        when(razorpay.refund("pay_1", 50000L))
                .thenThrow(new ResponseStatusException(HttpStatus.BAD_GATEWAY, "down"));

        assertThatThrownBy(() -> service.verify(7L, 3L, "order_1", "pay_1", SIG))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> {
                    assertThat(e.getStatusCode().value()).isEqualTo(502);
                    assertThat(e.getReason()).contains("pay_1");
                });
    }

    @Test
    void otherErrorsAreNotRefunded() {
        when(razorpay.verifySignature("order_1", "pay_1", SIG)).thenReturn(true);
        when(razorpay.fetchOrder("order_1"))
                .thenReturn(new RazorpayClient.Order("order_1", 50000L, "booking-7", "paid"));
        when(paymentService.confirmOnline(7L, 3L, "pay_1", 50000L))
                .thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found"));

        assertFailure(404, () -> service.verify(7L, 3L, "order_1", "pay_1", SIG));
        verify(razorpay, never()).refund(anyString(), anyLong());
    }

    private void assertFailure(int expectedStatus, org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ResponseStatusException.class,
                e -> assertThat(e.getStatusCode().value()).isEqualTo(expectedStatus));
    }
}