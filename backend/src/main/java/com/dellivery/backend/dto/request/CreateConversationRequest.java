package com.dellivery.backend.dto.request;

public record CreateConversationRequest(
        String awb,
        String language
) {
}