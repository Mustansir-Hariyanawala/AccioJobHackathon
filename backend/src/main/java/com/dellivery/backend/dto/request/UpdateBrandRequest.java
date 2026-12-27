package com.dellivery.backend.dto.request;

public record UpdateBrandRequest(
        String tone,
        Boolean active
) {
}
