package com.campus.sample.controller;

import com.campus.sample.common.Result;
import com.campus.sample.domain.dto.SampleActionRequest;
import com.campus.sample.domain.dto.SampleCreateRequest;
import com.campus.sample.domain.entity.SampleRecord;
import com.campus.sample.domain.vo.TraceVO;
import com.campus.sample.service.ReportService;
import com.campus.sample.service.SampleService;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/samples")
@RequiredArgsConstructor
public class SampleController {
    private final SampleService sampleService;
    private final ReportService reportService;

    @GetMapping
    public Result<List<SampleRecord>> list(LocalDate date, String mealType, String status, String keyword) {
        return Result.ok(sampleService.list(date, mealType, status, keyword));
    }

    @GetMapping("/{code}")
    public Result<SampleRecord> get(@PathVariable String code) {
        return Result.ok(sampleService.findByCode(code));
    }

    @PostMapping
    public Result<SampleRecord> create(@Valid @RequestBody SampleCreateRequest req) {
        return Result.ok(sampleService.create(req));
    }

    @PostMapping("/{code}/approve")
    public Result<SampleRecord> approve(@PathVariable String code, @RequestBody SampleActionRequest req) {
        return Result.ok(sampleService.approve(code, req));
    }

    @PostMapping("/{code}/destroy")
    public Result<SampleRecord> destroy(@PathVariable String code, @RequestBody SampleActionRequest req) {
        return Result.ok(sampleService.destroy(code, req));
    }

    @GetMapping("/{code}/trace")
    public Result<TraceVO> trace(@PathVariable String code) {
        return Result.ok(sampleService.trace(code));
    }

    @GetMapping("/reports/export")
    public void export(HttpServletResponse response, LocalDate date, String mealType) throws Exception {
        reportService.exportSamples(response, date, mealType);
    }
}
