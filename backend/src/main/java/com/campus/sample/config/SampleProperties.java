package com.campus.sample.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import java.math.BigDecimal;

@Data
@Component
@ConfigurationProperties(prefix = "sample")
public class SampleProperties {
    private BigDecimal minWeightG = new BigDecimal("125");
    private int keepHours = 48;
    private BigDecimal minTemp = new BigDecimal("0");
    private BigDecimal maxTemp = new BigDecimal("8");
}
