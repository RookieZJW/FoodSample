package com.campus.sample.controller;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.campus.sample.common.BizException;
import com.campus.sample.common.Result;
import com.campus.sample.common.SecurityUtils;
import com.campus.sample.domain.entity.*;
import com.campus.sample.mapper.*;
import com.campus.sample.service.MasterDataService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/meta")
@RequiredArgsConstructor
public class MasterDataController {
    private final CanteenMapper canteenMapper;
    private final DiningWindowMapper windowMapper;
    private final SampleCabinetMapper cabinetMapper;
    private final CabinetSlotMapper slotMapper;
    private final DishMapper dishMapper;
    private final SupplierMapper supplierMapper;
    private final IngredientMapper ingredientMapper;
    private final ComplianceRuleMapper ruleMapper;
    private final SysUserMapper userMapper;
    private final MasterDataService masterDataService;

    @GetMapping("/canteens")
    public Result<List<Canteen>> canteens() {
        Long scope = SecurityUtils.scopeCanteenId();
        return Result.ok(canteenMapper.selectList(Wrappers.<Canteen>lambdaQuery()
                .eq(scope != null, Canteen::getId, scope)));
    }

    @GetMapping("/windows")
    public Result<List<DiningWindow>> windows() {
        Long scope = SecurityUtils.scopeCanteenId();
        return Result.ok(windowMapper.selectList(Wrappers.<DiningWindow>lambdaQuery()
                .eq(scope != null, DiningWindow::getCanteenId, scope)));
    }

    @GetMapping("/cabinets")
    public Result<List<SampleCabinet>> cabinets() {
        Long scope = SecurityUtils.scopeCanteenId();
        return Result.ok(cabinetMapper.selectList(Wrappers.<SampleCabinet>lambdaQuery()
                .eq(scope != null, SampleCabinet::getCanteenId, scope)));
    }

    @GetMapping("/slots")
    public Result<List<CabinetSlot>> slots() {
        Long scope = SecurityUtils.scopeCanteenId();
        if (scope == null) return Result.ok(slotMapper.selectList(Wrappers.emptyWrapper()));
        List<Long> cabIds = cabinetMapper.selectList(Wrappers.<SampleCabinet>lambdaQuery()
                .eq(SampleCabinet::getCanteenId, scope)).stream().map(SampleCabinet::getId).toList();
        if (cabIds.isEmpty()) return Result.ok(List.of());
        return Result.ok(slotMapper.selectList(Wrappers.<CabinetSlot>lambdaQuery()
                .in(CabinetSlot::getCabinetId, cabIds)));
    }

    @GetMapping("/dishes")
    public Result<List<Dish>> dishes() { return Result.ok(dishMapper.selectList(Wrappers.emptyWrapper())); }

    /**
     * 供应商与食材属于全菜品库共享档案（菜品库、固定菜品池、排餐均由所有餐厅共用），
     * 因此仅系统管理员与监管只读可见，餐厅角色不展示，避免跨门店信息暴露。
     */
    @GetMapping("/suppliers")
    public Result<List<Supplier>> suppliers() {
        requireSupplyChainView();
        return Result.ok(supplierMapper.selectList(Wrappers.emptyWrapper()));
    }

    @GetMapping("/ingredients")
    public Result<List<Ingredient>> ingredients() {
        requireSupplyChainView();
        return Result.ok(ingredientMapper.selectList(Wrappers.emptyWrapper()));
    }

    private static void requireSupplyChainView() {
        if (!SecurityUtils.isGlobalScope()) {
            throw new BizException(403, "无权查看供应商与食材档案");
        }
    }

    @GetMapping("/rules")
    public Result<List<ComplianceRule>> rules() { return Result.ok(ruleMapper.selectList(Wrappers.emptyWrapper())); }

    // ------------------------------------------------------------------ 写操作

    @PostMapping("/{resource}")
    public Result<Object> create(@PathVariable String resource, @RequestBody Map<String, Object> body) {
        return Result.ok(masterDataService.save(resource, null, body));
    }

    @PutMapping("/{resource}/{id}")
    public Result<Object> update(@PathVariable String resource, @PathVariable Long id,
                                 @RequestBody Map<String, Object> body) {
        return Result.ok(masterDataService.save(resource, id, body));
    }

