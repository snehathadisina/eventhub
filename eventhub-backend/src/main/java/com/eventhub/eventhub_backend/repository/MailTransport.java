package com.eventhub.eventhub_backend.repository;

public interface MailTransport {
    void send(String to, String subject, String text, String html) throws Exception;
}