package com.campus.sample.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.campus.sample.common.BizException;
import com.campus.sample.common.SecurityUtils;
import com.campus.sample.config.AlertWebSocketHandler;
import com.campus.sample.domain.dto.TelemetryRequest;
import com.campus.sample.domain.entity.AlertRecord;
import com.campus.sample.domain.entity.SampleCabinet;
import com.campus.sample.domain.entity.TemperatureReading;
import com.campus.sample.mapper.SampleCabinetMapper;
import com.campus.sample.mapper.TemperatureReadingMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class TelemetryService {
    private final TemperatureReadingMapper temperatureMapper;
    private final SampleCabinetMapper cabinetMapper;
    private final AlertService alertService;
    private final AlertWebSocketHandler webSocketHandler;

    @Transactional
    public TemperatureReading ingest(TelemetryRequest req) {
        SampleCabinet cabinet = cabinetMapper.selectById(req.getCabinetId());
        if (cabinet == null) throw new BizException(404, "留样柜不存在");
        LocalDateTime collected = req.getCollectedAt() == null ? LocalDateTime.now() : req.getCollectedAt();
        String device = req.getDeviceCode() == null ? cabinet.getCode() : req.getDeviceCode();

        TemperatureReading exists = temperatureMapper.selectOne(Wrappers.<TemperatureReading>lambdaQuery()
                .eq(TemperatureReading::getCabinetId, cabinet.getId())
                .eq(TemperatureReading::getDeviceCode, device)
                .eq(TemperatureReading::getCollectedAt, collected)
                .last("LIMIT 1"));
        if (exists != null) return exists;

        TemperatureReading reading = new TemperatureReading();
        reading.setCabinetId(cabinet.getId());
        reading.setDeviceCode(device);
        reading.setTemperature(req.getTemperature());
        reading.setHumidity(req.getHumidity());
        reading.setCollectedAt(collected);
        reading.setCreatedAt(LocalDateTime.now());
        temperatureMapper.insert(reading);

        BigDecimal min = cabinet.getMinTemp();
        BigDecimal max = cabinet.getMaxTemp();
        boolean over = req.getTemperature().compareTo(min) < 0 || req.getTemperature().compareTo(max) > 0;
        if (over) {
            AlertRecord alert = alertService.createIfAbsent("OVER_TEMP", "ERROR", cabinet.getCanteenId(),
                    cabinet.getId(), null, "留样柜温度超限",
                    cabinet.getName() + " 采集温度 " + req.getTemperature() + "℃，允许范围 "
                            + min + "~" + max + "℃；采集时间 " + collected);
            webSocketHandler.broadcast("{\"type\":\"OVER_TEMP\",\"cabinetId\":" + cabinet.getId()
                    + ",\"temperature\":" + req.getTemperature() + ",\"alertId\":" + alert.getId() + "}");
        }
        return reading;
    }

    public List<TemperatureReading> list(Long cabinetId, Integer limit) {
        Long scope = SecurityUtils.scopeCanteenId();
        List<Long> allowed = null;
        if (scope != null) {
            allowed = cabinetMapper.selectList(Wrappers.<SampleCabinet>lambdaQuery()
                    .eq(SampleCabinet::getCanteenId, scope)).stream().map(SampleCabinet::getId).toList();
            if (allowed.isEmpty()) return List.of();
        }
        var q = Wrappers.<TemperatureReading>lambdaQuery().orderByDesc(TemperatureReading::getCollectedAt);
        if (cabinetId != null) {
            if (allowed != null && !allowed.contains(cabinetId)) {
                throw new BizException(403, "无权访问其他餐厅的业务数据");
            }
            q.eq(TemperatureReading::getCabinetId, cabinetId);
        } else if (allowed != null) {
            q.in(TemperatureReading::getCabinetId, allowed);
        }
        return temperatureMapper.selectList(q.last("LIMIT " + Math.min(limit == null ? 120 : limit, 500)));
    }
}
