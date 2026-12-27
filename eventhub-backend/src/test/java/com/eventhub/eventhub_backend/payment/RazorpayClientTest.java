package com.eventhub.eventhub_backend.payment;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HexFormat;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RazorpayClientTest {

    private HttpServer server;
    private final AtomicReference<String> lastBody = new AtomicReference<>();
    private final AtomicReference<String> lastAuth = new AtomicReference<>();
    private final AtomicReference<String> lastPath = new AtomicReference<>();
    private final AtomicReference<String> lastMethod = new AtomicReference<>();
    private volatile int status = 200;
    private volatile String responseBody = "{}";
    private volatile long delayMillis = 0;

    @BeforeEach
    void startFakeServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            lastBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            lastAuth.set(exchange.getRequestHeaders().getFirst("Authorization"));
            lastPath.set(exchange.getRequestURI().getPath());
            lastMethod.set(exchange.getRequestMethod());
            if (delayMillis > 0) {
                try {
                    Thread.sleep(delayMillis);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
            byte[] bytes = responseBody.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        });
        server.start();
    }

    @AfterEach
    void stopFakeServer() {
        server.stop(0);
    }

    @Test
    void createOrderSendsTheKeysAndTheAmount() {
        responseBody = "{\"id\":\"order_1\",\"amount\":50000,\"receipt\":\"booking-7\",\"status\":\"created\"}";

        RazorpayClient.Order order = client().createOrder(50000, "booking-7");

        assertThat(order.id()).isEqualTo("order_1");
        assertThat(order.amount()).isEqualTo(50000L);
        assertThat(lastMethod.get()).isEqualTo("POST");
        assertThat(lastPath.get()).isEqualTo("/v1/orders");
        assertThat(lastAuth.get()).isEqualTo("Basic "
                + Base64.getEncoder().encodeToString("rzp_test_abc:secret".getBytes(StandardCharsets.UTF_8)));
        assertThat(lastBody.get()).contains("\"amount\":50000").contains("\"currency\":\"INR\"")
                .contains("booking-7");
    }

    @Test
    void fetchOrderReadsTheReceiptAndAmount() {
        responseBody = "{\"id\":\"order_1\",\"amount\":50000,\"receipt\":\"booking-7\",\"status\":\"paid\"}";

        RazorpayClient.Order order = client().fetchOrder("order_1");

        assertThat(lastMethod.get()).isEqualTo("GET");
        assertThat(lastPath.get()).isEqualTo("/v1/orders/order_1");
        assertThat(order.receipt()).isEqualTo("booking-7");
        assertThat(order.amount()).isEqualTo(50000L);
    }

    @Test
    void refundReturnsTheRefundId() {
        responseBody = "{\"id\":\"rfnd_9\",\"payment_id\":\"pay_1\",\"amount\":50000}";

        String refundId = client().refund("pay_1", 50000);

        assertThat(refundId).isEqualTo("rfnd_9");
        assertThat(lastPath.get()).isEqualTo("/v1/payments/pay_1/refund");
        assertThat(lastBody.get()).contains("\"amount\":50000");
    }

    @Test
    void onlyARealSignatureIsAccepted() throws Exception {
        String good = hmac("secret", "order_1|pay_1");

        assertThat(client().verifySignature("order_1", "pay_1", good)).isTrue();
        assertThat(client().verifySignature("order_1", "pay_2", good)).isFalse();   // another payment
        assertThat(client().verifySignature("order_2", "pay_1", good)).isFalse();   // another order
        assertThat(client().verifySignature("order_1", "pay_1", "0".repeat(64))).isFalse();
        assertThat(client().verifySignature("order_1", "pay_1", null)).isFalse();
    }

    @Test
    void liveKeysAreNeverAccepted() {
        RazorpayClient live = new RazorpayClient("rzp_live_abc", "secret", baseUrl(), 5);

        assertThat(live.isConfigured()).isFalse();
        assertFailure(503, () -> live.createOrder(10000, "booking-1"));
        assertThat(lastPath.get()).isNull();
    }

    @Test
    void withoutKeys_nothingIsSent() {
        RazorpayClient none = new RazorpayClient("", "", baseUrl(), 5);

        assertThat(none.isConfigured()).isFalse();
        assertThat(none.verifySignature("order_1", "pay_1", "0".repeat(64))).isFalse();
        assertFailure(503, () -> none.fetchOrder("order_1"));
        assertThat(lastPath.get()).isNull();
    }

    @Test
    void failuresFromRazorpayAreTranslated() {
        responseBody = "{\"error\":{\"description\":\"nope\"}}";

        status = 401;
        assertFailure(503, () -> client().fetchOrder("order_1"));
        status = 400;
        assertFailure(502, () -> client().refund("pay_1", 100));
        status = 500;
        assertFailure(502, () -> client().createOrder(100, "booking-1"));
    }

    @Test
    void aSlowServiceTimesOut() {
        responseBody = "{\"id\":\"order_1\"}";
        delayMillis = 2500;
        RazorpayClient impatient = new RazorpayClient("rzp_test_abc", "secret", baseUrl(), 1);

        assertFailure(504, () -> impatient.fetchOrder("order_1"));
    }

    private RazorpayClient client() {
        return new RazorpayClient("rzp_test_abc", "secret", baseUrl(), 5);
    }

    private String baseUrl() {
        return "http://" + server.getAddress().getAddress().getHostAddress() + ":" + server.getAddress().getPort();
    }

    private static String hmac(String secret, String text) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(text.getBytes(StandardCharsets.UTF_8)));
    }

    private void assertFailure(int expectedStatus, org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ResponseStatusException.class,
                e -> assertThat(e.getStatusCode().value()).isEqualTo(expectedStatus));
    }
}