    @DeleteMapping("/{resource}/{id}")
    public Result<Void> delete(@PathVariable String resource, @PathVariable Long id) {
        masterDataService.delete(resource, id);
        return Result.ok();
    }

    @PatchMapping("/{resource}/{id}/status")
    public Result<Object> toggleStatus(@PathVariable String resource, @PathVariable Long id,
                                       @RequestBody Map<String, Object> body) {
        return Result.ok(masterDataService.toggleStatus(resource, id, String.valueOf(body.get("status"))));
    }

    @PostMapping("/slots/generate")
    public Result<List<CabinetSlot>> generateSlots(@RequestBody Map<String, Object> body) {
        Long cabinetId = body.get("cabinetId") instanceof Number n ? n.longValue()
                : Long.valueOf(String.valueOf(body.get("cabinetId")));
        String prefix = String.valueOf(body.getOrDefault("prefix", ""));
        Integer count = body.get("count") instanceof Number n ? n.intValue() : Integer.valueOf(String.valueOf(body.get("count")));
        Integer startNo = body.get("startNo") instanceof Number n ? n.intValue()
                : (body.get("startNo") == null ? 1 : Integer.valueOf(String.valueOf(body.get("startNo"))));
        return Result.ok(masterDataService.generateSlots(cabinetId, prefix, count, startNo));
    }

    // ------------------------------------------------------------------ 权限矩阵与人员

    @GetMapping("/permissions")
    public Result<Map<String, Object>> permissions() {
        Map<String, Object> matrix = new java.util.LinkedHashMap<>();
        matrix.put("ADMIN", perm("系统管理员", "全局范围：全部餐厅业务、系统配置（人员角色、合规规则）与存证审计",
                true, true, true, true, true, true, true, true));
        matrix.put("MANAGER", perm("餐厅经理", "仅本餐厅：菜谱与固定菜品池、本餐厅窗口/专柜/格位/菜品档案、留样登记、补录审批、双人销毁与告警处置；不含人员与规则",
                true, true, false, true, true, true, true, false));
        matrix.put("SAFETY", perm("食品安全员", "仅本餐厅：现场登记、补录审批、双人销毁与告警处置；菜谱与档案只读",
                false, false, false, true, true, true, true, false));
        matrix.put("SAMPLER", perm("留样员", "仅本餐厅：现场留样登记、补录申请与双人销毁；档案只读，不参与审批与告警处置",
                false, false, false, true, false, true, false, false));
        matrix.put("INSPECTOR", perm("监管只读", "全局只读：看板、留样、温控、追溯、档案、存证审计与导出台账，不可写",
                false, false, false, false, false, false, false, true));
        return Result.ok(matrix);
    }

    private Map<String, Object> perm(String label, String desc, boolean recipeEdit, boolean masterEdit,
                                     boolean systemAdmin, boolean sampleCreate, boolean sampleApprove,
                                     boolean sampleDestroy, boolean alertHandle, boolean reportExport) {
        Map<String, Object> m = new java.util.LinkedHashMap<>();
        m.put("label", label);
        m.put("description", desc);
        m.put("RECIPE_EDIT", recipeEdit);
        m.put("MASTER_EDIT", masterEdit);
        m.put("SYSTEM_ADMIN", systemAdmin);
        m.put("SAMPLE_CREATE", sampleCreate);
        m.put("SAMPLE_APPROVE", sampleApprove);
        m.put("SAMPLE_DESTROY", sampleDestroy);
        m.put("ALERT_HANDLE", alertHandle);
        m.put("REPORT_EXPORT", reportExport);
        return m;
    }

    @GetMapping("/users")
    public Result<List<Map<String, Object>>> users() {
        Long scope = SecurityUtils.scopeCanteenId();
        var list = userMapper.selectList(Wrappers.<SysUser>lambdaQuery()
                .eq(scope != null, SysUser::getCanteenId, scope)).stream().map(u -> {
            Map<String, Object> m = new java.util.LinkedHashMap<>();
            m.put("id", u.getId());
            m.put("username", u.getUsername());
            m.put("realName", u.getRealName());
            m.put("roleCode", u.getRoleCode());
            m.put("canteenId", u.getCanteenId());
            m.put("phone", u.getPhone());
            m.put("status", u.getStatus());
            return m;
        }).toList();
        return Result.ok(list);
    }
}
