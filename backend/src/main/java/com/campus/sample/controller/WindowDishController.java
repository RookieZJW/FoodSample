package com.campus.sample.controller;

import com.campus.sample.common.Result;
import com.campus.sample.domain.dto.WindowDishSaveRequest;
import com.campus.sample.domain.entity.Dish;
import com.campus.sample.domain.entity.WindowDish;
import com.campus.sample.service.WindowDishService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/window-dishes")
@RequiredArgsConstructor
public class WindowDishController {
    private final WindowDishService service;

    @GetMapping
    public Result<List<WindowDish>> list(Long windowId, String mealType) {
        return Result.ok(service.list(windowId, mealType));
    }

    @GetMapping("/pool")
    public Result<List<Dish>> pool(Long windowId, String mealType) {
        return Result.ok(service.pool(windowId, mealType));
    }

    @PutMapping
    public Result<Map<String, Object>> save(@RequestBody WindowDishSaveRequest req) {
        return Result.ok(service.save(req));
    }
}
