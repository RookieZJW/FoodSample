package com.campus.sample.domain.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("cabinet_slot")
public class CabinetSlot {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long cabinetId;
    private String code;
    private String status;
    private String currentSampleCode;
}
