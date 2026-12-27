package com.eventhub.eventhub_backend.payment;

import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import lombok.extern.slf4j.Slf4j;

@RestController
@RequiredArgsConstructor
@Slf4j
public class RazorpayWebhookController {

    private final RazorpayClient razorpay;
    private final RazorpayWebhookService webhookService;

    @PostMapping("/api/webhooks/razorpay")
    public ResponseEntity<String> receive(
            @RequestHeader("x-razorpay-signature") String signature,
            @RequestHeader("x-razorpay-event-id") String eventId,
            @RequestBody String rawBody) {

        if (!razorpay.verifyWebhookSignature(rawBody, signature)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body("Invalid webhook signature");
        }

        try {
            webhookService.process(eventId, rawBody);

            return ResponseEntity.ok("Webhook processed");

        } catch (DataIntegrityViolationException e) {
            // The same event was already received.
            return ResponseEntity.ok("Duplicate webhook ignored");

        }
    catch (Exception e) {
        log.error("Razorpay webhook processing failed. Event ID: {}, Event: {}",
                eventId, rawBody, e);

        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body("Webhook processing failed");
    }
//        catch (Exception e) {
//            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
//                    .body("Webhook processing failed");
//        }
    }
}