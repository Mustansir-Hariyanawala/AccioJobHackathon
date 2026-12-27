package com.dellivery.backend.controller;

import com.dellivery.backend.dto.request.UpdateBrandRequest;
import com.dellivery.backend.dto.response.BrandResponse;
import com.dellivery.backend.dto.response.OpsConversationSummary;
import com.dellivery.backend.dto.response.OpsMetricsResponse;
import com.dellivery.backend.dto.response.OpsNdrSummary;
import com.dellivery.backend.dto.response.PageResponse;
import com.dellivery.backend.dto.response.PincodeValidationResult;
import com.dellivery.backend.dto.response.ShipmentDetailResponse;
import com.dellivery.backend.dto.response.WritebackDetailResponse;
import com.dellivery.backend.service.OpsService;

import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class OpsController {

    private final OpsService opsService;

    public OpsController(OpsService opsService) {
        this.opsService = opsService;
    }

    @GetMapping("/ops/conversations")
    public PageResponse<OpsConversationSummary> listConversations(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String ownerType,
            @RequestParam(required = false) String reasonCode,
            @RequestParam(required = false) String language,
            @RequestParam(required = false) String brand,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size
    ) {
        return opsService.listConversations(
                status, ownerType, reasonCode, language, brand, search, page, size
        );
    }

    @GetMapping("/ops/ndrs")
    public PageResponse<OpsNdrSummary> listNdrs(
            @RequestParam(required = false) String sourceStatus,
            @RequestParam(required = false) String processingStatus,
            @RequestParam(required = false) String reasonCode,
            @RequestParam(required = false) String brand,
            @RequestParam(required = false) String language,
            @RequestParam(required = false) Boolean hasConversation,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size
    ) {
        return opsService.listNdrs(
                sourceStatus, processingStatus, reasonCode, brand, language,
                hasConversation, search, page, size
        );
    }

    @GetMapping("/ops/metrics")
    public OpsMetricsResponse getMetrics() {
        return opsService.getMetrics();
    }

    @GetMapping("/shipments/{awb}")
    public ShipmentDetailResponse getShipment(@PathVariable String awb) {
        return opsService.getShipmentDetail(awb);
    }

    @GetMapping("/shipments/{awb}/writebacks")
    public List<WritebackDetailResponse> getWritebacks(@PathVariable String awb) {
        return opsService.getWritebacks(awb);
    }

    @GetMapping("/pincodes/{pincode}")
    public PincodeValidationResult checkPincode(@PathVariable String pincode) {
        return opsService.checkPincode(pincode);
    }

    @GetMapping("/brands")
    public List<BrandResponse> listBrands() {
        return opsService.listBrands();
    }

    @PatchMapping("/brands/{brandId}")
    public BrandResponse updateBrand(
            @PathVariable UUID brandId,
            @RequestBody UpdateBrandRequest request
    ) {
        return opsService.updateBrand(brandId, request);
    }
}
