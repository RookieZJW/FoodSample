package com.campus.sample.controller;

import com.campus.sample.common.Result;
import com.campus.sample.domain.dto.AlertHandleRequest;
import com.campus.sample.domain.entity.AlertRecord;
import com.campus.sample.service.AlertService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/alerts")
@RequiredArgsConstructor
public class AlertController {
    private final AlertService alertService;

    @GetMapping
    public Result<List<AlertRecord>> list(String status, String type, Integer limit) {
        return Result.ok(alertService.list(status, type, limit));
    }

    @PostMapping("/{id}/handle")
    public Result<AlertRecord> handle(@PathVariable Long id, @RequestBody AlertHandleRequest req) {
        return Result.ok(alertService.handle(id, req));
    }
}
