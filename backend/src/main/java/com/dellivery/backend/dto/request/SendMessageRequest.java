package com.dellivery.backend.dto.request;

public record SendMessageRequest(
        String sender,
        String content,
        String language
) {
}