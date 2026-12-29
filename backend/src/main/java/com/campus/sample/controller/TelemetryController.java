package com.campus.sample.controller;

import com.campus.sample.common.Result;
import com.campus.sample.domain.dto.TelemetryRequest;
import com.campus.sample.domain.entity.TemperatureReading;
import com.campus.sample.service.TelemetryService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/telemetry")
@RequiredArgsConstructor
public class TelemetryController {
    private final TelemetryService telemetryService;

    @PostMapping
    public Result<TemperatureReading> ingest(@Valid @RequestBody TelemetryRequest req) {
        return Result.ok(telemetryService.ingest(req));
    }

    @GetMapping
    public Result<java.util.List<TemperatureReading>> list(Long cabinetId, Integer limit) {
        return Result.ok(telemetryService.list(cabinetId, limit));
    }
}
