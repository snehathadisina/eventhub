//package com.eventhub.eventhub_backend.payment;
//
//import org.springframework.beans.factory.annotation.Value;
//import org.springframework.context.annotation.Bean;
//import org.springframework.context.annotation.Configuration;
//
//@Configuration
//public class RazorpayConfig {
//
//    @Bean
//    RazorpayClient razorpayClient(@Value("${app.razorpay.key-id:}") String keyId,
//                                  @Value("${app.razorpay.key-secret:}") String keySecret,
//                                  @Value("${app.razorpay.base-url:https://api.razorpay.com}") String baseUrl,
//                                  @Value("${app.razorpay.timeout-seconds:15}") int timeoutSeconds) {
//        return new RazorpayClient(keyId, keySecret, baseUrl, timeoutSeconds);
//    }
//}

package com.eventhub.eventhub_backend.payment;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.context.annotation.Bean;

@Configuration
public class RazorpayConfig {

    //    @Bean
//    RazorpayClient razorpayClient(
//            @Value("${app.razorpay.key-id:}") String keyId,
//            @Value("${app.razorpay.key-secret:}") String keySecret,
//            @Value("${app.razorpay.mode:test}") String mode,
//            @Value("${app.razorpay.base-url:https://api.razorpay.com}") String baseUrl,
//            @Value("${app.razorpay.timeout-seconds:15}") int timeoutSeconds) {
//
//        return new RazorpayClient(
//                keyId,
//                keySecret,
//                mode,
//                baseUrl,
//                timeoutSeconds
//        );
    @Bean
    ObjectMapper objectMapper() {
        return new ObjectMapper();
    }
    @Bean
    RazorpayClient razorpayClient(
            @Value("${app.razorpay.key-id:}") String keyId,
            @Value("${app.razorpay.key-secret:}") String keySecret,
            @Value("${app.razorpay.mode:test}") String mode,
            @Value("${app.razorpay.webhook-secret:}") String webhookSecret,
            @Value("${app.razorpay.base-url:https://api.razorpay.com}") String baseUrl,
            @Value("${app.razorpay.timeout-seconds:15}") int timeoutSeconds) {

        return new RazorpayClient(
                keyId,
                keySecret,
                mode,
                webhookSecret,
                baseUrl,
                timeoutSeconds
        );
    }
}