package com.dellivery.backend.dto.request;

import com.dellivery.backend.dto.enums.BusinessAction;

import java.time.LocalDate;

public record NdrActionRequest(

        BusinessAction action,

        boolean customerConfirmed,

        LocalDate deliveryDate,

        String deliverySlot,

        String addressLine1,

        String landmark,

        String city,

        String pincode,

        String rtoReason

) {
}

