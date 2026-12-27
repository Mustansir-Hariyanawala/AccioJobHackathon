package com.dellivery.backend.service;

import com.dellivery.backend.business.AddressPincodeValidationService;
import com.dellivery.backend.business.NdrBusinessRulesService;
import com.dellivery.backend.dto.enums.BusinessAction;
import com.dellivery.backend.dto.request.NdrActionRequest;
import com.dellivery.backend.dto.response.BusinessRuleResult;
import com.dellivery.backend.dto.response.PincodeValidationResult;
import com.dellivery.backend.dto.response.TimelineEventResponse;
import com.dellivery.backend.dto.response.WritebackResponse;
import com.dellivery.backend.entity.NdrEvent;
import com.dellivery.backend.entity.Shipment;
import com.dellivery.backend.entity.TimelineEvent;
import com.dellivery.backend.entity.WritebackOperation;
import com.dellivery.backend.integration.tms.TmsApiException;
import com.dellivery.backend.integration.tms.TmsClient;
import com.dellivery.backend.repository.NdrRepository;
import com.dellivery.backend.repository.ShipmentRepository;
import com.dellivery.backend.repository.TimelineRepository;
import com.dellivery.backend.repository.WritebackRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.transaction.TransactionDefinition;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
public class WritebackService {

    private final TmsClient tmsClient;
    private final NdrBusinessRulesService businessRules;
    private final AddressPincodeValidationService pincodeValidationService;

    private final ShipmentRepository shipmentRepository;
    private final NdrRepository ndrRepository;
    private final WritebackRepository writebackRepository;
    private final TimelineRepository timelineRepository;

    private final ObjectMapper objectMapper;
    private final TransactionTemplate transactionTemplate;

    public WritebackService(
            TmsClient tmsClient,
            NdrBusinessRulesService businessRules,
            AddressPincodeValidationService pincodeValidationService,
            ShipmentRepository shipmentRepository,
            NdrRepository ndrRepository,
            WritebackRepository writebackRepository,
            TimelineRepository timelineRepository,
            ObjectMapper objectMapper,
            PlatformTransactionManager transactionManager
    ) {
        this.tmsClient = tmsClient;
        this.businessRules = businessRules;
        this.pincodeValidationService = pincodeValidationService;
        this.shipmentRepository = shipmentRepository;
        this.ndrRepository = ndrRepository;
        this.writebackRepository = writebackRepository;
        this.timelineRepository = timelineRepository;
        this.objectMapper = objectMapper;
        this.transactionTemplate =
        new TransactionTemplate(transactionManager);

        this.transactionTemplate.setPropagationBehavior(
                TransactionDefinition.PROPAGATION_REQUIRES_NEW
        );
    }

