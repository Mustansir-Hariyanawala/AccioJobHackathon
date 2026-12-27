package com.dellivery.backend.integration.tms.dto;

import java.util.List;

public record TmsNdrPage(

        int page,
        int perPage,
        long total,

        Integer nextPage,

        List<TmsNdrRecord> records

) {
}