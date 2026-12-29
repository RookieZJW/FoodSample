package com.campus.sample.domain.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("recipe_item")
public class RecipeItem {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long recipeId;
    private Long dishId;
    private Integer expectedQty;
}
