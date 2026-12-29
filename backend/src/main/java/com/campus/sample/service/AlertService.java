package com.campus.sample.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.campus.sample.common.BizException;
import com.campus.sample.common.SecurityUtils;
import com.campus.sample.domain.dto.AlertHandleRequest;
import com.campus.sample.domain.entity.AlertRecord;
import com.campus.sample.mapper.AlertRecordMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class AlertService {
    private final AlertRecordMapper alertMapper;

    @Transactional
    public AlertRecord createIfAbsent(String type, String level, Long canteenId, Long cabinetId,
                                      String sampleCode, String title, String content) {
        var q = Wrappers.<AlertRecord>lambdaQuery()
                .eq(AlertRecord::getAlertType, type)
                .eq(AlertRecord::getTitle, title)
                .eq(AlertRecord::getStatus, "OPEN");
        if (sampleCode != null) q.eq(AlertRecord::getSampleCode, sampleCode);
        if (cabinetId != null) q.eq(AlertRecord::getCabinetId, cabinetId);
        if (canteenId != null) q.eq(AlertRecord::getCanteenId, canteenId);
        AlertRecord exists = alertMapper.selectOne(q.last("LIMIT 1"));
        if (exists != null) return exists;
        AlertRecord alert = new AlertRecord();
        alert.setAlertType(type);
        alert.setLevel(level);
        alert.setCanteenId(canteenId);
        alert.setCabinetId(cabinetId);
        alert.setSampleCode(sampleCode);
        alert.setTitle(title);
        alert.setContent(content);
        alert.setStatus("OPEN");
        alert.setCreatedAt(LocalDateTime.now());
        alertMapper.insert(alert);
        return alert;
    }

    public List<AlertRecord> list(String status, String type, Integer limit) {
        Long scope = SecurityUtils.scopeCanteenId();
        var q = Wrappers.<AlertRecord>lambdaQuery().orderByDesc(AlertRecord::getCreatedAt);
        if (scope != null) q.eq(AlertRecord::getCanteenId, scope);
        if (status != null && !status.isBlank()) q.eq(AlertRecord::getStatus, status);
        if (type != null && !type.isBlank()) q.eq(AlertRecord::getAlertType, type);
        return alertMapper.selectList(q.last("LIMIT " + Math.min(limit == null ? 100 : limit, 500)));
    }

    @Transactional
    public AlertRecord handle(Long id, AlertHandleRequest request) {
        SecurityUtils.requireAnyRole("ADMIN", "MANAGER", "SAFETY");
        AlertRecord alert = alertMapper.selectById(id);
        if (alert == null) throw new BizException(404, "告警不存在");
        SecurityUtils.requireScope(alert.getCanteenId());
        var user = SecurityUtils.currentUser().getUser();
        alert.setHandleBy(user.getId());
        alert.setHandleByName(user.getRealName());
        alert.setHandleNote(request.getNote());
        alert.setStatus(Boolean.TRUE.equals(request.getClose()) ? "CLOSED" : "HANDLING");
        alert.setHandledAt(LocalDateTime.now());
        alertMapper.updateById(alert);
        return alert;
    }
}
