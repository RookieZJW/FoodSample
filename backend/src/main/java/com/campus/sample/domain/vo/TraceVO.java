package com.campus.sample.domain.vo;
import com.campus.sample.domain.entity.*;
import lombok.Data;
import java.util.List;
import java.util.Map;

@Data
public class TraceVO {
    private SampleRecord sample;
    private Dish dish;
    private SampleCabinet cabinet;
    private CabinetSlot slot;
    private List<Map<String, Object>> ingredients;
    private List<TemperatureReading> temperatures;
    private List<SampleAuditLog> auditLogs;
    /** 操作存证链仅系统管理员与监管只读可见；false 时不对外提供 */
    private boolean auditVisible;
    private Boolean hashValid;
    private Integer auditTotal;
}
