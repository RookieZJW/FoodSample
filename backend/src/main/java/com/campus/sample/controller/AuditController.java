package com.campus.sample.controller;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.campus.sample.common.Result;
import com.campus.sample.common.SecurityUtils;
import com.campus.sample.compliance.HashChainService;
import com.campus.sample.domain.entity.SampleAuditLog;
import com.campus.sample.mapper.SampleAuditLogMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/audit")
@RequiredArgsConstructor
public class AuditController {
    private final HashChainService hashChain;
    private final SampleAuditLogMapper logMapper;

    @GetMapping("/logs")
    public Result<List<SampleAuditLog>> logs(String keyword) {
        SecurityUtils.requireAnyRole("ADMIN", "INSPECTOR");
        var q = Wrappers.<SampleAuditLog>lambdaQuery().orderByDesc(SampleAuditLog::getId).last("LIMIT 200");
        if (keyword != null && !keyword.isBlank()) q.like(SampleAuditLog::getEntityCode, keyword);
        return Result.ok(logMapper.selectList(q));
    }

    @GetMapping("/verify")
    public Result<Map<String, Object>> verify() {
        SecurityUtils.requireAnyRole("ADMIN", "INSPECTOR");
        return Result.ok(hashChain.verify());
    }
}
