package com.dellivery.backend.service;

import com.dellivery.backend.business.AddressPincodeValidationService;
import com.dellivery.backend.business.NdrBusinessRulesService;
import com.dellivery.backend.dto.enums.BusinessAction;
import com.dellivery.backend.dto.request.NdrActionRequest;
import com.dellivery.backend.dto.response.BusinessRuleResult;
import com.dellivery.backend.dto.response.PincodeValidationResult;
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

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.web.server.ResponseStatusException;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class WritebackServiceTest {

    private static final String AWB = "DLV91BA100010";
    private static final UUID SHIPMENT_ID =
            UUID.fromString("2d8cc017-8cc8-4f4b-88a4-8c0e1c300010");
    private static final UUID OPERATION_ID =
            UUID.fromString("9f9b0e7b-7cc8-4c11-93e4-3c2d6be00010");
    private static final Instant CREATED_AT =
            Instant.parse("2026-12-27T00:00:00Z");
    private static final Instant UPDATED_AT =
            Instant.parse("2026-12-27T00:01:00Z");

    @org.mockito.Mock
    private TmsClient tmsClient;

    @org.mockito.Mock
    private NdrBusinessRulesService businessRules;

    @org.mockito.Mock
    private AddressPincodeValidationService pincodeValidationService;

    @org.mockito.Mock
    private ShipmentRepository shipmentRepository;

    @org.mockito.Mock
    private NdrRepository ndrRepository;

    @org.mockito.Mock
    private WritebackRepository writebackRepository;

    @org.mockito.Mock
    private TimelineRepository timelineRepository;

    @org.mockito.Mock
    private PlatformTransactionManager transactionManager;

    private Shipment shipment;
    private NdrEvent latestNdr;
    private WritebackService service;

    @BeforeEach
    void setUp() {
        shipment = mock(Shipment.class);
        latestNdr = mock(NdrEvent.class);

        when(shipment.getId()).thenReturn(SHIPMENT_ID);
        when(shipment.isCustomerOptedOut()).thenReturn(false);
        when(shipment.getAwb()).thenReturn(AWB);

        when(shipmentRepository.findByAwb(AWB))
                .thenReturn(Optional.of(shipment));
        when(shipmentRepository.findByAwbForUpdate(AWB))
                .thenReturn(Optional.of(shipment));

        when(latestNdr.getReasonCode()).thenReturn("CUSTOMER_NOT_REACHABLE");
        when(latestNdr.getTmsNdrId()).thenReturn("TMS-NDR-TEST-010");
        when(ndrRepository.findFirstByShipment_IdOrderByCreatedAtDesc(SHIPMENT_ID))
                .thenReturn(Optional.of(latestNdr));

        when(businessRules.validate(any(), any(NdrActionRequest.class)))
                .thenReturn(new BusinessRuleResult(true, "VALID", "Action is valid."));

        when(transactionManager.getTransaction(any(TransactionDefinition.class)))
                .thenReturn(new SimpleTransactionStatus());

        service = new WritebackService(
                tmsClient,
                businessRules,
                pincodeValidationService,
                shipmentRepository,
                ndrRepository,
                writebackRepository,
                timelineRepository,
                new ObjectMapper(),
                transactionManager
        );
    }

    @Test
    void shouldScheduleReattemptAndRecordSuccessfulTimelineEvent() {
        WritebackOperation operation = mockOperation("SCHEDULE_REATTEMPT", "SUCCEEDED", 1);
        stubNewOperation(operation);
        JsonNode tmsResponse = mock(JsonNode.class);
        LocalDate deliveryDate = LocalDate.now().plusDays(1);

        when(tmsClient.scheduleReattempt(
                eq(AWB), any(TmsClient.ReattemptRequest.class), anyString()
        )).thenReturn(tmsResponse);

        NdrActionRequest request = new NdrActionRequest(
                BusinessAction.SCHEDULE_REATTEMPT,
                true,
                deliveryDate,
                " AFTERNOON ",
                null,
                null,
                null,
                null,
                null
        );

        WritebackResponse response = service.execute(" " + AWB + " ", request);

        ArgumentCaptor<TmsClient.ReattemptRequest> requestCaptor =
                ArgumentCaptor.forClass(TmsClient.ReattemptRequest.class);
        ArgumentCaptor<String> keyCaptor = ArgumentCaptor.forClass(String.class);
        verify(tmsClient).scheduleReattempt(
                eq(AWB), requestCaptor.capture(), keyCaptor.capture()
        );

        assertEquals(deliveryDate.toString(), requestCaptor.getValue().date());
        assertEquals("afternoon", requestCaptor.getValue().slot());
        assertEquals(
                "Customer confirmed delivery reattempt.",
                requestCaptor.getValue().note()
        );
        assertTrue(keyCaptor.getValue().matches("ndr-[0-9a-f]{64}"));
        assertEquals(OPERATION_ID, response.operationId());
        assertEquals("SUCCEEDED", response.status());

        verify(shipmentRepository).save(shipment);
        verify(shipment).setShipmentStatus("REATTEMPT_SCHEDULED");
        assertTimelineEvent("SCHEDULE_REATTEMPT", "AI");
    }

    @Test
    void shouldUpdateAddressOnlyAfterPincodeIsValidAndServiceable() {
        WritebackOperation operation = mockOperation("UPDATE_ADDRESS", "SUCCEEDED", 1);
        stubNewOperation(operation);
        when(pincodeValidationService.validate("400001"))
                .thenReturn(new PincodeValidationResult(
                        true, true, "PINCODE_SERVICEABLE", "Pincode is serviceable."
                ));
        when(tmsClient.updateAddress(
                eq(AWB), any(TmsClient.AddressRequest.class), anyString()
        )).thenReturn(mock(JsonNode.class));

        NdrActionRequest request = new NdrActionRequest(
                BusinessAction.UPDATE_ADDRESS,
                true,
                null,
                null,
                "  Flat 12, Main Road  ",
                "  Near City Mall  ",
                "  Mumbai  ",
                "400001",
                null
        );

        WritebackResponse response = service.execute(AWB, request);

        ArgumentCaptor<TmsClient.AddressRequest> requestCaptor =
                ArgumentCaptor.forClass(TmsClient.AddressRequest.class);
        verify(tmsClient).updateAddress(
                eq(AWB), requestCaptor.capture(), anyString()
        );

        assertEquals("Flat 12, Main Road", requestCaptor.getValue().line1());
        assertEquals("Near City Mall", requestCaptor.getValue().landmark());
        assertEquals("Mumbai", requestCaptor.getValue().city());
        assertEquals("400001", requestCaptor.getValue().pincode());
        assertEquals("SUCCEEDED", response.status());

        verify(pincodeValidationService).validate("400001");
        verify(shipment).setAddressLine1("Flat 12, Main Road");
        verify(shipment).setLandmark("Near City Mall");
        verify(shipment).setCity("Mumbai");
        verify(shipment).setPincode("400001");
        assertTimelineEvent("UPDATE_ADDRESS", "AI");
    }

    @Test
    void shouldSwitchShipmentToPrepaid() {
        WritebackOperation operation = mockOperation("SWITCH_TO_PREPAID", "SUCCEEDED", 1);
        stubNewOperation(operation);
        when(tmsClient.switchToPrepaid(eq(AWB), anyString()))
                .thenReturn(mock(JsonNode.class));

        WritebackResponse response = service.execute(
                AWB,
                request(BusinessAction.SWITCH_TO_PREPAID)
        );

        verify(tmsClient).switchToPrepaid(eq(AWB), argThat(key ->
                key != null && key.matches("ndr-[0-9a-f]{64}")
        ));
        verify(shipment).setPaymentMode("PREPAID");
        assertEquals("SUCCEEDED", response.status());
        assertTimelineEvent("SWITCH_TO_PREPAID", "AI");
    }

    @Test
    void shouldConfirmRtoWithCustomerProvidedReason() {
        WritebackOperation operation = mockOperation("CONFIRM_RTO", "SUCCEEDED", 1);
        stubNewOperation(operation);
        when(tmsClient.confirmRto(eq(AWB), eq("Customer explicitly refused delivery"), anyString()))
                .thenReturn(mock(JsonNode.class));

        NdrActionRequest request = new NdrActionRequest(
                BusinessAction.CONFIRM_RTO,
                true,
                null,
                null,
                null,
                null,
                null,
                null,
                "  Customer explicitly refused delivery  "
        );

        WritebackResponse response = service.execute(AWB, request);

        verify(tmsClient).confirmRto(
                eq(AWB), eq("Customer explicitly refused delivery"), anyString()
        );
        verify(shipment).setShipmentStatus("RTO_CONFIRMED");
        assertEquals("SUCCEEDED", response.status());
        assertTimelineEvent("CONFIRM_RTO", "AI");
    }

    @Test
    void shouldSynchronizeOptOutAndPersistItLocally() {
        WritebackOperation operation = mockOperation("OPT_OUT", "SUCCEEDED", 1);
        stubNewOperation(operation);
        when(tmsClient.optOut(eq(AWB), anyString()))
                .thenReturn(mock(JsonNode.class));

        WritebackResponse response = service.syncOptOut(AWB);

        verify(tmsClient).optOut(eq(AWB), anyString());
        verify(shipment).setCustomerOptedOut(true);
        verify(shipmentRepository).save(shipment);
        verifyNoInteractions(ndrRepository);
        assertEquals("SUCCEEDED", response.status());
        assertTimelineEvent("OPT_OUT", "AI");
    }

    @Test
    void shouldRejectUnserviceablePincodeWithoutCallingTmsOrReservingWriteback() {
        when(pincodeValidationService.validate("400001"))
                .thenReturn(new PincodeValidationResult(
                        false, false,
                        "PINCODE_NOT_SERVICEABLE",
                        "The pincode is not serviceable."
                ));

        NdrActionRequest request = new NdrActionRequest(
                BusinessAction.UPDATE_ADDRESS,
                true,
                null,
                null,
                "Flat 12, Main Road",
                "Near City Mall",
                "Mumbai",
                "400001",
                null
        );

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.execute(AWB, request)
        );

        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, exception.getStatusCode());
        verify(pincodeValidationService).validate("400001");
        verifyNoInteractions(tmsClient);
        verifyNoInteractions(writebackRepository);
        verifyNoInteractions(timelineRepository);
        verify(shipmentRepository, never()).findByAwbForUpdate(anyString());
    }

    @Test
    void shouldRejectBusinessRuleFailureBeforeCallingTms() {
        when(businessRules.validate(any(), any(NdrActionRequest.class)))
                .thenReturn(new BusinessRuleResult(
                        false, "ACTION_NOT_ALLOWED", "This action is not allowed."
                ));

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.execute(AWB, request(BusinessAction.SWITCH_TO_PREPAID))
        );

        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, exception.getStatusCode());
        verifyNoInteractions(tmsClient);
        verifyNoInteractions(writebackRepository);
        verifyNoInteractions(timelineRepository);
    }

    @Test
    void shouldReturnPreviouslySucceededOperationWithoutCallingTmsAgain() {
        WritebackOperation existingOperation =
                mockOperation("SCHEDULE_REATTEMPT", "SUCCEEDED", 1);
        when(writebackRepository.findByIdempotencyKey(anyString()))
                .thenReturn(Optional.of(existingOperation));
        when(writebackRepository.findByIdWithShipment(OPERATION_ID))
                .thenReturn(Optional.of(existingOperation));

        WritebackResponse response = service.execute(
                AWB,
                reattemptRequest()
        );

        assertEquals(OPERATION_ID, response.operationId());
        assertEquals("SUCCEEDED", response.status());
        assertEquals(1, response.attemptCount());
        verifyNoInteractions(tmsClient);
        verify(writebackRepository, never()).saveAndFlush(any(WritebackOperation.class));
        verify(timelineRepository, never()).save(any(TimelineEvent.class));
    }

    @Test
    void shouldPersistRetryableTmsFailureAndCreateFailureTimelineEvent() {
        WritebackOperation operation = mockOperation("SCHEDULE_REATTEMPT", "IN_PROGRESS", 1);
        stubNewOperation(operation);
        when(tmsClient.scheduleReattempt(
                eq(AWB), any(TmsClient.ReattemptRequest.class), anyString()
        )).thenThrow(new TmsApiException("POST reattempt", 500, null));

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.execute(AWB, reattemptRequest())
        );

        assertEquals(HttpStatus.BAD_GATEWAY, exception.getStatusCode());
        verify(operation).setStatus("FAILED");
        verify(operation).setLastError("TMS request failed with HTTP 500");

        ArgumentCaptor<Instant> retryAtCaptor = ArgumentCaptor.forClass(Instant.class);
        verify(operation).setNextRetryAt(retryAtCaptor.capture());
        assertNotNull(retryAtCaptor.getValue());
        assertTrue(retryAtCaptor.getValue().isAfter(Instant.now()));

        ArgumentCaptor<TimelineEvent> eventCaptor =
                ArgumentCaptor.forClass(TimelineEvent.class);
        verify(timelineRepository).save(eventCaptor.capture());
        assertEquals("SCHEDULE_REATTEMPT_FAILED", eventCaptor.getValue().getEventType());
        assertEquals("SYSTEM", eventCaptor.getValue().getActorType());
        assertEquals("Shipment writeback failed.", eventCaptor.getValue().getDescription());
    }

    @Test
    void shouldNotScheduleRetryForPermanentTmsClientError() {
        WritebackOperation operation = mockOperation("SCHEDULE_REATTEMPT", "IN_PROGRESS", 1);
        stubNewOperation(operation);
        when(tmsClient.scheduleReattempt(
                eq(AWB), any(TmsClient.ReattemptRequest.class), anyString()
        )).thenThrow(new TmsApiException("POST reattempt", 400, null));

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.execute(AWB, reattemptRequest())
        );

        assertEquals(HttpStatus.BAD_GATEWAY, exception.getStatusCode());
        verify(operation).setStatus("FAILED");
        verify(operation).setLastError("TMS request failed with HTTP 400");
        verify(operation).setNextRetryAt(isNull());
    }

    @Test
    void shouldReuseSameIdempotencyKeyWhenRetryingFailedWriteback() {
        WritebackOperation operation = mockOperation("SCHEDULE_REATTEMPT", "FAILED", 1);
        when(operation.getStatus()).thenReturn("FAILED", "SUCCEEDED");
        when(operation.getAttemptCount()).thenReturn(1, 2);
        when(operation.getNextRetryAt()).thenReturn(Instant.now().minusSeconds(10));

        when(writebackRepository.findByIdempotencyKey(anyString()))
                .thenReturn(Optional.empty(), Optional.of(operation));
        when(writebackRepository.saveAndFlush(any(WritebackOperation.class)))
                .thenReturn(operation);
        when(writebackRepository.findById(OPERATION_ID))
                .thenReturn(Optional.of(operation));

        when(tmsClient.scheduleReattempt(
                eq(AWB), any(TmsClient.ReattemptRequest.class), anyString()
        )).thenThrow(new TmsApiException("POST reattempt", 500, null))
                .thenReturn(mock(JsonNode.class));

        NdrActionRequest request = reattemptRequest();

        assertThrows(
                ResponseStatusException.class,
                () -> service.execute(AWB, request)
        );

        WritebackResponse retryResponse = service.execute(AWB, request);

        ArgumentCaptor<String> keyCaptor = ArgumentCaptor.forClass(String.class);
        verify(tmsClient, times(2)).scheduleReattempt(
                eq(AWB),
                any(TmsClient.ReattemptRequest.class),
                keyCaptor.capture()
        );

        assertEquals(keyCaptor.getAllValues().get(0), keyCaptor.getAllValues().get(1));
        assertEquals(2, retryResponse.attemptCount());
        assertEquals("SUCCEEDED", retryResponse.status());
        verify(operation).setAttemptCount(2);
        verify(operation).setStatus("IN_PROGRESS");
        verify(operation).setStatus("SUCCEEDED");
        verify(timelineRepository, times(2)).save(any(TimelineEvent.class));
    }

    private NdrActionRequest request(BusinessAction action) {
        if (action == BusinessAction.OPT_OUT) {
            return new NdrActionRequest(
                    action, true, null, null, null, null, null, null, null
            );
        }

        return new NdrActionRequest(
                action, true, null, null, null, null, null, null, null
        );
    }

    private NdrActionRequest reattemptRequest() {
        return new NdrActionRequest(
                BusinessAction.SCHEDULE_REATTEMPT,
                true,
                LocalDate.now().plusDays(1),
                "afternoon",
                null,
                null,
                null,
                null,
                null
        );
    }

    private WritebackOperation mockOperation(
            String operationType,
            String status,
            int attemptCount
    ) {
        WritebackOperation operation = mock(WritebackOperation.class);
        when(operation.getId()).thenReturn(OPERATION_ID);
        when(operation.getShipment()).thenReturn(shipment);
        when(operation.getOperationType()).thenReturn(operationType);
        when(operation.getStatus()).thenReturn(status);
        when(operation.getAttemptCount()).thenReturn(attemptCount);
        when(operation.getCreatedAt()).thenReturn(CREATED_AT);
        when(operation.getUpdatedAt()).thenReturn(UPDATED_AT);
        return operation;
    }

    private void stubNewOperation(WritebackOperation operation) {
        when(writebackRepository.findByIdempotencyKey(anyString()))
                .thenReturn(Optional.empty());
        when(writebackRepository.saveAndFlush(any(WritebackOperation.class)))
                .thenReturn(operation);
        when(writebackRepository.findById(OPERATION_ID))
                .thenReturn(Optional.of(operation));
    }

    private void assertTimelineEvent(String expectedEventType, String expectedActor) {
        ArgumentCaptor<TimelineEvent> eventCaptor =
                ArgumentCaptor.forClass(TimelineEvent.class);
        verify(timelineRepository).save(eventCaptor.capture());

        TimelineEvent event = eventCaptor.getValue();
        assertEquals(expectedEventType, event.getEventType());
        assertEquals(expectedActor, event.getActorType());
        assertSame(shipment, event.getShipment());
        assertNotNull(event.getMetadata());
    }
}
