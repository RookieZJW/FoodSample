package com.campus.sample.domain.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("window_dish")
public class WindowDish {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long windowId;
    private String mealType;
    private Long dishId;
}
