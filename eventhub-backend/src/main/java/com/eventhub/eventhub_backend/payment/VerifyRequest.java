package com.eventhub.eventhub_backend.payment;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record VerifyRequest(
        @NotBlank @Pattern(regexp = "^order_[A-Za-z0-9]{1,40}$") String razorpayOrderId,
        @NotBlank @Pattern(regexp = "^pay_[A-Za-z0-9]{1,40}$") String razorpayPaymentId,
        @NotBlank @Pattern(regexp = "^[a-f0-9]{64}$") String razorpaySignature
) {}