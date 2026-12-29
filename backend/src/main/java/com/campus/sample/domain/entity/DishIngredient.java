package com.campus.sample.domain.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("dish_ingredient")
public class DishIngredient {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long dishId;
    private Long ingredientId;
}
