package com.eventhub.eventhub_backend.payment;

import com.eventhub.eventhub_backend.entity.WebhookEvent;
import com.eventhub.eventhub_backend.repository.WebhookEventRepository;
import com.eventhub.eventhub_backend.service.PaymentService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.eventhub.eventhub_backend.service.BookingService;

@Service
@RequiredArgsConstructor
public class RazorpayWebhookService {

    private final RazorpayClient razorpay;
    private final PaymentService paymentService;
    private final WebhookEventRepository webhookEventRepository;
    private final ObjectMapper objectMapper;
    private final BookingService bookingService;

    @Transactional
    public void process(String eventId, String rawBody) throws Exception {

        JsonNode root = objectMapper.readTree(rawBody);

        String eventType = root.path("event").asText();

        if (eventType.isBlank()) {
            throw new IllegalArgumentException("Missing Razorpay event type");
        }

        // Save the event first. The unique database constraint prevents duplicates.
//        WebhookEvent webhookEvent = new WebhookEvent();
//        webhookEvent.setEventId(eventId);
//        webhookEvent.setEventType(eventType);
//        webhookEventRepository.saveAndFlush(webhookEvent);

        if (!webhookEventRepository.existsByEventId(eventId)) {
            WebhookEvent webhookEvent = new WebhookEvent();
            webhookEvent.setEventId(eventId);
            webhookEvent.setEventType(eventType);
            webhookEventRepository.saveAndFlush(webhookEvent);
        }
        switch (eventType) {
            case "payment.captured" ->
                    handleCaptured(root);

            case "payment.failed" ->
                    handleFailed(root);

            case "refund.processed" ->
                    handleRefundProcessed(root);

            default -> {
                // Store and acknowledge events we do not currently handle.
            }
        }
    }

    private void handleCaptured(JsonNode root) {

        JsonNode payment = root.path("payload").path("payment").path("entity");

        String paymentId = payment.path("id").asText(null);
        String orderId = payment.path("order_id").asText(null);
        long amountPaise = payment.path("amount").asLong(-1);

        if (paymentId == null || orderId == null || amountPaise <= 0) {
            throw new IllegalArgumentException("Invalid captured payment details");
        }

        RazorpayClient.Order order = razorpay.fetchOrder(orderId);

        Long bookingId = bookingIdFromReceipt(order.receipt());

        if (order.amount() == null || order.amount() != amountPaise) {
            throw new IllegalArgumentException("Payment amount does not match Razorpay order");
        }

        paymentService.confirmOnlineFromWebhook(
                bookingId,
                paymentId,
                amountPaise
        );
    }

    private void handleFailed(JsonNode root) {

        JsonNode payment = root.path("payload").path("payment").path("entity");

        String paymentId = payment.path("id").asText(null);
        String orderId = payment.path("order_id").asText(null);
        long amountPaise = payment.path("amount").asLong(-1);
        String reason = payment.path("error_description").asText("Payment failed");

        if (paymentId == null || orderId == null || amountPaise <= 0) {
            throw new IllegalArgumentException("Invalid failed payment details");
        }

        RazorpayClient.Order order = razorpay.fetchOrder(orderId);
        Long bookingId = bookingIdFromReceipt(order.receipt());

        paymentService.recordFailedOnline(
                bookingId,
                paymentId,
                amountPaise,
                reason
        );
    }

//    private void handleRefundProcessed(JsonNode root) {
//
//        JsonNode refund = root.path("payload").path("refund").path("entity");
//
//        String refundId = refund.path("id").asText(null);
//        String status = refund.path("status").asText();
//
//        if (refundId == null || !"processed".equals(status)) {
//            throw new IllegalArgumentException("Invalid processed refund details");
//        }
//
//        paymentService.markRefundProcessed(refundId);
//    }

//    private void handleRefundProcessed(JsonNode root) {
//
//        JsonNode refund = root.path("payload").path("refund").path("entity");
//        JsonNode payment = root.path("payload").path("payment").path("entity");
//
//        String refundId = refund.path("id").asText(null);
//        String paymentId = refund.path("payment_id").asText(null);
//        String status = refund.path("status").asText();
//
//        if (refundId == null || paymentId == null || !"processed".equals(status)) {
//            throw new IllegalArgumentException("Invalid processed refund details");
//        }
//
//        paymentService.markRefundProcessed(refundId, paymentId);
//    }
private void handleRefundProcessed(JsonNode root) {

    JsonNode refund = root.path("payload").path("refund").path("entity");

    String refundId = refund.path("id").asText(null);
    String paymentId = refund.path("payment_id").asText(null);
    String status = refund.path("status").asText();

    if (refundId == null || paymentId == null || !"processed".equals(status)) {
        throw new IllegalArgumentException("Invalid processed refund details");
    }

    Long bookingId = paymentService.markRefundProcessed(refundId, paymentId);

    bookingService.cancelAfterRefund(bookingId);
}
    private Long bookingIdFromReceipt(String receipt) {

        if (receipt == null || !receipt.startsWith("booking-")) {
            throw new IllegalArgumentException("Invalid booking receipt");
        }

        try {
            return Long.valueOf(receipt.substring("booking-".length()));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid booking receipt", e);
        }
    }
}