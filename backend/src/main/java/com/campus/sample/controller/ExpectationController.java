package com.campus.sample.controller;

import com.campus.sample.common.Result;
import com.campus.sample.domain.vo.ExpectationVO;
import com.campus.sample.service.ExpectationService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/expectations")
@RequiredArgsConstructor
public class ExpectationController {
    private final ExpectationService expectationService;

    @GetMapping
    public Result<List<ExpectationVO>> list(LocalDate date, String mealType, Long canteenId) {
        return Result.ok(expectationService.list(date, mealType, canteenId));
    }

    @GetMapping("/missing")
    public Result<List<ExpectationVO>> missing(LocalDate date, String mealType, Long canteenId) {
        return Result.ok(expectationService.missing(date, mealType, canteenId));
    }
}
