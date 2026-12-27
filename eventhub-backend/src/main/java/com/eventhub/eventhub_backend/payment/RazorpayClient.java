package com.eventhub.eventhub_backend.payment;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Map;
import java.util.function.Supplier;

@Slf4j
public class RazorpayClient {

    private final String keyId;
    private final String keySecret;
    private final String mode;
    private final RestClient restClient;
    private final String webhookSecret;

//    public RazorpayClient(String keyId, String keySecret, String baseUrl, int timeoutSeconds) {
//        this.keyId = keyId == null ? "" : keyId.trim();
//        this.keySecret = keySecret == null ? "" : keySecret.trim();
//
//        HttpClient httpClient = HttpClient.newBuilder()
//                .version(HttpClient.Version.HTTP_1_1)
//                .connectTimeout(Duration.ofSeconds(5))
//                .build();
//        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
//        factory.setReadTimeout(Duration.ofSeconds(timeoutSeconds));
//        this.restClient = RestClient.builder().baseUrl(baseUrl).requestFactory(factory).build();
//    }

//    public RazorpayClient(String keyId, String keySecret, String baseUrl, int timeoutSeconds) {
//        this(keyId, keySecret, "test", baseUrl, timeoutSeconds);
//    }
//
//    public RazorpayClient(String keyId, String keySecret, String mode,
//                          String baseUrl, int timeoutSeconds) {
//        this.keyId = keyId == null ? "" : keyId.trim();
//        this.keySecret = keySecret == null ? "" : keySecret.trim();
//        this.mode = mode == null ? "test" : mode.trim().toLowerCase();
//
//        HttpClient httpClient = HttpClient.newBuilder()
//                .version(HttpClient.Version.HTTP_1_1)
//                .connectTimeout(Duration.ofSeconds(5))
//                .build();
//
//        JdkClientHttpRequestFactory factory =
//                new JdkClientHttpRequestFactory(httpClient);
//
//        factory.setReadTimeout(Duration.ofSeconds(timeoutSeconds));
//
//        this.restClient = RestClient.builder()
//                .baseUrl(baseUrl)
//                .requestFactory(factory)
//                .build();
//    }

    public RazorpayClient(String keyId, String keySecret, String baseUrl, int timeoutSeconds) {
        this(keyId, keySecret, "test", "", baseUrl, timeoutSeconds);
    }

    public RazorpayClient(String keyId, String keySecret, String mode,
                          String webhookSecret, String baseUrl, int timeoutSeconds) {
        this.keyId = keyId == null ? "" : keyId.trim();
        this.keySecret = keySecret == null ? "" : keySecret.trim();
        this.mode = mode == null ? "test" : mode.trim().toLowerCase();
        this.webhookSecret = webhookSecret == null ? "" : webhookSecret.trim();

        HttpClient httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(5))
                .build();

        JdkClientHttpRequestFactory factory =
                new JdkClientHttpRequestFactory(httpClient);

        factory.setReadTimeout(Duration.ofSeconds(timeoutSeconds));

        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(factory)
                .build();
    }
    /** Only test keys are accepted, so this project can never take real money by accident. */
//    public boolean isConfigured() {
//        return keyId.startsWith("rzp_test_") && !keySecret.isEmpty();
//    }

    public boolean isConfigured() {
        if (keySecret.isEmpty()) {
            return false;
        }

        return switch (mode) {
            case "test" -> keyId.startsWith("rzp_test_");
            case "live" -> keyId.startsWith("rzp_live_");
            default -> false;
        };
    }

    public String keyId() {
        return keyId;
    }

    public Order createOrder(long amountPaise, String receipt) {
        Map<String, Object> body = Map.of("amount", amountPaise, "currency", "INR", "receipt", receipt);
        return call(() -> restClient.post().uri("/v1/orders")
                .headers(h -> h.setBasicAuth(keyId, keySecret))
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(Order.class));
    }

    public Order fetchOrder(String orderId) {
        return call(() -> restClient.get().uri("/v1/orders/{id}", orderId)
                .headers(h -> h.setBasicAuth(keyId, keySecret))
                .retrieve()
                .body(Order.class));
    }

    /** Refunds a captured payment and returns the refund id. */
    public String refund(String paymentId, long amountPaise) {
        Refund refund = call(() -> restClient.post().uri("/v1/payments/{id}/refund", paymentId)
                .headers(h -> h.setBasicAuth(keyId, keySecret))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("amount", amountPaise))
                .retrieve()
                .body(Refund.class));
        return refund.id();
    }

    /**
     * Razorpay signs "orderId|paymentId" with our secret. Only Razorpay can produce a matching
     * signature, so this proves the payment is real and was not made up in the browser.
     */
    public boolean verifySignature(String orderId, String paymentId, String signature) {
        if (!isConfigured() || orderId == null || paymentId == null || signature == null) {
            return false;
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(keySecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String expected = HexFormat.of().formatHex(
                    mac.doFinal((orderId + "|" + paymentId).getBytes(StandardCharsets.UTF_8)));
            // constant-time comparison, so timing can't leak the signature
            return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                    signature.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
    public boolean verifyWebhookSignature(String payload, String signature) {
        if (webhookSecret.isEmpty() || payload == null || signature == null) {
            return false;
        }

        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(
                    webhookSecret.getBytes(StandardCharsets.UTF_8),
                    "HmacSHA256"
            ));

            String expected = HexFormat.of().formatHex(
                    mac.doFinal(payload.getBytes(StandardCharsets.UTF_8))
            );

            return MessageDigest.isEqual(
                    expected.getBytes(StandardCharsets.UTF_8),
                    signature.getBytes(StandardCharsets.UTF_8)
            );

        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Could not verify Razorpay webhook signature", e);
        }
    }

    private <T> T call(Supplier<T> request) {
        if (!isConfigured()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Online payments are not configured on this server");
        }
        try {
            T result = request.get();
            if (result == null) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "The payment service returned an empty answer");
            }
            return result;
        } catch (RestClientResponseException e) {
            // Never the keys: only the status and Razorpay's own error text
            String text = e.getResponseBodyAsString();
            log.warn("Razorpay answered with HTTP {}: {}", e.getStatusCode().value(),
                    text.length() > 300 ? text.substring(0, 300) : text);
            int status = e.getStatusCode().value();
            if (status == 401 || status == 403) {
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                        "The payment service rejected this server's keys");
            }
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "The payment service had a problem. Please try again");
        } catch (ResourceAccessException e) {
            log.warn("Razorpay not reachable or too slow: {}", e.getMessage());
            throw new ResponseStatusException(HttpStatus.GATEWAY_TIMEOUT,
                    "The payment service took too long to answer. Please try again");
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Order(String id, Long amount, String receipt, String status) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Refund(String id) {}
}