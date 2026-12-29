package com.campus.sample.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.campus.sample.common.BizException;
import com.campus.sample.common.SecurityUtils;
import com.campus.sample.compliance.HashChainService;
import com.campus.sample.config.SampleProperties;
import com.campus.sample.config.WatermarkUtil;
import com.campus.sample.domain.dto.SampleActionRequest;
import com.campus.sample.domain.dto.SampleCreateRequest;
import com.campus.sample.domain.entity.*;
import com.campus.sample.domain.vo.ExpectationVO;
import com.campus.sample.domain.vo.TraceVO;
import com.campus.sample.mapper.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class SampleService {
    private final SampleRecordMapper sampleMapper;
    private final CabinetSlotMapper slotMapper;
    private final SampleCabinetMapper cabinetMapper;
    private final DishMapper dishMapper;
    private final DiningWindowMapper windowMapper;
    private final IngredientMapper ingredientMapper;
    private final DishIngredientMapper dishIngredientMapper;
    private final SupplierMapper supplierMapper;
    private final TemperatureReadingMapper temperatureMapper;
    private final SampleAuditLogMapper auditLogMapper;
    private final FileStorageService fileStorage;
    private final SampleProperties properties;
    private final HashChainService hashChain;
    private final AlertService alertService;
    private final ExpectationService expectationService;

    @Transactional
    public SampleRecord create(SampleCreateRequest req) {
        var user = SecurityUtils.currentUser().getUser();
        SecurityUtils.requireAnyRole("ADMIN", "MANAGER", "SAFETY", "SAMPLER");
        Dish dish = dishMapper.selectById(req.getDishId());
        if (dish == null) throw new BizException(404, "菜品不存在");
        SampleCabinet cabinet = cabinetMapper.selectById(req.getCabinetId());
        if (cabinet == null) throw new BizException(404, "留样柜不存在");
        SecurityUtils.requireScope(cabinet.getCanteenId());
        if (req.getWeightG().compareTo(properties.getMinWeightG()) < 0) {
            alertService.createIfAbsent("LOW_WEIGHT", "WARN", cabinet.getCanteenId(), req.getCabinetId(), null,
                    "留样量不足被拦截", "请求留样量 " + req.getWeightG() + "g 低于法定最低 "
                            + properties.getMinWeightG() + "g，操作人：" + user.getRealName());
            throw new BizException(400, "留样量 " + req.getWeightG() + "g 低于法定最低 "
                    + properties.getMinWeightG() + "g，系统已拦截并记录告警");
        }
        CabinetSlot slot = slotMapper.selectById(req.getSlotId());
        if (slot == null || slot.getCabinetId().longValue() != req.getCabinetId().longValue()) {
            throw new BizException(400, "所选格位不属于该留样柜");
        }
        if (!"EMPTY".equals(slot.getStatus())) throw new BizException(409, "格位 " + slot.getCode() + " 已被占用");

        LocalDate mealDate = req.getMealDate() == null ? LocalDate.now() : req.getMealDate();
        Long canteenId = cabinet.getCanteenId();
        List<ExpectationVO> expectations = expectationService.list(mealDate, req.getMealType(), canteenId);
        ExpectationVO expected = expectations.stream()
                .filter(e -> e.getDishId().equals(req.getDishId()))
                .findFirst().orElse(null);
        if (expected == null) {
            throw new BizException(400, "该菜品不在 " + mealDate + " " + req.getMealType() + " 的应留清单中");
        }
        if (Integer.valueOf(1).equals(req.getIsSupplement())
                && (req.getSupplementReason() == null || req.getSupplementReason().isBlank())) {
            throw new BizException(400, "补录留样必须填写原因");
        }

        LocalDateTime now = LocalDateTime.now();
        String code = "SAM-" + mealDate.format(DateTimeFormatter.BASIC_ISO_DATE) + "-"
                + UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase();
        DiningWindow window = windowMapper.selectById(expected.getWindowId());
        List<String> watermarkLines = List.of(
                "留样码：" + code,
                "菜品：" + dish.getName() + "  " + req.getWeightG() + "g",
                "窗口：" + (window == null ? "-" : window.getName()) + "  餐次：" + req.getMealType(),
                "留样人：" + user.getRealName() + "  时间：" + now.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))
        );
        byte[] stamped;
        try {
            stamped = WatermarkUtil.stamp(req.getPhotoBase64(), watermarkLines);
        } catch (Exception e) {
            throw new BizException(500, "生成留样水印照片失败");
        }
        String photoUrl = fileStorage.save(stamped, code + "-sample.jpg");

        SampleRecord record = new SampleRecord();
        record.setSampleCode(code);
        record.setCanteenId(canteenId);
        record.setWindowId(expected.getWindowId());
        record.setRecipeId(expected.getRecipeId());
        record.setDishId(dish.getId());
        record.setDishName(dish.getName());
        record.setMealType(req.getMealType());
        record.setMealDate(mealDate);
        record.setWeightG(req.getWeightG());
        record.setCabinetId(cabinet.getId());
        record.setSlotId(slot.getId());
        record.setSampleBy(user.getId());
        record.setSampleByName(user.getRealName());
        record.setSampleAt(now);
        record.setExpireAt(now.plusHours(properties.getKeepHours()));
        record.setPhotoUrl(photoUrl);
        record.setPhotoWatermark(String.join(" | ", watermarkLines));
        record.setStatus(Integer.valueOf(1).equals(req.getIsSupplement()) ? "PENDING_SUPPLEMENT" : "IN_CABINET");
        record.setIsSupplement(Integer.valueOf(1).equals(req.getIsSupplement()) ? 1 : 0);
        record.setSupplementReason(req.getSupplementReason());
        record.setRemark(req.getRemark());
        record.setCreatedAt(now);
        record.setUpdatedAt(now);
        sampleMapper.insert(record);

        slot.setStatus("OCCUPIED");
        slot.setCurrentSampleCode(code);
        slotMapper.updateById(slot);

        hashChain.record("SAMPLE_CREATE", code,
                "dish=" + dish.getName() + ";weight=" + req.getWeightG() + ";slot=" + slot.getCode()
                        + ";supplement=" + record.getIsSupplement());
        if (Integer.valueOf(1).equals(req.getIsSupplement())) {
            alertService.createIfAbsent("SUPPLEMENT_PENDING", "INFO", canteenId, cabinet.getId(), code,
                    "补录留样待审批", "留样码 " + code + "（" + dish.getName() + "）由 "
                            + user.getRealName() + " 补录，原因：" + req.getSupplementReason());
        }
        return record;
    }

    @Transactional
    public SampleRecord approve(String code, SampleActionRequest req) {
        SecurityUtils.requireAnyRole("ADMIN", "MANAGER", "SAFETY");
        SampleRecord record = findByCode(code);
        if (!"PENDING_SUPPLEMENT".equals(record.getStatus())) {
            throw new BizException(400, "该留样记录不在待审批状态");
        }
        var user = SecurityUtils.currentUser().getUser();
        record.setApprovedBy(user.getId());
        record.setApprovedByName(user.getRealName());
        record.setApprovedAt(LocalDateTime.now());
        if (Boolean.TRUE.equals(req.getApproved())) {
            record.setStatus("IN_CABINET");
            record.setRemark(req.getNote());
        } else {
            record.setStatus("REJECTED");
            record.setSupplementReason((record.getSupplementReason() == null ? "" : record.getSupplementReason())
                    + " | 驳回意见：" + req.getNote());
            releaseSlot(record.getSlotId());
        }
        record.setUpdatedAt(LocalDateTime.now());
        sampleMapper.updateById(record);
        hashChain.record("SUPPLEMENT_APPROVE", code,
                "approved=" + Boolean.TRUE.equals(req.getApproved()) + ";operator=" + user.getRealName());
        return record;
    }

    @Transactional
    public SampleRecord destroy(String code, SampleActionRequest req) {
        var user = SecurityUtils.currentUser().getUser();
        SecurityUtils.requireAnyRole("ADMIN", "MANAGER", "SAFETY", "SAMPLER");
        SampleRecord record = findByCode(code);
        if ("DESTROYED".equals(record.getStatus()) || "REJECTED".equals(record.getStatus())) {
            throw new BizException(400, "该记录不可执行销毁");
        }
        LocalDateTime now = LocalDateTime.now();
        if (now.isBefore(record.getExpireAt())) {
            throw new BizException(400, "保存期未满 " + properties.getKeepHours()
                    + " 小时，禁止销毁；应销毁时间：" + record.getExpireAt());
        }
        if (user.getRealName().equals(record.getSampleByName())) {
            throw new BizException(403, "双人复核要求：销毁确认人不得与留样人相同");
        }
        byte[] stamped;
        try {
            stamped = WatermarkUtil.stamp(req.getPhotoBase64(), List.of(
                    "销毁凭证：" + code,
                    "菜品：" + record.getDishName(),
                    "确认人：" + user.getRealName() + "  留样人：" + record.getSampleByName(),
                    "销毁时间：" + now.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))));
        } catch (Exception e) {
            throw new BizException(500, "生成销毁水印照片失败");
        }
        String url = fileStorage.save(stamped, code + "-destroy.jpg");
        record.setStatus("DESTROYED");
        record.setDestroyBy(user.getId());
        record.setDestroyByName(user.getRealName());
        record.setDestroyAt(now);
        record.setDestroyPhotoUrl(url);
        record.setUpdatedAt(now);
        sampleMapper.updateById(record);
        releaseSlot(record.getSlotId());
        hashChain.record("SAMPLE_DESTROY", code,
                "operator=" + user.getRealName() + ";sampler=" + record.getSampleByName() + ";destroyAt=" + now);
        return record;
    }

    private void releaseSlot(Long slotId) {
        // MyBatis-Plus updateById 默认跳过 null 字段，必须用 LambdaUpdateWrapper 显式写 NULL
        slotMapper.update(null, com.baomidou.mybatisplus.core.toolkit.Wrappers.<CabinetSlot>lambdaUpdate()
                .eq(CabinetSlot::getId, slotId)
                .set(CabinetSlot::getStatus, "EMPTY")
                .set(CabinetSlot::getCurrentSampleCode, null));
    }

    public SampleRecord findByCode(String code) {
        SampleRecord record = sampleMapper.selectOne(Wrappers.<SampleRecord>lambdaQuery()
                .eq(SampleRecord::getSampleCode, code));
        if (record == null) throw new BizException(404, "留样记录不存在");
        SecurityUtils.requireScope(record.getCanteenId());
        return record;
    }

    /** 系统任务按留样码读取（跳过餐厅范围校验） */
    public SampleRecord findByCodeInternal(String code) {
        return SecurityUtils.callAsSystem(() -> findByCode(code));
    }

    public List<SampleRecord> list(LocalDate date, String mealType, String status, String keyword) {
        Long scope = SecurityUtils.scopeCanteenId();
        var q = Wrappers.<SampleRecord>lambdaQuery()
                .eq(scope != null, SampleRecord::getCanteenId, scope)
                .orderByDesc(SampleRecord::getSampleAt);
        if (date != null) q.eq(SampleRecord::getMealDate, date);
        if (mealType != null && !mealType.isBlank()) q.eq(SampleRecord::getMealType, mealType);
        if (status != null && !status.isBlank()) q.eq(SampleRecord::getStatus, status);
        if (keyword != null && !keyword.isBlank()) {
            q.and(w -> w.like(SampleRecord::getDishName, keyword)
                    .or().like(SampleRecord::getSampleCode, keyword));
        }
        return sampleMapper.selectList(q.last("LIMIT 500"));
    }

    public TraceVO trace(String code) {
        SampleRecord record = findByCode(code);
        TraceVO vo = new TraceVO();
        vo.setSample(record);
        vo.setDish(dishMapper.selectById(record.getDishId()));
        vo.setCabinet(cabinetMapper.selectById(record.getCabinetId()));
        vo.setSlot(slotMapper.selectById(record.getSlotId()));

        List<DishIngredient> relations = dishIngredientMapper.selectList(Wrappers.<DishIngredient>lambdaQuery()
                .eq(DishIngredient::getDishId, record.getDishId()));
        Map<Long, Supplier> supplierMap = supplierMapper.selectList(Wrappers.emptyWrapper()).stream()
                .collect(Collectors.toMap(Supplier::getId, s -> s));
        List<Map<String, Object>> ingredients = new ArrayList<>();
        for (DishIngredient rel : relations) {
            Ingredient ing = ingredientMapper.selectById(rel.getIngredientId());
            if (ing == null) continue;
            Supplier sup = supplierMap.get(ing.getSupplierId());
            Map<String, Object> item = new HashMap<>();
            item.put("ingredientName", ing.getName());
            item.put("supplierName", sup == null ? "-" : sup.getName());
            item.put("licenseNo", sup == null ? "-" : sup.getLicenseNo());
            ingredients.add(item);
        }
        vo.setIngredients(ingredients);

        LocalDateTime from = record.getSampleAt().minusHours(2);
        LocalDateTime to = record.getSampleAt().plusHours(2);
        vo.setTemperatures(temperatureMapper.selectList(Wrappers.<TemperatureReading>lambdaQuery()
                .eq(TemperatureReading::getCabinetId, record.getCabinetId())
                .between(TemperatureReading::getCollectedAt, from, to)
                .orderByAsc(TemperatureReading::getCollectedAt).last("LIMIT 60")));
        if (SecurityUtils.isGlobalScope()) {
            vo.setAuditVisible(true);
            List<SampleAuditLog> logs = auditLogMapper.selectList(Wrappers.<SampleAuditLog>lambdaQuery()
                    .eq(SampleAuditLog::getEntityCode, code).orderByAsc(SampleAuditLog::getId));
            vo.setAuditLogs(logs);
            var verification = hashChain.verify();
            vo.setHashValid(Boolean.TRUE.equals(verification.get("valid")));
            vo.setAuditTotal((Integer) verification.get("total"));
        } else {
            // 餐厅角色仅可见本餐厅留样链路的业务数据，全链存证审计由管理员/监管查看
            vo.setAuditVisible(false);
            vo.setAuditLogs(List.of());
        }
        return vo;
    }
}
