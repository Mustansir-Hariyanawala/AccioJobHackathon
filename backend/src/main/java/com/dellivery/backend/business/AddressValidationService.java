
package com.dellivery.backend.business;

import com.dellivery.backend.dto.enums.BusinessAction;
import com.dellivery.backend.dto.response.BusinessRuleResult;
import com.dellivery.backend.dto.request.NdrActionRequest;
import com.dellivery.backend.dto.response.PincodeValidationResult;
import org.springframework.stereotype.Service;

@Service
public class AddressValidationService {

    private final NdrBusinessRulesService businessRulesService;
    private final AddressPincodeValidationService pincodeService;

    public AddressValidationService(
            NdrBusinessRulesService businessRulesService,
            AddressPincodeValidationService pincodeService
    ) {
        this.businessRulesService = businessRulesService;
        this.pincodeService = pincodeService;
    }

    public BusinessRuleResult validateAddressUpdate(
            String reasonCode,
            NdrActionRequest request
    ) {

        BusinessRuleResult basicResult =
                businessRulesService.validate(reasonCode, request);

        if (!basicResult.valid()) {
            return basicResult;
        }

        if (request.action() != BusinessAction.UPDATE_ADDRESS) {
            return BusinessRuleResult.failure(
                    "INVALID_ACTION",
                    "An address update action is required."
            );
        }

        PincodeValidationResult pincodeResult =
                pincodeService.validate(request.pincode());

        if (!pincodeResult.valid()) {
            return BusinessRuleResult.failure(
                    pincodeResult.code(),
                    pincodeResult.message()
            );
        }

        return BusinessRuleResult.success(
                "Address details and pincode serviceability verified successfully."
        );
    }
}
