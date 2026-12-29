package com.campus.sample.domain.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@TableName("alert_record")
public class AlertRecord {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String alertType;
    private String level;
    private Long canteenId;
    private Long cabinetId;
    private String sampleCode;
    private String title;
    private String content;
    private String status;
    private Long handleBy;
    private String handleByName;
    private String handleNote;
    private LocalDateTime handledAt;
    private LocalDateTime createdAt;
}
