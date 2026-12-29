package com.campus.sample.iot;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.campus.sample.domain.dto.TelemetryRequest;
import com.campus.sample.domain.entity.SampleCabinet;
import com.campus.sample.mapper.SampleCabinetMapper;
import com.campus.sample.service.TelemetryService;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Scheduled;
import com.campus.sample.common.SecurityUtils;
import org.springframework.stereotype.Component;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;

@Component
@Profile("local")
@ConditionalOnProperty(name = "app.simulator.enabled", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
public class SimulatedDevicePublisher {
    private final SampleCabinetMapper cabinetMapper;
    private final TelemetryService telemetryService;
    private final AtomicInteger counter = new AtomicInteger();

    @Scheduled(fixedDelayString = "${app.simulator.interval-ms:8000}")
    public void publish() {
        int tick = counter.incrementAndGet();
        for (SampleCabinet cabinet : cabinetMapper.selectList(Wrappers.emptyWrapper())) {
            double base = 4.2 + ThreadLocalRandom.current().nextDouble(-0.8, 0.9);
            if (tick % 25 == 0 && cabinet.getId() == 1L) base = 9.4;
            BigDecimal temp = BigDecimal.valueOf(base).setScale(1, RoundingMode.HALF_UP);
            BigDecimal hum = BigDecimal.valueOf(52 + ThreadLocalRandom.current().nextDouble(-4, 4))
                    .setScale(1, RoundingMode.HALF_UP);
            TelemetryRequest req = new TelemetryRequest();
            req.setDeviceCode(cabinet.getCode() + "-SENSOR");
            req.setCabinetId(cabinet.getId());
            req.setTemperature(temp);
            req.setHumidity(hum);
            req.setCollectedAt(LocalDateTime.now().withNano(0));
            SecurityUtils.runAsSystem(() -> telemetryService.ingest(req));
        }
    }
}
