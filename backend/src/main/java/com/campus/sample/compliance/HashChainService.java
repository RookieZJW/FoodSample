package com.campus.sample.compliance;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.campus.sample.common.SecurityUtils;
import com.campus.sample.domain.entity.SampleAuditLog;
import com.campus.sample.mapper.SampleAuditLogMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class HashChainService {
    private static final String GENESIS = "0000000000000000000000000000000000000000000000000000000000000000";
    private final SampleAuditLogMapper logMapper;

    @Transactional
    public SampleAuditLog record(String eventType, String entityCode, String payload) {
        String operator;
        try {
            operator = SecurityUtils.currentUser().getUser().getRealName();
        } catch (Exception e) {
            operator = "SYSTEM";
        }
        SampleAuditLog last = logMapper.selectOne(Wrappers.<SampleAuditLog>lambdaQuery()
                .orderByDesc(SampleAuditLog::getId).last("LIMIT 1"));
        String prev = last == null ? GENESIS : last.getCurrHash();
        LocalDateTime now = LocalDateTime.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
        String curr = sha256(prev + "|" + eventType + "|" + entityCode + "|" + operator + "|" + payload + "|" + now);
        SampleAuditLog log = new SampleAuditLog();
        log.setEventType(eventType);
        log.setEntityCode(entityCode);
        log.setOperator(operator);
        log.setPayload(payload);
        log.setPrevHash(prev);
        log.setCurrHash(curr);
        log.setCreatedAt(now);
        logMapper.insert(log);
        return log;
    }

    public Map<String, Object> verify() {
        List<SampleAuditLog> logs = logMapper.selectList(Wrappers.<SampleAuditLog>lambdaQuery()
                .orderByAsc(SampleAuditLog::getId));
        String prev = GENESIS;
        int brokenIndex = -1;
        for (int i = 0; i < logs.size(); i++) {
            SampleAuditLog item = logs.get(i);
            String expected = sha256(prev + "|" + item.getEventType() + "|" + item.getEntityCode()
                    + "|" + item.getOperator() + "|" + item.getPayload() + "|" + item.getCreatedAt());
            if (!prev.equals(item.getPrevHash()) || !expected.equals(item.getCurrHash())) {
                brokenIndex = i;
                break;
            }
            prev = item.getCurrHash();
        }
        Map<String, Object> result = new HashMap<>();
        result.put("valid", brokenIndex < 0);
        result.put("total", logs.size());
        result.put("brokenIndex", brokenIndex);
        result.put("headHash", prev);
        return result;
    }

    public static String sha256(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 不可用", e);
        }
    }
}
