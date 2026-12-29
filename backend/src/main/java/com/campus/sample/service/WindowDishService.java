package com.campus.sample.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.campus.sample.common.BizException;
import com.campus.sample.common.SecurityUtils;
import com.campus.sample.compliance.HashChainService;
import com.campus.sample.domain.dto.WindowDishSaveRequest;
import com.campus.sample.domain.entity.*;
import com.campus.sample.mapper.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 窗口固定售卖菜品池：按「窗口 × 餐次」维护固定可售菜品范围。
 * 排餐（recipe / recipe_item）仅允许从对应窗口餐次的固定池选品；
 * 管理员或经理调整固定池时，自动同步清理当日及以后已发布餐次中不在池内的菜品，
 * 历史餐次与已产生的留样记录不受影响。
 */
@Service
@RequiredArgsConstructor
public class WindowDishService {
    private static final Set<String> MEALS = Set.of("BREAKFAST", "LUNCH", "DINNER");

    private final WindowDishMapper windowDishMapper;
    private final DiningWindowMapper windowMapper;
    private final DishMapper dishMapper;
    private final RecipeMapper recipeMapper;
    private final RecipeItemMapper recipeItemMapper;
    private final HashChainService hashChainService;

    public List<WindowDish> list(Long windowId, String mealType) {
        var q = Wrappers.<WindowDish>lambdaQuery().orderByAsc(WindowDish::getDishId);
        Long scope = SecurityUtils.scopeCanteenId();
        if (scope != null) {
            List<Long> mine = windowMapper.selectList(Wrappers.<DiningWindow>lambdaQuery()
                    .eq(DiningWindow::getCanteenId, scope)).stream().map(DiningWindow::getId).toList();
            if (mine.isEmpty()) return List.of();
            if (windowId != null) {
                if (!mine.contains(windowId)) throw new BizException(403, "无权访问其他餐厅的业务数据");
                q.eq(WindowDish::getWindowId, windowId);
            } else {
                q.in(WindowDish::getWindowId, mine);
            }
        } else if (windowId != null) {
            q.eq(WindowDish::getWindowId, windowId);
        }
        if (mealType != null && !mealType.isBlank()) q.eq(WindowDish::getMealType, mealType);
        return windowDishMapper.selectList(q);
    }

    public List<Dish> pool(Long windowId, String mealType) {
        if (windowId == null || mealType == null || !MEALS.contains(mealType)) {
            throw new BizException(400, "请指定有效的窗口与餐次");
        }
        DiningWindow window = windowMapper.selectById(windowId);
        if (window == null) throw new BizException(404, "窗口不存在");
        SecurityUtils.requireScope(window.getCanteenId());
        List<Long> dishIds = windowDishMapper.selectList(Wrappers.<WindowDish>lambdaQuery()
                .eq(WindowDish::getWindowId, windowId)
                .eq(WindowDish::getMealType, mealType)).stream()
                .map(WindowDish::getDishId).toList();
        if (dishIds.isEmpty()) return List.of();
        return dishMapper.selectList(Wrappers.<Dish>lambdaQuery()
                .in(Dish::getId, dishIds).eq(Dish::getStatus, "ACTIVE")
                .orderByAsc(Dish::getCode));
    }

    @Transactional
    public Map<String, Object> save(WindowDishSaveRequest req) {
        SecurityUtils.requireAnyRole("ADMIN", "MANAGER");
        if (req.getWindowId() == null) throw new BizException(400, "请选择窗口");
        if (req.getMealType() == null || !MEALS.contains(req.getMealType())) {
            throw new BizException(400, "请选择有效餐次");
        }
        DiningWindow window = windowMapper.selectById(req.getWindowId());
        if (window == null) throw new BizException(404, "窗口不存在");
        SecurityUtils.requireScope(window.getCanteenId());

        List<Long> dishIds = req.getDishIds() == null ? List.of()
                : req.getDishIds().stream().filter(Objects::nonNull).distinct().sorted().toList();
        if (!dishIds.isEmpty()) {
            List<Dish> dishes = dishMapper.selectList(Wrappers.<Dish>lambdaQuery().in(Dish::getId, dishIds));
            Set<Long> found = dishes.stream().map(Dish::getId).collect(Collectors.toSet());
            List<String> missing = dishIds.stream().filter(id -> !found.contains(id)).map(String::valueOf).toList();
            if (!missing.isEmpty()) throw new BizException(400, "菜品不存在：" + String.join("、", missing));
            List<String> inactive = dishes.stream().filter(d -> !"ACTIVE".equals(d.getStatus()))
                    .map(Dish::getName).toList();
            if (!inactive.isEmpty()) throw new BizException(400, "已停用菜品不能加入固定池：" + String.join("、", inactive));
        }

        windowDishMapper.delete(Wrappers.<WindowDish>lambdaQuery()
                .eq(WindowDish::getWindowId, req.getWindowId())
                .eq(WindowDish::getMealType, req.getMealType()));
        for (Long dishId : dishIds) {
            WindowDish wd = new WindowDish();
            wd.setWindowId(req.getWindowId());
            wd.setMealType(req.getMealType());
            wd.setDishId(dishId);
            windowDishMapper.insert(wd);
        }

        // 同步清理当日及以后已发布餐次中超出固定池的菜品，避免固定池与排餐不一致
        Set<Long> allowed = new HashSet<>(dishIds);
        int pruned = 0;
        List<Recipe> recipes = recipeMapper.selectList(Wrappers.<Recipe>lambdaQuery()
                .eq(Recipe::getWindowId, req.getWindowId())
                .eq(Recipe::getMealType, req.getMealType())
                .ge(Recipe::getRecipeDate, LocalDate.now()));
        for (Recipe recipe : recipes) {
            List<RecipeItem> items = recipeItemMapper.selectList(Wrappers.<RecipeItem>lambdaQuery()
                    .eq(RecipeItem::getRecipeId, recipe.getId()));
            for (RecipeItem item : items) {
                if (!allowed.contains(item.getDishId())) {
                    recipeItemMapper.deleteById(item.getId());
                    pruned++;
                }
            }
        }

        hashChainService.record("WINDOW_DISH_UPDATE",
                window.getCode() + "/" + req.getMealType(),
                "固定池菜品 " + dishIds.size() + " 项，同步清理未来餐次菜品 " + pruned + " 项");

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("count", dishIds.size());
        result.put("prunedRecipeItems", pruned);
        result.put("bindings", list(req.getWindowId(), req.getMealType()));
        return result;
    }
}
