package com.campus.sample.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.campus.sample.common.SecurityUtils;
import com.campus.sample.domain.entity.*;
import com.campus.sample.domain.vo.ExpectationVO;
import com.campus.sample.mapper.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.time.LocalDate;
import java.util.*;

@Service
@RequiredArgsConstructor
public class DashboardService {
    private final SampleRecordMapper sampleMapper;
    private final AlertRecordMapper alertMapper;
    private final SampleCabinetMapper cabinetMapper;
    private final TemperatureReadingMapper temperatureMapper;
    private final ExpectationService expectationService;

    public Map<String, Object> summary() {
        Long scope = SecurityUtils.scopeCanteenId();
        LocalDate today = LocalDate.now();
        List<ExpectationVO> todayExpected = expectationService.list(today, null, null);
        long expectedCount = todayExpected.size();
        long sampledCount = todayExpected.stream().filter(ExpectationVO::isSampled).count();
        long missingCount = expectedCount - sampledCount;
        var sampleScope = Wrappers.<SampleRecord>lambdaQuery()
                .eq(scope != null, SampleRecord::getCanteenId, scope);
        long inCabinet = sampleMapper.selectCount(sampleScope.eq(SampleRecord::getStatus, "IN_CABINET"));
        long expired = sampleMapper.selectCount(Wrappers.<SampleRecord>lambdaQuery()
                .eq(scope != null, SampleRecord::getCanteenId, scope)
                .eq(SampleRecord::getStatus, "EXPIRED"));
        long pending = sampleMapper.selectCount(Wrappers.<SampleRecord>lambdaQuery()
                .eq(scope != null, SampleRecord::getCanteenId, scope)
                .eq(SampleRecord::getStatus, "PENDING_SUPPLEMENT"));
        long openAlerts = alertMapper.selectCount(Wrappers.<AlertRecord>lambdaQuery()
                .eq(scope != null, AlertRecord::getCanteenId, scope)
                .in(AlertRecord::getStatus, List.of("OPEN", "HANDLING")));
        double complianceRate = expectedCount == 0 ? 100.0
                : Math.round(sampledCount * 10000.0 / expectedCount) / 100.0;

        List<Map<String, Object>> trend = new ArrayList<>();
        for (int i = 6; i >= 0; i--) {
            LocalDate day = today.minusDays(i);
            int dayExpected = expectationService.list(day, null, null).size();
            long daySampled = sampleMapper.selectCount(Wrappers.<SampleRecord>lambdaQuery()
                    .eq(scope != null, SampleRecord::getCanteenId, scope)
                    .eq(SampleRecord::getMealDate, day)
                    .ne(SampleRecord::getStatus, "REJECTED"));
            Map<String, Object> point = new LinkedHashMap<>();
            point.put("date", day.toString().substring(5));
            point.put("expected", dayExpected);
            point.put("sampled", (int) Math.min(daySampled, 999));
            trend.add(point);
        }

        List<Map<String, Object>> cabinetTemps = new ArrayList<>();
        for (SampleCabinet cabinet : cabinetMapper.selectList(Wrappers.<SampleCabinet>lambdaQuery()
                .eq(scope != null, SampleCabinet::getCanteenId, scope))) {
            TemperatureReading last = temperatureMapper.selectOne(Wrappers.<TemperatureReading>lambdaQuery()
                    .eq(TemperatureReading::getCabinetId, cabinet.getId())
                    .orderByDesc(TemperatureReading::getCollectedAt).last("LIMIT 1"));
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("cabinetId", cabinet.getId());
            item.put("cabinetName", cabinet.getName());
            item.put("temperature", last == null ? null : last.getTemperature());
            item.put("humidity", last == null ? null : last.getHumidity());
            item.put("collectedAt", last == null ? null : last.getCollectedAt());
            item.put("minTemp", cabinet.getMinTemp());
            item.put("maxTemp", cabinet.getMaxTemp());
            cabinetTemps.add(item);
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("todayExpected", (int) expectedCount);
        data.put("todaySampled", (int) sampledCount);
        data.put("todayMissing", (int) missingCount);
        data.put("complianceRate", complianceRate);
        data.put("inCabinet", (int) inCabinet);
        data.put("expired", (int) expired);
        data.put("pendingSupplement", (int) pending);
        data.put("openAlerts", (int) openAlerts);
        data.put("trend", trend);
        data.put("cabinetTemps", cabinetTemps);
        return data;
    }
}
