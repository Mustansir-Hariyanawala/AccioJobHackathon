package com.dellivery.backend.service;

import com.dellivery.backend.dto.request.CreateConversationRequest;
import com.dellivery.backend.dto.request.SendMessageRequest;
import com.dellivery.backend.dto.response.ConversationResponse;
import com.dellivery.backend.dto.response.MessageResponse;
import com.dellivery.backend.entity.Conversation;
import com.dellivery.backend.entity.Message;
import com.dellivery.backend.entity.Shipment;
import com.dellivery.backend.entity.TimelineEvent;
import com.dellivery.backend.repository.ConversationRepository;
import com.dellivery.backend.repository.MessageRepository;
import com.dellivery.backend.repository.ShipmentRepository;
import com.dellivery.backend.repository.TimelineRepository;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class ConversationService {

    private static final Logger log =
            LoggerFactory.getLogger(ConversationService.class);

    private final ConversationRepository conversationRepository;
    private final MessageRepository messageRepository;
    private final ShipmentRepository shipmentRepository;
    private final TimelineRepository timelineRepository;
    private final WritebackService writebackService;
    private final ObjectMapper objectMapper;

    public ConversationService(
            ConversationRepository conversationRepository,
            MessageRepository messageRepository,
            ShipmentRepository shipmentRepository,
            TimelineRepository timelineRepository,
            WritebackService writebackService,
            ObjectMapper objectMapper
    ) {
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.shipmentRepository = shipmentRepository;
        this.timelineRepository = timelineRepository;
        this.writebackService = writebackService;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public ConversationResponse createOrGet(
            CreateConversationRequest request
    ) {
        if (request == null
                || request.awb() == null
                || request.awb().isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "AWB is required"
            );
        }

        Shipment shipment = shipmentRepository.findByAwbForUpdate(
                request.awb().trim()
        ).orElseThrow(() -> new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "Shipment not found"
        ));

        if (shipment.isCustomerOptedOut()) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Customer has opted out"
            );
        }

        var existing = conversationRepository
                .findFirstByShipment_IdAndStatusOrderByStartedAtDesc(
                        shipment.getId(),
                        "ACTIVE"
                );

        Conversation conversation;

        if (existing.isPresent()) {
            conversation = existing.get();
        } else {
            conversation = conversationRepository.save(
                    new Conversation(
                            shipment,
                            normalizeLanguage(request.language())
                    )
            );

            recordTimeline(
                    shipment,
                    "CONVERSATION_CREATED",
                    "SYSTEM",
                    "Customer conversation created.",
                    Map.of("language",
                            conversation.getLanguage() == null
                                    ? "unknown"
                                    : conversation.getLanguage())
            );
        }

        return toConversationResponse(conversation);
    }

    @Transactional(readOnly = true)
    public ConversationResponse getConversation(UUID conversationId) {
        return toConversationResponse(findConversation(conversationId));
    }

    @Transactional(readOnly = true)
    public List<MessageResponse> getMessages(UUID conversationId) {
        findConversation(conversationId);

        return messageRepository
                .findAllByConversation_IdOrderByCreatedAtAsc(conversationId)
                .stream()
                .map(this::toMessageResponse)
                .toList();
    }

    @Transactional
    public MessageResponse addMessage(
            UUID conversationId,
            SendMessageRequest request
    ) {
        if (request == null
                || request.sender() == null
                || request.content() == null
                || request.content().isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Sender and content are required"
            );
        }

        String sender = request.sender().trim().toUpperCase();

        if (!List.of("CUSTOMER", "AI", "HUMAN").contains(sender)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Sender must be CUSTOMER, AI, or HUMAN"
            );
        }

        Conversation conversation = findConversation(conversationId);
        Shipment shipment = conversation.getShipment();
        String content = request.content().trim();

        if (!"ACTIVE".equals(conversation.getStatus())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Conversation is not active"
            );
        }

        boolean isStop = sender.equals("CUSTOMER")
                && content.equalsIgnoreCase("STOP");

        if (isStop) {
            Message stopMessage = messageRepository.save(
                    new Message(
                            conversation,
                            "CUSTOMER",
                            content,
                            normalizeLanguage(request.language())
                    )
            );

            shipment.setCustomerOptedOut(true);
            resolveConversation(conversation);
            conversationRepository.save(conversation);

            recordTimeline(
                    shipment,
                    "CUSTOMER_OPTED_OUT",
                    "CUSTOMER",
                    "Customer requested no further communication.",
                    Map.of("conversationId",
                            conversationId.toString())
            );

            recordTimeline(
                    shipment,
                    "CONVERSATION_RESOLVED",
                    "SYSTEM",
                    "Conversation resolved following customer opt-out.",
                    Map.of("conversationId",
                            conversationId.toString())
            );

            // Local opt-out is committed first.
            // TMS synchronization runs only after transaction commit.
            scheduleOptOutSync(shipment.getAwb());

            recordMessageTimeline(
                    shipment,
                    stopMessage
            );

            return toMessageResponse(stopMessage);
        }

        if (shipment.isCustomerOptedOut()) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Customer has opted out"
            );
        }

        if (sender.equals("AI")
                && "HUMAN".equals(conversation.getOwnerType())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "AI cannot reply while a human agent owns the conversation"
            );
        }

        if (sender.equals("HUMAN")
                && !"HUMAN".equals(conversation.getOwnerType())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Conversation must be taken over before a human can reply"
            );
        }

        Message message = new Message(
                conversation,
                sender,
                content,
                normalizeLanguage(request.language())
        );

        Message saved = messageRepository.save(message);

        recordMessageTimeline(shipment, saved);

        return toMessageResponse(saved);
    }

    @Transactional
    public ConversationResponse takeover(UUID conversationId) {
        Conversation conversation =
                requireActiveConversation(conversationId);

        conversation.setOwnerType("HUMAN");

        Conversation saved =
                conversationRepository.save(conversation);

        recordTimeline(
                conversation.getShipment(),
                "HUMAN_TAKEOVER",
                "HUMAN",
                "A human agent took over the conversation.",
                Map.of("conversationId", conversationId.toString())
        );

        return toConversationResponse(saved);
    }

    @Transactional
    public ConversationResponse releaseToAi(UUID conversationId) {
        Conversation conversation =
                requireActiveConversation(conversationId);

        if (conversation.getShipment().isCustomerOptedOut()) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Customer has opted out"
            );
        }

        conversation.setOwnerType("AI");

        Conversation saved =
                conversationRepository.save(conversation);

        recordTimeline(
                conversation.getShipment(),
                "HUMAN_RELEASED_TO_AI",
                "HUMAN",
                "Conversation ownership returned to AI.",
                Map.of("conversationId", conversationId.toString())
        );

        return toConversationResponse(saved);
    }

    @Transactional
    public ConversationResponse resolve(UUID conversationId) {
        Conversation conversation =
                requireActiveConversation(conversationId);

        resolveConversation(conversation);

        Conversation saved =
                conversationRepository.save(conversation);

        recordTimeline(
                conversation.getShipment(),
                "CONVERSATION_RESOLVED",
                "SYSTEM",
                "Conversation resolved.",
                Map.of("conversationId", conversationId.toString())
        );

        return toConversationResponse(saved);
    }

    @Transactional
    public MessageResponse sendReminder(
            UUID conversationId,
            String content
    ) {
        Conversation conversation =
                requireActiveConversation(conversationId);

        if (!"AI".equals(conversation.getOwnerType())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Reminder cannot be sent while a human owns the conversation"
            );
        }

        if (conversation.getShipment().isCustomerOptedOut()) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Customer has opted out"
            );
        }

        if (conversation.isReminderSent()) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Reminder has already been sent"
            );
        }

        if (content == null || content.isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Reminder content is required"
            );
        }

        conversation.setReminderSent(true);
        conversationRepository.save(conversation);

        Message reminder = new Message(
                conversation,
                "AI",
                content.trim(),
                conversation.getLanguage()
        );

        Message saved = messageRepository.save(reminder);

        recordTimeline(
                conversation.getShipment(),
                "REMINDER_SENT",
                "AI",
                "One customer reminder was recorded.",
                Map.of("conversationId", conversationId.toString())
        );

        recordMessageTimeline(
                conversation.getShipment(),
                saved
        );

        return toMessageResponse(saved);
    }

    /**
     * Schedule TMS opt-out synchronization after local commit.
     * If the TMS is unavailable, the local opt-out remains active
     * and WritebackService records the failed operation.
     */
    private void scheduleOptOutSync(String awb) {

        TransactionSynchronizationManager.registerSynchronization(
                new TransactionSynchronization() {

                    @Override
                    public void afterCommit() {
                        try {
                            writebackService.syncOptOut(awb);
                        } catch (RuntimeException exception) {
                            log.warn(
                                    "TMS opt-out synchronization failed. "
                                            + "Local customer opt-out remains active."
                            );
                        }
                    }
                }
        );
    }

    private void recordMessageTimeline(
            Shipment shipment,
            Message message
    ) {
        String eventType = switch (message.getSender()) {
            case "CUSTOMER" -> "CUSTOMER_MESSAGE_RECEIVED";
            case "AI" -> "AI_MESSAGE_SENT";
            case "HUMAN" -> "HUMAN_MESSAGE_SENT";
            default -> "MESSAGE_RECORDED";
        };

        recordTimeline(
                shipment,
                eventType,
                message.getSender(),
                message.getSender() + " message recorded.",
                Map.of(
                        "messageId", message.getId().toString(),
                        "conversationId",
                        message.getConversation().getId().toString()
                )
        );
    }

    private void recordTimeline(
            Shipment shipment,
            String eventType,
            String actorType,
            String description,
            Map<String, String> metadata
    ) {
        JsonNode jsonMetadata = objectMapper.valueToTree(metadata);

        timelineRepository.save(
                new TimelineEvent(
                        shipment,
                        eventType,
                        actorType,
                        description,
                        jsonMetadata
                )
        );
    }

    private Conversation requireActiveConversation(UUID id) {
        Conversation conversation = findConversation(id);

        if (!"ACTIVE".equals(conversation.getStatus())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Conversation is not active"
            );
        }

        return conversation;
    }

    private Conversation findConversation(UUID id) {
        return conversationRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Conversation not found"
                ));
    }

    private void resolveConversation(Conversation conversation) {
        conversation.setStatus("RESOLVED");
        conversation.setResolvedAt(Instant.now());
    }

    private String normalizeLanguage(String language) {
        if (language == null || language.isBlank()) {
            return null;
        }

        String value = language.trim();

        if (value.length() > 30) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Language must be at most 30 characters"
            );
        }

        return value;
    }

    private ConversationResponse toConversationResponse(
            Conversation conversation
    ) {
        return new ConversationResponse(
                conversation.getId(),
                conversation.getShipment().getAwb(),
                conversation.getLanguage(),
                conversation.getStatus(),
                conversation.getOwnerType(),
                conversation.isReminderSent(),
                conversation.getShipment().isCustomerOptedOut(),
                conversation.getStartedAt(),
                conversation.getResolvedAt()
        );
    }

    private MessageResponse toMessageResponse(Message message) {
        return new MessageResponse(
                message.getId(),
                message.getSender(),
                message.getContent(),
                message.getLanguage(),
                message.getCreatedAt()
        );
    }
}