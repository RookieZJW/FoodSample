package com.campus.sample.job;

import com.campus.sample.domain.vo.ExpectationVO;
import com.campus.sample.service.AlertService;
import com.campus.sample.service.ExpectationService;
import org.quartz.Job;
import org.quartz.JobExecutionContext;
import org.springframework.beans.factory.annotation.Autowired;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

public class MissingSampleJob implements Job {
    @Autowired private ExpectationService expectationService;
    @Autowired private AlertService alertService;

    @Override
    public void execute(JobExecutionContext context) {
        LocalDate today = LocalDate.now();
        LocalTime now = LocalTime.now();
        List<String> meals = new ArrayList<>();
        if (now.isAfter(LocalTime.of(9, 30))) meals.add("BREAKFAST");
        if (now.isAfter(LocalTime.of(13, 30))) meals.add("LUNCH");
        if (now.isAfter(LocalTime.of(19, 30))) meals.add("DINNER");
        for (String meal : meals) {
            // 定时任务跨餐厅扫描，需要系统身份
            java.util.List<ExpectationVO> missing = com.campus.sample.common.SecurityUtils
                    .callAsSystem(() -> expectationService.missing(today, meal, null));
            for (ExpectationVO vo : missing) {
                alertService.createIfAbsent("MISSING_SAMPLE", "WARN", vo.getCanteenId(), null, null,
                        "应留菜品缺留：" + vo.getDishName(),
                        vo.getMealDate() + " " + meal + " · " + vo.getWindowName()
                                + " · " + vo.getDishName() + "（菜品ID：" + vo.getDishId() + "）");
            }
        }
    }
}
