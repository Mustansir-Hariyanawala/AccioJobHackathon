package com.dellivery.backend.business;

import com.dellivery.backend.dto.request.NdrActionRequest;
import com.dellivery.backend.dto.response.BusinessRuleResult;
import com.dellivery.backend.dto.enums.BusinessAction;
import org.springframework.stereotype.Service;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Set;

@Service
public class NdrBusinessRulesService {

    private static final Set<String> ALLOWED_SLOTS =
            Set.of("morning", "afternoon", "evening");

    public BusinessRuleResult validate(
            String reasonCode,
            NdrActionRequest request
    ) {

        if (request == null || request.action() == null) {
            return BusinessRuleResult.failure(
                    "INVALID_REQUEST",
                    "A valid action is required."
            );
        }

        // STOP is always allowed, regardless of the NDR reason.
        // The caller must still persist the opt-out and prevent
        // any further customer messages.
        if (request.action() == BusinessAction.OPT_OUT) {
            return BusinessRuleResult.success(
                    "Customer opt-out is permitted."
            );
        }

        if (reasonCode == null || reasonCode.isBlank()) {
            return BusinessRuleResult.failure(
                    "MISSING_REASON",
                    "The NDR reason is missing."
            );
        }

        String normalizedReason =
                reasonCode.trim().toUpperCase(Locale.ROOT);

        return switch (request.action()) {

            case SCHEDULE_REATTEMPT ->
                    validateReattempt(normalizedReason, request);

            case UPDATE_ADDRESS ->
                    validateAddressUpdate(normalizedReason, request);

            case SWITCH_TO_PREPAID ->
                    validatePrepaidSwitch(normalizedReason, request);

            case CONFIRM_RTO ->
                    validateRto(normalizedReason, request);

            case OPT_OUT ->
                    BusinessRuleResult.success(
                            "Customer opt-out is permitted."
                    );
        };
    }

    private BusinessRuleResult validateReattempt(
            String reasonCode,
            NdrActionRequest request
    ) {

        Set<String> eligibleReasons = Set.of(
                "CUSTOMER_NOT_REACHABLE",
                "COD_NOT_READY",
                "FUTURE_DELIVERY_REQUESTED"
        );

        if (!eligibleReasons.contains(reasonCode)) {
            return BusinessRuleResult.failure(
                    "ACTION_NOT_ALLOWED",
                    "A delivery reattempt is not allowed for this NDR reason."
            );
        }

        if (!request.customerConfirmed()) {
            return BusinessRuleResult.failure(
                    "CUSTOMER_CONFIRMATION_REQUIRED",
                    "The customer must confirm availability before scheduling a reattempt."
            );
        }

        if (request.deliveryDate() == null) {
            return BusinessRuleResult.failure(
                    "DELIVERY_DATE_REQUIRED",
                    "A delivery date is required."
            );
        }

        LocalDate today = LocalDate.now();
        LocalDate maximumDate = today.plusDays(3);

        if (request.deliveryDate().isBefore(today)
                || request.deliveryDate().isAfter(maximumDate)) {

            return BusinessRuleResult.failure(
                    "INVALID_DELIVERY_DATE",
                    "Choose a date between today and the next three days."
            );
        }

        if (request.deliveryDate().getDayOfWeek()
                == DayOfWeek.SUNDAY) {

            return BusinessRuleResult.failure(
                    "SUNDAY_NOT_ALLOWED",
                    "Delivery reattempts cannot be scheduled on Sundays."
            );
        }

        if (request.deliverySlot() == null
                || !ALLOWED_SLOTS.contains(
                        request.deliverySlot().trim()
                                .toLowerCase(Locale.ROOT)
                )) {

            return BusinessRuleResult.failure(
                    "INVALID_DELIVERY_SLOT",
                    "Choose morning, afternoon, or evening."
            );
        }

        return BusinessRuleResult.success(
                "Delivery reattempt details are valid."
        );
    }

    private BusinessRuleResult validateAddressUpdate(
            String reasonCode,
            NdrActionRequest request
    ) {

        if (!reasonCode.equals("ADDRESS_ISSUE")) {
            return BusinessRuleResult.failure(
                    "ACTION_NOT_ALLOWED",
                    "Address correction is only allowed for an address-related NDR."
            );
        }

        if (!request.customerConfirmed()) {
            return BusinessRuleResult.failure(
                    "CUSTOMER_CONFIRMATION_REQUIRED",
                    "The customer must confirm the corrected address."
            );
        }

        if (isBlank(request.addressLine1())
                || isBlank(request.city())
                || isBlank(request.pincode())) {

            return BusinessRuleResult.failure(
                    "INCOMPLETE_ADDRESS",
                    "Address line, city, and pincode are required."
            );
        }

        if (!request.pincode().trim().matches("\\d{6}")) {
            return BusinessRuleResult.failure(
                    "INVALID_PINCODE_FORMAT",
                    "Enter a valid six-digit Indian pincode."
            );
        }

        if (isBlank(request.landmark())) {
            return BusinessRuleResult.failure(
                    "LANDMARK_REQUIRED",
                    "A nearby landmark is required for the corrected address."
            );
        }

        return BusinessRuleResult.success(
                "Address details passed basic validation. TMS pincode verification is still required."
        );
    }

    private BusinessRuleResult validatePrepaidSwitch(
            String reasonCode,
            NdrActionRequest request
    ) {

        if (!reasonCode.equals("COD_NOT_READY")) {
            return BusinessRuleResult.failure(
                    "ACTION_NOT_ALLOWED",
                    "Switching to prepaid is only allowed for a COD-related NDR."
            );
        }

        if (!request.customerConfirmed()) {
            return BusinessRuleResult.failure(
                    "CUSTOMER_CONFIRMATION_REQUIRED",
                    "The customer must explicitly confirm the prepaid option."
            );
        }

        return BusinessRuleResult.success(
                "Prepaid conversion is permitted, subject to successful TMS processing."
        );
    }

    private BusinessRuleResult validateRto(
            String reasonCode,
            NdrActionRequest request
    ) {

        if (!reasonCode.equals("CUSTOMER_REFUSED")) {
            return BusinessRuleResult.failure(
                    "ACTION_NOT_ALLOWED",
                    "RTO confirmation is only allowed for a customer-refused NDR."
            );
        }

        if (!request.customerConfirmed()) {
            return BusinessRuleResult.failure(
                    "CUSTOMER_CONFIRMATION_REQUIRED",
                    "Explicit customer confirmation is required before confirming RTO."
            );
        }

        if (isBlank(request.rtoReason())) {
            return BusinessRuleResult.failure(
                    "RTO_REASON_REQUIRED",
                    "A reason is required before confirming RTO."
            );
        }

        return BusinessRuleResult.success(
                "RTO confirmation is permitted, subject to successful TMS processing."
        );
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}

