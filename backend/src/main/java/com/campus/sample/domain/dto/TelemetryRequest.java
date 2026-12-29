package com.campus.sample.domain.dto;
import com.campus.sample.config.FlexibleLocalDateTimeDeserializer;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class TelemetryRequest {
    private String deviceCode;
    @NotNull(message = "留样柜不能为空")
    private Long cabinetId;
    @NotNull(message = "温度不能为空")
    private BigDecimal temperature;
    private BigDecimal humidity;
    @JsonDeserialize(using = FlexibleLocalDateTimeDeserializer.class)
    private LocalDateTime collectedAt;
}
