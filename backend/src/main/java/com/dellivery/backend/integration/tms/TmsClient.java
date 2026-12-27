
package com.dellivery.backend.integration.tms;

import com.dellivery.backend.config.TmsProperties;
import tools.jackson.databind.JsonNode;

import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import java.util.Map;

@Service
public class TmsClient {

    private final RestClient restClient;

    private final TmsRetryExecutor retryExecutor;

    private final TmsProperties properties;

    public TmsClient(
            RestClient tmsRestClient,
            TmsRetryExecutor retryExecutor,
            TmsProperties properties
    ) {
        this.restClient = tmsRestClient;
        this.retryExecutor = retryExecutor;
        this.properties = properties;
    }

    // ==========================================
    // GET NDR PAGE
    // ==========================================

    public JsonNode getNdrPage(
            String status,
            int page,
            int perPage
    ) {

        validateCredentials();

        if (!"open".equals(status) && !"closed".equals(status)) {
            throw new IllegalArgumentException(
                    "NDR status must be open or closed"
            );
        }

        if (page < 1 || perPage < 1 || perPage > 50) {
            throw new IllegalArgumentException(
                    "Invalid pagination parameters"
            );
        }

        return retryExecutor.execute(
                "GET /v1/ndr",
                () -> restClient.get()
                        .uri(uriBuilder -> uriBuilder
                                .path("/v1/ndr")
                                .queryParam("status", status)
                                .queryParam("page", page)
                                .queryParam("per_page", perPage)
                                .build()
                        )
                        .retrieve()
                        .body(JsonNode.class)
        );
    }

    // ==========================================
    // GET ONE NDR BY AWB
    // ==========================================

    public JsonNode getNdrByAwb(String awb) {

        validateCredentials();

        requireText(awb, "AWB");

        return retryExecutor.execute(
                "GET /v1/ndr?awb",
                () -> restClient.get()
                        .uri(uriBuilder -> uriBuilder
                                .path("/v1/ndr")
                                .queryParam("awb", awb)
                                .build()
                        )
                        .retrieve()
                        .body(JsonNode.class)
        );
    }

    // ==========================================
    // GET SHIPMENT DETAILS
    // ==========================================

    public JsonNode getShipment(String awb) {

        validateCredentials();

        requireText(awb, "AWB");

        return retryExecutor.execute(
                "GET /v1/shipments/{awb}",
                () -> restClient.get()
                        .uri("/v1/shipments/{awb}", awb)
                        .retrieve()
                        .body(JsonNode.class)
        );
    }

    // ==========================================
    // CHECK PINCODE SERVICEABILITY
    // ==========================================

    public JsonNode checkPincode(String pincode) {

        validateCredentials();

        requireText(pincode, "Pincode");

        if (!pincode.matches("\\d{6}")) {
            throw new IllegalArgumentException(
                    "Pincode must contain exactly six digits"
            );
        }

        return retryExecutor.execute(
                "GET /v1/pincodes/{pincode}",
                () -> restClient.get()
                        .uri("/v1/pincodes/{pincode}", pincode)
                        .retrieve()
                        .body(JsonNode.class)
        );
    }

    // ==========================================
    // SCHEDULE REATTEMPT
    // ==========================================

    public JsonNode scheduleReattempt(
            String awb,
            ReattemptRequest request,
            String idempotencyKey
    ) {

        return post(
                "POST /v1/shipments/{awb}/reattempt",
                "/v1/shipments/{awb}/reattempt",
                awb,
                request,
                idempotencyKey
        );
    }

    // ==========================================
    // UPDATE ADDRESS
    // ==========================================

    public JsonNode updateAddress(
            String awb,
            AddressRequest request,
            String idempotencyKey
    ) {

        return post(
                "POST /v1/shipments/{awb}/address",
                "/v1/shipments/{awb}/address",
                awb,
                request,
                idempotencyKey
        );
    }

    // ==========================================
    // SWITCH TO PREPAID
    // ==========================================

    public JsonNode switchToPrepaid(
            String awb,
            String idempotencyKey
    ) {

        return post(
                "POST /v1/shipments/{awb}/payment-mode",
                "/v1/shipments/{awb}/payment-mode",
                awb,
                new PaymentModeRequest("prepaid"),
                idempotencyKey
        );
    }

    // ==========================================
    // CONFIRM RTO
    // ==========================================

    public JsonNode confirmRto(
            String awb,
            String reason,
            String idempotencyKey
    ) {

        return post(
                "POST /v1/shipments/{awb}/rto",
                "/v1/shipments/{awb}/rto",
                awb,
                new RtoRequest(reason),
                idempotencyKey
        );
    }

    // ==========================================
    // CUSTOMER OPT OUT
    // ==========================================

    public JsonNode optOut(
            String awb,
            String idempotencyKey
    ) {

        return post(
                "POST /v1/shipments/{awb}/opt-out",
                "/v1/shipments/{awb}/opt-out",
                awb,
                Map.of(),
                idempotencyKey
        );
    }

    // ==========================================
    // GENERIC POST METHOD
    // ==========================================

    private JsonNode post(
            String operation,
            String uriTemplate,
            String awb,
            Object request,
            String idempotencyKey
    ) {

        validateCredentials();

        requireText(awb, "AWB");
        requireText(idempotencyKey, "Idempotency key");

        return retryExecutor.execute(
                operation,
                () -> restClient.post()
                        .uri(uriTemplate, awb)
                        .contentType(MediaType.APPLICATION_JSON)
                        .header(
                                "Idempotency-Key",
                                idempotencyKey
                        )
                        .body(request)
                        .retrieve()
                        .body(JsonNode.class)
        );
    }

    private void validateCredentials() {

        if (!StringUtils.hasText(properties.getApiKey())) {
            throw new IllegalStateException(
                    "TMS_API_KEY is not configured"
            );
        }
    }

    private void requireText(String value, String field) {

        if (!StringUtils.hasText(value)) {
            throw new IllegalArgumentException(
                    field + " cannot be empty"
            );
        }
    }

    // ==========================================
    // REQUEST RECORDS
    // ==========================================

    public record ReattemptRequest(
            String date,
            String slot,
            String note
    ) {}

    public record AddressRequest(
            String line1,
            String landmark,
            String city,
            String pincode
    ) {}

    public record PaymentModeRequest(
            String mode
    ) {}

    public record RtoRequest(
            String reason
    ) {}
}
