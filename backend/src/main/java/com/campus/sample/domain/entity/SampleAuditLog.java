package com.campus.sample.domain.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@TableName("sample_audit_log")
public class SampleAuditLog {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String eventType;
    private String entityCode;
    private String operator;
    private String payload;
    private String prevHash;
    private String currHash;
    private LocalDateTime createdAt;
}