    /**
     * Validates and executes a shipment action.
     *
     * The database operation is committed before calling the TMS.
     * This prevents an external HTTP failure from rolling back the
     * writeback record.
     */
    public WritebackResponse execute(
            String awb,
            NdrActionRequest request
    ) {
        PreparedAction prepared = prepare(awb, request);

        Reservation reservation = reserve(prepared);

        if (reservation.alreadySucceeded()) {
            return loadResponse(reservation.operationId());
        }

        try {
            JsonNode tmsResponse = executeTms(prepared);

            return completeSuccessfully(
                    reservation.operationId(),
                    prepared,
                    tmsResponse
            );

        } catch (RuntimeException exception) {

            markFailed(
                    reservation.operationId(),
                    prepared,
                    exception
            );

            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY,
                    "TMS writeback failed. Check the operation before retrying."
            );
        }
    }

    /**
     * Prepare the request and perform all business validations.
     */
    private PreparedAction prepare(
            String awb,
            NdrActionRequest request
    ) {
        if (!StringUtils.hasText(awb)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "AWB is required"
            );
        }

        if (request == null || request.action() == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "A valid shipment action is required"
            );
        }

        String normalizedAwb = awb.trim();

        Shipment shipment = shipmentRepository.findByAwb(normalizedAwb)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Shipment not found"
                ));

        if (shipment.isCustomerOptedOut()
                && request.action() != BusinessAction.OPT_OUT) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Customer has opted out"
            );
        }

        String reasonCode = null;
        String operationScope = "OPT_OUT";

        if (request.action() != BusinessAction.OPT_OUT) {

            NdrEvent latestNdr = ndrRepository
                    .findFirstByShipment_IdOrderByCreatedAtDesc(
                            shipment.getId()
                    )
                    .orElseThrow(() -> new ResponseStatusException(
                            HttpStatus.CONFLICT,
                            "No NDR event exists for this shipment"
                    ));

            reasonCode = latestNdr.getReasonCode();
            operationScope = latestNdr.getTmsNdrId();
        }

        BusinessRuleResult ruleResult =
                businessRules.validate(reasonCode, request);

        if (!ruleResult.valid()) {
            throw new ResponseStatusException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    ruleResult.message()
            );
        }

        Object tmsRequest;

        switch (request.action()) {

            case SCHEDULE_REATTEMPT -> {

                tmsRequest = new TmsClient.ReattemptRequest(
                        request.deliveryDate().toString(),
                        request.deliverySlot().trim()
                                .toLowerCase(Locale.ROOT),
                        "Customer confirmed delivery reattempt."
                );
            }

            case UPDATE_ADDRESS -> {

                PincodeValidationResult validation =
                        pincodeValidationService.validate(
                                request.pincode()
                        );

                if (!validation.valid()
                        || !validation.serviceable()) {

                    throw new ResponseStatusException(
                            HttpStatus.UNPROCESSABLE_ENTITY,
                            validation.message()
                    );
                }

                tmsRequest = new TmsClient.AddressRequest(
                        request.addressLine1().trim(),
                        request.landmark().trim(),
                        request.city().trim(),
                        request.pincode().trim()
                );
            }

            case SWITCH_TO_PREPAID -> {

                tmsRequest = new TmsClient.PaymentModeRequest(
                        "prepaid"
                );
            }

            case CONFIRM_RTO -> {

                tmsRequest = new TmsClient.RtoRequest(
                        request.rtoReason().trim()
                );
            }

            case OPT_OUT -> {

                tmsRequest = Map.of();
            }

            default -> throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Unsupported shipment action"
            );
        }

        JsonNode payload = objectMapper.valueToTree(tmsRequest);

        String idempotencyKey = generateIdempotencyKey(
                normalizedAwb,
                request.action(),
                operationScope,
                payload
        );

        return new PreparedAction(
                normalizedAwb,
                request,
                tmsRequest,
                payload,
                idempotencyKey
        );
    }

    /**
     * Persist or reserve the logical operation before making
     * the external TMS request.
     */
    private Reservation reserve(PreparedAction prepared) {

        Reservation reservation = transactionTemplate.execute(status -> {

            Shipment shipment = shipmentRepository
                    .findByAwbForUpdate(prepared.awb())
                    .orElseThrow(() -> new ResponseStatusException(
                            HttpStatus.NOT_FOUND,
                            "Shipment not found"
                    ));

            if (shipment.isCustomerOptedOut()
                    && prepared.request().action()
                    != BusinessAction.OPT_OUT) {

                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Customer has opted out"
                );
            }

            Instant now = Instant.now();

            var existing = writebackRepository.findByIdempotencyKey(
                    prepared.idempotencyKey()
            );

            if (existing.isPresent()) {

                WritebackOperation operation = existing.get();

                if ("SUCCEEDED".equals(operation.getStatus())) {
                    return new Reservation(
                            operation.getId(),
                            true
                    );
                }

                if ("IN_PROGRESS".equals(operation.getStatus())
                        && operation.getUpdatedAt() != null
                        && operation.getUpdatedAt()
                        .isAfter(now.minusSeconds(120))) {

                    throw new ResponseStatusException(
                            HttpStatus.CONFLICT,
                            "This writeback is already in progress"
                    );
                }

                if ("FAILED".equals(operation.getStatus())) {

                    Instant retryAt = operation.getNextRetryAt();

                    if (retryAt == null) {
                        throw new ResponseStatusException(
                                HttpStatus.CONFLICT,
                                "This operation failed permanently"
                        );
                    }

                    if (retryAt.isAfter(now)) {
                        throw new ResponseStatusException(
                                HttpStatus.CONFLICT,
                                "This operation is not ready for retry"
                        );
                    }
                }

                operation.setStatus("IN_PROGRESS");
                operation.setAttemptCount(
                        operation.getAttemptCount() + 1
                );
                operation.setLastError(null);
                operation.setNextRetryAt(null);

                writebackRepository.saveAndFlush(operation);

                return new Reservation(
                        operation.getId(),
                        false
                );
            }

            WritebackOperation operation = new WritebackOperation(
                    shipment,
                    prepared.request().action().name(),
                    prepared.idempotencyKey(),
                    prepared.payload()
            );

            operation.setStatus("IN_PROGRESS");
            operation.setAttemptCount(1);

            WritebackOperation saved =
                    writebackRepository.saveAndFlush(operation);

            return new Reservation(saved.getId(), false);
        });

        if (reservation == null) {
            throw new IllegalStateException(
                    "Could not reserve writeback operation"
            );
        }

        return reservation;
    }

    /**
     * Execute the corresponding TMS endpoint.
     */
    private JsonNode executeTms(PreparedAction prepared) {

        String awb = prepared.awb();
        String key = prepared.idempotencyKey();

        return switch (prepared.request().action()) {

            case SCHEDULE_REATTEMPT ->
                    tmsClient.scheduleReattempt(
                            awb,
                            (TmsClient.ReattemptRequest)
                                    prepared.tmsRequest(),
                            key
                    );

            case UPDATE_ADDRESS ->
                    tmsClient.updateAddress(
                            awb,
                            (TmsClient.AddressRequest)
                                    prepared.tmsRequest(),
                            key
                    );

            case SWITCH_TO_PREPAID ->
                    tmsClient.switchToPrepaid(awb, key);

            case CONFIRM_RTO ->
                    tmsClient.confirmRto(
                            awb,
                            prepared.request().rtoReason().trim(),
                            key
                    );

            case OPT_OUT ->
                    tmsClient.optOut(awb, key);
        };
    }

    /**
     * Record successful TMS operation, update local shipment state,
     * and create the shipment timeline event in one transaction.
     */
    private WritebackResponse completeSuccessfully(
            UUID operationId,
            PreparedAction prepared,
            JsonNode tmsResponse
    ) {
        WritebackResponse response =
                transactionTemplate.execute(status -> {

                    WritebackOperation operation =
                            writebackRepository.findById(operationId)
                                    .orElseThrow();

                    Shipment shipment = operation.getShipment();

                    operation.setStatus("SUCCEEDED");
                    operation.setResponsePayload(tmsResponse);
                    operation.setLastError(null);
                    operation.setNextRetryAt(null);

                    updateLocalShipment(
                            shipment,
                            prepared.request()
                    );

                    shipmentRepository.save(shipment);
                    writebackRepository.save(operation);

                    timelineRepository.save(
                            new TimelineEvent(
                                    shipment,
                                    prepared.request().action().name(),
                                    "AI",
                                    descriptionFor(
                                            prepared.request().action()
                                    ),
                                    createMetadata(
                                            operationId,
                                            prepared.request().action().name(),
                                            "SUCCEEDED"
                                    )
                            )
                    );

                    return toResponse(operation, prepared.awb());
                });

        if (response == null) {
            throw new IllegalStateException(
                    "Could not complete writeback"
            );
        }

        return response;
    }

    /**
     * Update local shipment fields only after TMS success.
     */
    private void updateLocalShipment(
            Shipment shipment,
            NdrActionRequest request
    ) {
        switch (request.action()) {

            case SCHEDULE_REATTEMPT ->
                    shipment.setShipmentStatus("REATTEMPT_SCHEDULED");

            case UPDATE_ADDRESS -> {
                shipment.setAddressLine1(request.addressLine1().trim());
                shipment.setLandmark(request.landmark().trim());
                shipment.setCity(request.city().trim());
                shipment.setPincode(request.pincode().trim());
            }

            case SWITCH_TO_PREPAID ->
                    shipment.setPaymentMode("PREPAID");

            case CONFIRM_RTO ->
                    shipment.setShipmentStatus("RTO_CONFIRMED");

            case OPT_OUT ->
                    shipment.setCustomerOptedOut(true);
        }
    }

    /**
     * Persist a failed operation without exposing customer data
     * or raw TMS response bodies.
     */
    private void markFailed(
            UUID operationId,
            PreparedAction prepared,
            RuntimeException exception
    ) {
        transactionTemplate.executeWithoutResult(status -> {

            WritebackOperation operation =
                    writebackRepository.findById(operationId)
                            .orElseThrow();

            int statusCode = -1;

            if (exception instanceof TmsApiException tmsException) {
                statusCode = tmsException.getStatusCode();
            }

            boolean retryable = statusCode == -1
                    || statusCode == 429
                    || statusCode >= 500;

            operation.setStatus("FAILED");

            operation.setLastError(
                    statusCode >= 0
                            ? "TMS request failed with HTTP " + statusCode
                            : "TMS connection or request failed"
            );

            operation.setNextRetryAt(
                    retryable
                            ? Instant.now().plusSeconds(60)
                            : null
            );

            writebackRepository.save(operation);

            timelineRepository.save(
                    new TimelineEvent(
                            operation.getShipment(),
                            prepared.request().action().name()
                                    + "_FAILED",
                            "SYSTEM",
                            "Shipment writeback failed.",
                            createMetadata(
                                    operationId,
                                    prepared.request().action().name(),
                                    "FAILED"
                            )
                    )
            );
        });
    }

    /**
     * Return the existing operation when the same logical
     * request has already succeeded.
     */
    private WritebackResponse loadResponse(UUID operationId) {

        return writebackRepository.findByIdWithShipment(operationId)
                .map(operation -> toResponse(
                        operation,
                        operation.getShipment().getAwb()
                ))
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Writeback operation not found"
                ));
    }

    /**
     * Retrieve the complete shipment timeline.
     */
    public List<TimelineEventResponse> getTimeline(String awb) {

        Shipment shipment = shipmentRepository.findByAwb(awb.trim())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Shipment not found"
                ));

        return timelineRepository
                .findAllByShipment_IdOrderByCreatedAtAsc(
                        shipment.getId()
                )
                .stream()
                .map(event -> new TimelineEventResponse(
                        event.getId(),
                        event.getEventType(),
                        event.getActorType(),
                        event.getDescription(),
                        event.getMetadata(),
                        event.getCreatedAt()
                ))
                .toList();
    }

    private JsonNode createMetadata(
                UUID operationId,
                String operationType,
                String status
        ) {
            return objectMapper.valueToTree(
                    Map.of(
                            "operationId", operationId.toString(),
                            "operationType", operationType,
                            "status", status
                    )
            );
        }

        private String generateIdempotencyKey(
            String awb,
            BusinessAction action,
            String operationScope,
            JsonNode payload
    ) {
        try {
            String input = awb + "|"
                    + action.name() + "|"
                    + operationScope + "|"
                    + payload.toString();

            MessageDigest digest = MessageDigest.getInstance("SHA-256");

            byte[] hash = digest.digest(
                    input.getBytes(StandardCharsets.UTF_8)
            );

            return "ndr-" + HexFormat.of().formatHex(hash);

        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(
                    "Could not generate idempotency key",
                    exception
            );
        }
    }

    private String descriptionFor(BusinessAction action) {
        return switch (action) {
            case SCHEDULE_REATTEMPT ->
                    "Delivery reattempt scheduled successfully.";
            case UPDATE_ADDRESS ->
                    "Delivery address updated successfully.";
            case SWITCH_TO_PREPAID ->
                    "Payment mode changed to prepaid.";
            case CONFIRM_RTO ->
                    "RTO confirmed successfully.";
            case OPT_OUT ->
                    "Customer opted out of further communication.";
        };
    }

    private WritebackResponse toResponse(
            WritebackOperation operation,
            String awb
    ) {
        return new WritebackResponse(
                operation.getId(),
                awb,
                operation.getOperationType(),
                operation.getStatus(),
                operation.getAttemptCount(),
                operation.getCreatedAt(),
                operation.getUpdatedAt()
        );
    }

    private record PreparedAction(
            String awb,
            NdrActionRequest request,
            Object tmsRequest,
            JsonNode payload,
            String idempotencyKey
    ) {
    }

    private record Reservation(
            UUID operationId,
            boolean alreadySucceeded
    ) {
    }

    public WritebackResponse syncOptOut(String awb) {

        NdrActionRequest request = new NdrActionRequest(
                BusinessAction.OPT_OUT,
                true,
                null,
                null,
                null,
                null,
                null,
                null,
                null
        );

        return execute(awb, request);
    }
}