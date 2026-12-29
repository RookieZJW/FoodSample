package com.campus.sample.domain.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("dining_window")
public class DiningWindow {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long canteenId;
    private String code;
    private String name;
    private String status;
}
