package com.campus.sample.domain.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.math.BigDecimal;

@Data
@TableName("sample_cabinet")
public class SampleCabinet {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long canteenId;
    private String code;
    private String name;
    private String location;
    private BigDecimal minTemp;
    private BigDecimal maxTemp;
    private String status;
}
