package com.eventhub.eventhub_backend.payment;

public record OrderInfo(String orderId, String keyId, long amount, String currency) {}