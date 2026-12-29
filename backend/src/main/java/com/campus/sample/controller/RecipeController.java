package com.campus.sample.controller;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.campus.sample.common.BizException;
import com.campus.sample.common.Result;
import com.campus.sample.common.SecurityUtils;
import com.campus.sample.domain.dto.RecipeSaveRequest;
import com.campus.sample.domain.entity.DiningWindow;
import com.campus.sample.domain.entity.Dish;
import com.campus.sample.domain.entity.Recipe;
import com.campus.sample.domain.entity.RecipeItem;
import com.campus.sample.domain.entity.WindowDish;
import com.campus.sample.mapper.DiningWindowMapper;
import com.campus.sample.mapper.DishMapper;
import com.campus.sample.mapper.RecipeItemMapper;
import com.campus.sample.mapper.RecipeMapper;
import com.campus.sample.mapper.WindowDishMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/recipes")
@RequiredArgsConstructor
public class RecipeController {
    private final RecipeMapper recipeMapper;
    private final RecipeItemMapper itemMapper;
    private final WindowDishMapper windowDishMapper;
    private final DiningWindowMapper windowMapper;
    private final DishMapper dishMapper;

    @GetMapping
    public Result<List<Recipe>> list(LocalDate date, String mealType, Long canteenId) {
        Long scopeId = SecurityUtils.resolveCanteenFilter(canteenId);
        var q = Wrappers.<Recipe>lambdaQuery().orderByDesc(Recipe::getRecipeDate, Recipe::getMealType);
        if (date != null) q.eq(Recipe::getRecipeDate, date);
        if (mealType != null && !mealType.isBlank()) q.eq(Recipe::getMealType, mealType);
        if (scopeId != null) q.eq(Recipe::getCanteenId, scopeId);
        return Result.ok(recipeMapper.selectList(q.last("LIMIT 200")));
    }

    @GetMapping("/{id}/items")
    public Result<List<RecipeItem>> items(@PathVariable Long id) {
        Recipe recipe = recipeMapper.selectById(id);
        if (recipe == null) throw new BizException(404, "菜谱不存在");
        SecurityUtils.requireScope(recipe.getCanteenId());
        return Result.ok(itemMapper.selectList(Wrappers.<RecipeItem>lambdaQuery()
                .eq(RecipeItem::getRecipeId, id)));
    }

    @PostMapping
    public Result<Recipe> save(@RequestBody RecipeSaveRequest req) {
        SecurityUtils.requireAnyRole("ADMIN", "MANAGER");
        if (req.getDishIds().isEmpty()) throw new BizException(400, "至少选择一个菜品");
        Long scopeForWrite = SecurityUtils.scopeCanteenId();
        if (scopeForWrite != null && (req.getCanteenId() == null
                || scopeForWrite.longValue() != req.getCanteenId().longValue())) {
            throw new BizException(403, "无权访问其他餐厅的业务数据");
        }
        SecurityUtils.requireScope(req.getCanteenId());
        DiningWindow window = windowMapper.selectById(req.getWindowId());
        if (window == null) throw new BizException(404, "窗口不存在");
        if (window.getCanteenId().longValue() != req.getCanteenId().longValue()) {
            throw new BizException(400, "窗口与所属餐厅不匹配");
        }
        SecurityUtils.requireScope(window.getCanteenId());
        Set<Long> allowed = windowDishMapper.selectList(Wrappers.<WindowDish>lambdaQuery()
                .eq(WindowDish::getWindowId, req.getWindowId())
                .eq(WindowDish::getMealType, req.getMealType()))
                .stream().map(WindowDish::getDishId).collect(Collectors.toSet());
        List<Long> outOfPool = req.getDishIds().stream().distinct()
                .filter(id -> !allowed.contains(id)).toList();
        if (!outOfPool.isEmpty()) {
            String names = dishMapper.selectList(Wrappers.<Dish>lambdaQuery().in(Dish::getId, outOfPool))
                    .stream().map(Dish::getName).collect(Collectors.joining("、"));
            throw new BizException(400, "菜品不在该窗口该餐次的固定售卖范围内，请先调整固定菜品池：" + names);
        }
        Recipe recipe = recipeMapper.selectOne(Wrappers.<Recipe>lambdaQuery()
                .eq(Recipe::getCanteenId, req.getCanteenId())
                .eq(Recipe::getWindowId, req.getWindowId())
                .eq(Recipe::getRecipeDate, req.getRecipeDate())
                .eq(Recipe::getMealType, req.getMealType()));
        if (recipe == null) {
            recipe = new Recipe();
            recipe.setCanteenId(req.getCanteenId());
            recipe.setWindowId(req.getWindowId());
            recipe.setRecipeDate(req.getRecipeDate());
            recipe.setMealType(req.getMealType());
            recipe.setStatus("PUBLISHED");
            recipe.setCreatedAt(LocalDateTime.now());
            recipeMapper.insert(recipe);
        } else {
            itemMapper.delete(Wrappers.<RecipeItem>lambdaQuery().eq(RecipeItem::getRecipeId, recipe.getId()));
        }
        for (Long dishId : req.getDishIds().stream().distinct().toList()) {
            RecipeItem item = new RecipeItem();
            item.setRecipeId(recipe.getId());
            item.setDishId(dishId);
            item.setExpectedQty(150);
            itemMapper.insert(item);
        }
        return Result.ok(recipe);
    }
}
