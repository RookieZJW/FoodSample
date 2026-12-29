package com.campus.sample.domain.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("temperature_reading")
public class TemperatureReading {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long cabinetId;
    private String deviceCode;
    private BigDecimal temperature;
    private BigDecimal humidity;
    private LocalDateTime collectedAt;
    private LocalDateTime createdAt;
}
