package com.dellivery.backend.controller;

import com.dellivery.backend.dto.request.CreateConversationRequest;
import com.dellivery.backend.dto.request.SendMessageRequest;
import com.dellivery.backend.dto.response.ConversationResponse;
import com.dellivery.backend.dto.response.MessageResponse;
import com.dellivery.backend.service.ConversationService;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/conversations")
public class ConversationController {

    private final ConversationService conversationService;

    public ConversationController(ConversationService conversationService) {
        this.conversationService = conversationService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.OK)
    public ConversationResponse createOrGet(
            @Valid @RequestBody CreateConversationRequest request
    ) {
        return conversationService.createOrGet(request);
    }

    @GetMapping("/{conversationId}")
    public ConversationResponse getConversation(
            @PathVariable UUID conversationId
    ) {
        return conversationService.getConversation(conversationId);
    }

    @GetMapping("/{conversationId}/messages")
    public List<MessageResponse> getMessages(
            @PathVariable UUID conversationId
    ) {
        return conversationService.getMessages(conversationId);
    }

    @PostMapping("/{conversationId}/messages")
    @ResponseStatus(HttpStatus.CREATED)
    public MessageResponse addMessage(
            @PathVariable UUID conversationId,
            @Valid @RequestBody SendMessageRequest request
    ) {
        return conversationService.addMessage(conversationId, request);
    }

    @PostMapping("/{conversationId}/takeover")
    public ConversationResponse takeover(
            @PathVariable UUID conversationId
    ) {
        return conversationService.takeover(conversationId);
    }

    @PostMapping("/{conversationId}/release")
    public ConversationResponse releaseToAi(
            @PathVariable UUID conversationId
    ) {
        return conversationService.releaseToAi(conversationId);
    }

    @PostMapping("/{conversationId}/resolve")
    public ConversationResponse resolve(
            @PathVariable UUID conversationId
    ) {
        return conversationService.resolve(conversationId);
    }

    @PostMapping("/{conversationId}/reminder")
    @ResponseStatus(HttpStatus.CREATED)
    public MessageResponse sendReminder(
            @PathVariable UUID conversationId,
            @RequestBody SendMessageRequest request
    ) {
        return conversationService.sendReminder(
                conversationId,
                request.content()
        );
    }
}