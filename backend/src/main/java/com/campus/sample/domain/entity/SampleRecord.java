package com.campus.sample.domain.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("sample_record")
public class SampleRecord {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String sampleCode;
    private Long canteenId;
    private Long windowId;
    private Long recipeId;
    private Long dishId;
    private String dishName;
    private String mealType;
    private LocalDate mealDate;
    private BigDecimal weightG;
    private Long cabinetId;
    private Long slotId;
    private Long sampleBy;
    private String sampleByName;
    private LocalDateTime sampleAt;
    private LocalDateTime expireAt;
    private String photoUrl;
    private String photoWatermark;
    private String status;
    private Long destroyBy;
    private String destroyByName;
    private LocalDateTime destroyAt;
    private String destroyPhotoUrl;
    private Integer isSupplement;
    private String supplementReason;
    private Long approvedBy;
    private String approvedByName;
    private LocalDateTime approvedAt;
    private String remark;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
