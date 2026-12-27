
package com.dellivery.backend.business;

import com.dellivery.backend.dto.enums.BusinessAction;
import com.dellivery.backend.dto.response.BusinessRuleResult;
import com.dellivery.backend.dto.request.NdrActionRequest;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

class NdrBusinessRulesServiceTest {

    private final NdrBusinessRulesService service =
            new NdrBusinessRulesService();

    @Test
    void shouldRejectMissingAction() {

        BusinessRuleResult result = service.validate(
                "CUSTOMER_NOT_REACHABLE",
                request(null, false, null, null,
                        null, null, null, null, null)
        );

        assertFalse(result.valid());
        assertEquals("INVALID_REQUEST", result.code());
    }

    @Test
    void shouldAllowOptOutRegardlessOfNdrReason() {

        BusinessRuleResult result = service.validate(
                null,
                request(BusinessAction.OPT_OUT, false, null, null,
                        null, null, null, null, null)
        );

        assertTrue(result.valid());
    }

    @Test
    void shouldRequireCustomerConfirmationForReattempt() {

        BusinessRuleResult result = service.validate(
                "CUSTOMER_NOT_REACHABLE",
                request(
                        BusinessAction.SCHEDULE_REATTEMPT,
                        false,
                        nextValidDeliveryDate(),
                        "morning",
                        null, null, null, null, null
                )
        );

        assertFalse(result.valid());
        assertEquals(
                "CUSTOMER_CONFIRMATION_REQUIRED",
                result.code()
        );
    }

    @Test
    void shouldRejectPastDeliveryDate() {

        BusinessRuleResult result = service.validate(
                "CUSTOMER_NOT_REACHABLE",
                request(
                        BusinessAction.SCHEDULE_REATTEMPT,
                        true,
                        LocalDate.now().minusDays(1),
                        "morning",
                        null, null, null, null, null
                )
        );

        assertFalse(result.valid());
        assertEquals("INVALID_DELIVERY_DATE", result.code());
    }

    @Test
    void shouldRejectDeliveryDateMoreThanThreeDaysAhead() {

        BusinessRuleResult result = service.validate(
                "CUSTOMER_NOT_REACHABLE",
                request(
                        BusinessAction.SCHEDULE_REATTEMPT,
                        true,
                        LocalDate.now().plusDays(4),
                        "morning",
                        null, null, null, null, null
                )
        );

        assertFalse(result.valid());
        assertEquals("INVALID_DELIVERY_DATE", result.code());
    }

    @Test
    void shouldRejectInvalidDeliverySlot() {

        BusinessRuleResult result = service.validate(
                "CUSTOMER_NOT_REACHABLE",
                request(
                        BusinessAction.SCHEDULE_REATTEMPT,
                        true,
                        nextValidDeliveryDate(),
                        "night",
                        null, null, null, null, null
                )
        );

        assertFalse(result.valid());
        assertEquals("INVALID_DELIVERY_SLOT", result.code());
    }

    @Test
    void shouldRejectInvalidPincodeFormat() {

        BusinessRuleResult result = service.validate(
                "ADDRESS_ISSUE",
                request(
                        BusinessAction.UPDATE_ADDRESS,
                        true,
                        null,
                        null,
                        "Flat 101, Main Road",
                        "Near City Mall",
                        "Mumbai",
                        "12345",
                        null
                )
        );

        assertFalse(result.valid());
        assertEquals("INVALID_PINCODE_FORMAT", result.code());
    }

    @Test
    void shouldRejectPrepaidForNonCodReason() {

        BusinessRuleResult result = service.validate(
                "ADDRESS_ISSUE",
                request(
                        BusinessAction.SWITCH_TO_PREPAID,
                        true,
                        null,
                        null,
                        null, null, null, null, null
                )
        );

        assertFalse(result.valid());
        assertEquals("ACTION_NOT_ALLOWED", result.code());
    }

    @Test
    void shouldRequireRtoReason() {

        BusinessRuleResult result = service.validate(
                "CUSTOMER_REFUSED",
                request(
                        BusinessAction.CONFIRM_RTO,
                        true,
                        null,
                        null,
                        null, null, null, null, null
                )
        );

        assertFalse(result.valid());
        assertEquals("RTO_REASON_REQUIRED", result.code());
    }

    private NdrActionRequest request(
            BusinessAction action,
            boolean confirmed,
            LocalDate date,
            String slot,
            String address,
            String landmark,
            String city,
            String pincode,
            String rtoReason
    ) {
        return new NdrActionRequest(
                action,
                confirmed,
                date,
                slot,
                address,
                landmark,
                city,
                pincode,
                rtoReason
        );
    }

    private LocalDate nextValidDeliveryDate() {
        LocalDate date = LocalDate.now();

        while (date.getDayOfWeek() == DayOfWeek.SUNDAY) {
            date = date.plusDays(1);
        }

        return date;
    }
}
