package com.campus.sample.config;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.campus.sample.domain.entity.*;
import com.campus.sample.mapper.*;
import com.campus.sample.service.FileStorageService;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.DatabasePopulatorUtils;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import javax.sql.DataSource;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class InitDemoDataRunner implements ApplicationRunner {
    private final SysUserMapper userMapper;
    private final RecipeMapper recipeMapper;
    private final RecipeItemMapper recipeItemMapper;
    private final SampleRecordMapper sampleMapper;
    private final CabinetSlotMapper slotMapper;
    private final TemperatureReadingMapper temperatureMapper;
    private final WindowDishMapper windowDishMapper;
    private final DiningWindowMapper windowMapper;
    private final FileStorageService fileStorage;
    private final PasswordEncoder passwordEncoder;
    private final com.campus.sample.service.TelemetryService telemetryService;
    private final com.campus.sample.service.ExpiryScanService expiryScanService;
    private final DataSource dataSource;

    @Override
    public void run(ApplicationArguments args) throws Exception {
        // 空库首次启动：自动导入 sql/data.sql（餐厅/窗口/专柜/格位/菜品/供应商/食材/合规规则/演示账号），
        // 之后重启不会重复插入，数据持久保留在 MySQL 中。
        if (userMapper.selectCount(Wrappers.emptyWrapper()) == 0) {
            ResourceDatabasePopulator populator = new ResourceDatabasePopulator();
            populator.setSqlScriptEncoding("UTF-8");
            populator.addScript(new ClassPathResource("sql/data.sql"));
            DatabasePopulatorUtils.execute(populator, dataSource);
            System.out.println("=== 检测到空库，已自动导入基础档案种子数据 sql/data.sql ===");
        }
        for (SysUser user : userMapper.selectList(Wrappers.emptyWrapper())) {
            if (!user.getPassword().startsWith("$2")) {
                user.setPassword(passwordEncoder.encode(user.getPassword()));
                userMapper.updateById(user);
            }
        }
        if (recipeMapper.selectCount(Wrappers.emptyWrapper()) == 0) initRecipes();
        if (sampleMapper.selectCount(Wrappers.emptyWrapper()) == 0) initSamples();
        if (temperatureMapper.selectCount(Wrappers.emptyWrapper()) == 0) initTemperatures();
        // 启动即做一次到期扫描：演示库里「2 天前」的留样已超过 48h，立即置为 EXPIRED 并生成告警，
        // 不必等定时任务的首个调度周期（启动后约 5 分钟）。
        expiryScanService.scan();
        System.out.println("=== 演示数据已就绪：http://localhost:8080/swagger-ui.html ===");
        System.out.println("=== 账号：admin/admin123  manager/123456  safety/123456  sampler/123456  inspector/123456 ===");
    }

    private void initRecipes() {
        LocalDate today = LocalDate.now();
        Map<String, List<Long>> pools = new HashMap<>();
        for (WindowDish wd : windowDishMapper.selectList(Wrappers.emptyWrapper())) {
            pools.computeIfAbsent(wd.getWindowId() + "/" + wd.getMealType(), k -> new ArrayList<>()).add(wd.getDishId());
        }
        List<DiningWindow> windows = windowMapper.selectList(Wrappers.emptyWrapper());
        for (int offset = -2; offset <= 0; offset++) {
            LocalDate day = today.plusDays(offset);
            for (DiningWindow window : windows) {
                for (String meal : List.of("BREAKFAST", "LUNCH", "DINNER")) {
                    List<Long> pool = pools.getOrDefault(window.getId() + "/" + meal, List.of())
                            .stream().sorted().toList();
                    // 西西里餐厅「炉火家常」午餐保留 4 道演示菜品（含「凉拌黄瓜」缺留场景），其余按固定池取 6 道
                    int take = (window.getId() == 1L && "LUNCH".equals(meal)) ? 4 : 6;
                    List<Long> dishes = pool.stream().limit(take).toList();
                    if (dishes.isEmpty()) continue;
                    Recipe recipe = new Recipe();
                    recipe.setCanteenId(window.getCanteenId());
                    recipe.setWindowId(window.getId());
                    recipe.setRecipeDate(day);
                    recipe.setMealType(meal);
                    recipe.setStatus("PUBLISHED");
                    recipe.setCreatedAt(LocalDateTime.now());
                    recipeMapper.insert(recipe);
                    for (Long dishId : dishes) {
                        RecipeItem item = new RecipeItem();
                        item.setRecipeId(recipe.getId());
                        item.setDishId(dishId);
                        item.setExpectedQty(150);
                        recipeItemMapper.insert(item);
                    }
                }
            }
        }
    }

    private void initSamples() throws Exception {
        LocalDate today = LocalDate.now();
        Recipe todayLunchW1 = recipeMapper.selectOne(Wrappers.<Recipe>lambdaQuery()
                .eq(Recipe::getRecipeDate, today).eq(Recipe::getMealType, "LUNCH").eq(Recipe::getWindowId, 1L));
        Recipe todayDinnerW1 = recipeMapper.selectOne(Wrappers.<Recipe>lambdaQuery()
                .eq(Recipe::getRecipeDate, today).eq(Recipe::getMealType, "DINNER").eq(Recipe::getWindowId, 1L));
        Recipe pastLunch = recipeMapper.selectOne(Wrappers.<Recipe>lambdaQuery()
                .eq(Recipe::getRecipeDate, today.minusDays(2)).eq(Recipe::getMealType, "LUNCH").eq(Recipe::getWindowId, 1L));
        if (todayLunchW1 == null || todayDinnerW1 == null || pastLunch == null) return;

        LocalDateTime lunchAt = today.atTime(12, 25);
        String[] names = {"红烧肉", "清炒时蔬", "番茄炒蛋"};
        long[] dishIds = {1L, 2L, 3L};
        for (int i = 0; i < 3; i++) {
            createDemoRecord(code(today), todayLunchW1.getId(), dishIds[i], names[i], "LUNCH", today,
                    new BigDecimal("150.00"), lunchAt, lunchAt.plusHours(48), 1L, (long) (i + 1),
                    5L, "王秀兰", "IN_CABINET", 0, null);
        }
        createDemoRecord(code(today), todayDinnerW1.getId(), 3L, "番茄炒蛋", "DINNER", today,
                new BigDecimal("140.00"), LocalDateTime.now().minusMinutes(20), LocalDateTime.now().plusHours(48),
                1L, 4L, 5L, "王秀兰", "PENDING_SUPPLEMENT", 1, "临时加菜，餐后补录");
        LocalDateTime oldAt = LocalDateTime.now().minusHours(50);
        createDemoRecord(code(today.minusDays(2)), pastLunch.getId(), 1L, "红烧肉", "LUNCH", today.minusDays(2),
                new BigDecimal("160.00"), oldAt, oldAt.plusHours(48), 1L, 5L, 5L, "王秀兰",
                "IN_CABINET", 0, null);
    }

    private void createDemoRecord(String code, Long recipeId, Long dishId, String dishName, String mealType,
                                  LocalDate mealDate, BigDecimal weight, LocalDateTime sampleAt,
                                  LocalDateTime expireAt, Long cabinetId, Long slotId, Long userId,
                                  String userName, String status, int supplement, String reason) throws Exception {
        DiningWindow window = windowMapper.selectById(1L);
        List<String> lines = List.of(
                "留样码：" + code, "菜品：" + dishName + "  " + weight + "g",
                "窗口：" + (window == null ? "-" : window.getName()) + "  餐次：" + mealType,
                "留样人：" + userName + "  时间：" + sampleAt.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
        String url = fileStorage.save(WatermarkUtil.stamp(null, lines), code + "-sample.jpg");
        SampleRecord r = new SampleRecord();
        r.setSampleCode(code);
        r.setCanteenId(1L);
        r.setWindowId(1L);
        r.setRecipeId(recipeId);
        r.setDishId(dishId);
        r.setDishName(dishName);
        r.setMealType(mealType);
        r.setMealDate(mealDate);
        r.setWeightG(weight);
        r.setCabinetId(cabinetId);
        r.setSlotId(slotId);
        r.setSampleBy(userId);
        r.setSampleByName(userName);
        r.setSampleAt(sampleAt);
        r.setExpireAt(expireAt);
        r.setPhotoUrl(url);
        r.setPhotoWatermark(String.join(" | ", lines));
        r.setStatus(status);
        r.setIsSupplement(supplement);
        r.setSupplementReason(reason);
        r.setCreatedAt(sampleAt);
        r.setUpdatedAt(LocalDateTime.now());
        sampleMapper.insert(r);

        CabinetSlot slot = slotMapper.selectById(slotId);
        if (slot != null) {
            slot.setStatus("OCCUPIED");
            slot.setCurrentSampleCode(code);
            slotMapper.updateById(slot);
        }
    }

    private String code(LocalDate date) {
        return "SAM-" + date.format(DateTimeFormatter.BASIC_ISO_DATE) + "-"
                + UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase();
    }

    private void initTemperatures() {
        LocalDateTime now = LocalDateTime.now().withMinute(0).withSecond(0).withNano(0);
        for (long cabinetId : List.of(1L, 2L, 3L)) {
            for (int i = 48; i >= 0; i--) {
                LocalDateTime time = now.minusMinutes(30L * i);
                double temp = 4.2 + Math.sin(i / 4.0) * 0.7;
                if (cabinetId == 1L && i == 2) temp = 9.6;
                com.campus.sample.domain.dto.TelemetryRequest req = new com.campus.sample.domain.dto.TelemetryRequest();
                req.setCabinetId(cabinetId);
                req.setDeviceCode("CAB-0" + cabinetId + "-SENSOR");
                req.setTemperature(BigDecimal.valueOf(temp).setScale(1, java.math.RoundingMode.HALF_UP));
                req.setHumidity(BigDecimal.valueOf(52 + (i % 5)));
                req.setCollectedAt(time);
                telemetryService.ingest(req);
            }
        }
    }
}
