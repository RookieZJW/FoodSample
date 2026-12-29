package com.campus.sample.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.campus.sample.common.BizException;
import com.campus.sample.common.SecurityUtils;
import com.campus.sample.domain.entity.*;
import com.campus.sample.domain.vo.ExpectationVO;
import com.campus.sample.mapper.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.time.LocalDate;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ExpectationService {
    private final RecipeMapper recipeMapper;
    private final RecipeItemMapper recipeItemMapper;
    private final DishMapper dishMapper;
    private final DiningWindowMapper windowMapper;
    private final SampleRecordMapper sampleMapper;

    public List<ExpectationVO> list(LocalDate date, String mealType, Long canteenId) {
        canteenId = SecurityUtils.resolveCanteenFilter(canteenId);
        LocalDate target = date == null ? LocalDate.now() : date;
        var recipeQuery = Wrappers.<Recipe>lambdaQuery().eq(Recipe::getRecipeDate, target);
        if (mealType != null && !mealType.isBlank()) recipeQuery.eq(Recipe::getMealType, mealType);
        if (canteenId != null) recipeQuery.eq(Recipe::getCanteenId, canteenId);
        List<Recipe> recipes = recipeMapper.selectList(recipeQuery.orderByAsc(Recipe::getWindowId));
        if (recipes.isEmpty()) return List.of();

        List<Long> recipeIds = recipes.stream().map(Recipe::getId).toList();
        Map<Long, Recipe> recipeMap = recipes.stream().collect(Collectors.toMap(Recipe::getId, Function.identity()));
        Map<Long, DiningWindow> windowMap = windowMapper.selectList(Wrappers.emptyWrapper()).stream()
                .collect(Collectors.toMap(DiningWindow::getId, Function.identity()));
        Map<Long, Dish> dishMap = dishMapper.selectList(Wrappers.emptyWrapper()).stream()
                .collect(Collectors.toMap(Dish::getId, Function.identity()));

        List<RecipeItem> items = recipeItemMapper.selectList(Wrappers.<RecipeItem>lambdaQuery()
                .in(RecipeItem::getRecipeId, recipeIds));
        List<SampleRecord> samples = sampleMapper.selectList(Wrappers.<SampleRecord>lambdaQuery()
                .eq(SampleRecord::getMealDate, target)
                .in(SampleRecord::getRecipeId, recipeIds)
                .ne(SampleRecord::getStatus, "REJECTED"));
        Map<String, SampleRecord> sampleMap = samples.stream()
                .collect(Collectors.toMap(s -> s.getRecipeId() + ":" + s.getDishId(), Function.identity(), (a, b) -> a));

        List<ExpectationVO> result = new ArrayList<>();
        for (RecipeItem item : items) {
            Recipe recipe = recipeMap.get(item.getRecipeId());
            Dish dish = dishMap.get(item.getDishId());
            if (recipe == null || dish == null || (dish.getMustSample() != null && dish.getMustSample() == 0)) continue;
            SampleRecord sample = sampleMap.get(recipe.getId() + ":" + item.getDishId());
            ExpectationVO vo = new ExpectationVO();
            vo.setRecipeId(recipe.getId());
            vo.setCanteenId(recipe.getCanteenId());
            vo.setWindowId(recipe.getWindowId());
            DiningWindow w = windowMap.get(recipe.getWindowId());
            vo.setWindowName(w == null ? "" : w.getName());
            vo.setDishId(dish.getId());
            vo.setDishName(dish.getName());
            vo.setCategory(dish.getCategory());
            vo.setHighRisk(dish.getIsHighRisk());
            vo.setMealType(recipe.getMealType());
            vo.setMealDate(recipe.getRecipeDate());
            vo.setSampled(sample != null);
            if (sample != null) {
                vo.setSampleCode(sample.getSampleCode());
                vo.setSampleAt(sample.getSampleAt());
                vo.setWeightG(sample.getWeightG());
                vo.setStatus(sample.getStatus());
                vo.setPhotoUrl(sample.getPhotoUrl());
            }
            result.add(vo);
        }
        result.sort(Comparator.comparing(ExpectationVO::getWindowId)
                .thenComparing(ExpectationVO::getDishId));
        return result;
    }

    public List<ExpectationVO> missing(LocalDate date, String mealType, Long canteenId) {
        return list(date, mealType, canteenId).stream().filter(vo -> !vo.isSampled()).toList();
    }
}
