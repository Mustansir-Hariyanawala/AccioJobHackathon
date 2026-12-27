
package com.dellivery.backend.business;

import com.dellivery.backend.dto.response.PincodeValidationResult;
import com.dellivery.backend.integration.tms.TmsClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.JsonNode;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AddressPincodeValidationServiceTest {

    @Mock
    private TmsClient tmsClient;

    private AddressPincodeValidationService service;

    @BeforeEach
    void setUp() {
        service = new AddressPincodeValidationService(tmsClient);
    }

    @Test
    void shouldAcceptValidAndServiceablePincode() {

        JsonNode response = response(true, true);

        when(tmsClient.checkPincode("400001"))
                .thenReturn(response);

        PincodeValidationResult result =
                service.validate("400001");

        assertTrue(result.valid());
        assertEquals("PINCODE_SERVICEABLE", result.code());
    }

    @Test
    void shouldRejectValidButUnserviceablePincode() {

        JsonNode response = response(true, false);

        when(tmsClient.checkPincode("400001"))
                .thenReturn(response);

        PincodeValidationResult result =
                service.validate("400001");

        assertFalse(result.valid());
        assertEquals(
                "PINCODE_NOT_SERVICEABLE",
                result.code()
        );
    }

    @Test
    void shouldRejectInvalidPincodeAccordingToTms() {

        JsonNode response = response(false, false);

        when(tmsClient.checkPincode("400001"))
                .thenReturn(response);

        PincodeValidationResult result =
                service.validate("400001");

        assertFalse(result.valid());
        assertEquals("PINCODE_NOT_VALID", result.code());
    }

    
    @Test
    void shouldRejectIncompleteTmsResponse() {

        JsonNode response = mock(JsonNode.class);
        JsonNode validNode = mock(JsonNode.class);

        when(response.get("valid")).thenReturn(validNode);
        when(response.get("serviceable")).thenReturn(null);

        when(tmsClient.checkPincode("400001"))
                .thenReturn(response);

        PincodeValidationResult result =
                service.validate("400001");

        assertFalse(result.valid());
        assertEquals(
                "INVALID_TMS_RESPONSE",
                result.code()
        );
    }


    @Test
    void shouldRejectInvalidPincodeFormatWithoutCallingTms() {

        PincodeValidationResult result =
                service.validate("12345");

        assertFalse(result.valid());
        assertEquals(
                "INVALID_PINCODE_FORMAT",
                result.code()
        );

        verifyNoInteractions(tmsClient);
    }

    @Test
    void shouldFailSafelyWhenTmsThrowsException() {

        when(tmsClient.checkPincode("400001"))
                .thenThrow(new RuntimeException("TMS unavailable"));

        PincodeValidationResult result =
                service.validate("400001");

        assertFalse(result.valid());
        assertEquals(
                "PINCODE_VERIFICATION_UNAVAILABLE",
                result.code()
        );
    }

    private JsonNode response(
            boolean valid,
            boolean serviceable
    ) {
        JsonNode response = mock(JsonNode.class);
        JsonNode validNode = mock(JsonNode.class);
        JsonNode serviceableNode = mock(JsonNode.class);

        when(response.get("valid")).thenReturn(validNode);
        when(response.get("serviceable"))
                .thenReturn(serviceableNode);

        when(validNode.asBoolean(false)).thenReturn(valid);
        when(serviceableNode.asBoolean(false))
                .thenReturn(serviceable);

        return response;
    }
}
