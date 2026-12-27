package com.dellivery.backend.controller;

import com.dellivery.backend.dto.request.NdrActionRequest;
import com.dellivery.backend.dto.response.TimelineEventResponse;
import com.dellivery.backend.dto.response.WritebackResponse;
import com.dellivery.backend.service.WritebackService;

import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1")
public class WritebackController {

    private final WritebackService writebackService;

    public WritebackController(WritebackService writebackService) {
        this.writebackService = writebackService;
    }

    @PostMapping("/shipments/{awb}/actions")
    public WritebackResponse executeAction(
            @PathVariable String awb,
            @RequestBody NdrActionRequest request
    ) {
        return writebackService.execute(awb, request);
    }

    @GetMapping("/shipments/{awb}/timeline")
    public List<TimelineEventResponse> getTimeline(
            @PathVariable String awb
    ) {
        return writebackService.getTimeline(awb);
    }
}