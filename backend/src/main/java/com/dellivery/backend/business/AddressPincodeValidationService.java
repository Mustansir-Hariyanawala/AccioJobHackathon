package com.dellivery.backend.business;

import com.dellivery.backend.dto.response.PincodeValidationResult;
import com.dellivery.backend.integration.tms.TmsClient;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;

@Service
public class AddressPincodeValidationService {

    private final TmsClient tmsClient;

    public AddressPincodeValidationService(TmsClient tmsClient) {
        this.tmsClient = tmsClient;
    }

    public PincodeValidationResult validate(String pincode) {

        if (pincode == null || !pincode.trim().matches("\\d{6}")) {
            return PincodeValidationResult.failure(
                    "INVALID_PINCODE_FORMAT",
                    "Enter a valid six-digit Indian pincode."
            );
        }

        try {
            JsonNode response = tmsClient.checkPincode(pincode.trim());

            if (response == null) {
                return PincodeValidationResult.failure(
                        "EMPTY_TMS_RESPONSE",
                        "Pincode verification could not be completed."
                );
            }

            JsonNode validNode = response.get("valid");
            JsonNode serviceableNode = response.get("serviceable");

            // Missing fields must never be interpreted as approval.
            if (validNode == null || serviceableNode == null) {
                return PincodeValidationResult.failure(
                        "INVALID_TMS_RESPONSE",
                        "The pincode verification response was incomplete."
                );
            }

            boolean valid = validNode.asBoolean(false);
            boolean serviceable = serviceableNode.asBoolean(false);

            if (!valid) {
                return PincodeValidationResult.failure(
                        "PINCODE_NOT_VALID",
                        "The pincode was not recognized. Please check it."
                );
            }

            if (!serviceable) {
                return PincodeValidationResult.failure(
                        "PINCODE_NOT_SERVICEABLE",
                        "Delivery is not available for this pincode. Please provide another delivery address."
                );
            }

            return PincodeValidationResult.success();

        } catch (Exception exception) {

            // Fail closed: a TMS outage must not approve an address.
            return PincodeValidationResult.failure(
                    "PINCODE_VERIFICATION_UNAVAILABLE",
                    "We could not verify delivery availability right now. Please try again."
            );
        }
    }
}