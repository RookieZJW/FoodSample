package com.campus.sample.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.campus.sample.common.BizException;
import com.campus.sample.common.SecurityUtils;
import com.campus.sample.compliance.HashChainService;
import com.campus.sample.domain.entity.*;
import com.campus.sample.mapper.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 基础档案维护服务：统一处理增删改查、启停、引用完整性拦截与审计留痕。
 * 权限口径（与前端 ROLE_MATRIX 严格一致）：
 * - 业务档案（餐厅/窗口/专柜/格位/菜品/供应商/食材）：ADMIN、MANAGER
 * - 系统配置（合规规则/人员角色）：仅 ADMIN
 * - 其余角色只读
 */
@Service
@RequiredArgsConstructor
public class MasterDataService {
    private final CanteenMapper canteenMapper;
    private final DiningWindowMapper windowMapper;
    private final SampleCabinetMapper cabinetMapper;
    private final CabinetSlotMapper slotMapper;
    private final DishMapper dishMapper;
    private final SupplierMapper supplierMapper;
    private final IngredientMapper ingredientMapper;
    private final DishIngredientMapper dishIngredientMapper;
    private final ComplianceRuleMapper ruleMapper;
    private final SysUserMapper userMapper;
    private final SampleRecordMapper sampleMapper;
    private final RecipeMapper recipeMapper;
    private final RecipeItemMapper recipeItemMapper;
    private final WindowDishMapper windowDishMapper;
    private final TemperatureReadingMapper temperatureMapper;
    private final AlertRecordMapper alertMapper;
    private final HashChainService hashChainService;
    private final PasswordEncoder passwordEncoder;

    private static final Set<String> VALID_ROLES = Set.of("ADMIN", "MANAGER", "SAFETY", "SAMPLER", "INSPECTOR");

    // ------------------------------------------------------------------ 权限与审计

    private void requirePermission(boolean systemLevel, String label) {
        String role = SecurityUtils.currentUser().getUser().getRoleCode();
        if (systemLevel) {
            if (!"ADMIN".equals(role)) throw new BizException(403, "无权维护" + label + "：仅系统管理员可操作");
        } else {
            if (!"ADMIN".equals(role) && !"MANAGER".equals(role)) {
                throw new BizException(403, "无权维护" + label + "：仅系统管理员或餐厅经理可操作");
            }
        }
    }

    private void audit(String action, String resource, String code, String detail) {
        hashChainService.record("MASTER_" + action, resource + ":" + code, detail);
    }

    // ------------------------------------------------------------------ 参数工具

    private static String str(Map<String, Object> b, String key) {
        Object v = b.get(key);
        return v == null ? null : String.valueOf(v).trim();
    }

    private static String reqStr(Map<String, Object> b, String key) {
        String s = str(b, key);
        if (s == null || s.isEmpty()) throw new BizException(400, key + " 不能为空");
        return s;
    }

    private static Long lng(Map<String, Object> b, String key) {
        Object v = b.get(key);
        if (v == null || String.valueOf(v).isBlank()) return null;
        if (v instanceof Number n) return n.longValue();
        return Long.valueOf(String.valueOf(v).trim());
    }

    private static Long reqLng(Map<String, Object> b, String key) {
        Long v = lng(b, key);
        if (v == null) throw new BizException(400, key + " 不能为空");
        return v;
    }

    private static Integer integer(Map<String, Object> b, String key, int def) {
        Object v = b.get(key);
        if (v == null || String.valueOf(v).isBlank()) return def;
        if (v instanceof Number n) return n.intValue();
        return Integer.valueOf(String.valueOf(v).trim());
    }

    private static BigDecimal decimal(Map<String, Object> b, String key, String def) {
        Object v = b.get(key);
        if (v == null || String.valueOf(v).isBlank()) return new BigDecimal(def);
        return new BigDecimal(String.valueOf(v).trim());
    }

    private static boolean bool(Map<String, Object> b, String key, boolean def) {
        Object v = b.get(key);
        if (v == null) return def;
        if (v instanceof Boolean bo) return bo;
        return "1".equals(String.valueOf(v)) || "true".equalsIgnoreCase(String.valueOf(v));
    }

    private static void checkStatus(String status) {
        if (!"ACTIVE".equals(status) && !"DISABLED".equals(status)) {
            throw new BizException(400, "状态仅支持 ACTIVE 或 DISABLED");
        }
    }

    private static void requireExists(boolean exists, String label) {
        if (!exists) throw new BizException(404, label + "不存在或已被删除");
    }

    private static void blockIf(long count, String message) {
        if (count > 0) throw new BizException(409, message);
    }

    // ------------------------------------------------------------------ 新增 / 修改

    @Transactional
    public Object save(String resource, Long id, Map<String, Object> body) {
        return switch (resource) {
            case "canteens" -> saveCanteen(id, body);
            case "windows" -> saveWindow(id, body);
            case "cabinets" -> saveCabinet(id, body);
            case "slots" -> saveSlot(id, body);
            case "dishes" -> saveDish(id, body);
            case "suppliers" -> saveSupplier(id, body);
            case "ingredients" -> saveIngredient(id, body);
            case "rules" -> saveRule(id, body);
            case "users" -> saveUser(id, body);
            default -> throw new BizException(400, "未知档案类型：" + resource);
        };
    }

    private Canteen saveCanteen(Long id, Map<String, Object> b) {
        // 餐厅是各门店的上级组织，仅系统管理员可新增/修改，经理只能维护本餐厅内部资源
        SecurityUtils.requireAnyRole("ADMIN");
        String code = reqStr(b, "code"), name = reqStr(b, "name");
        String status = str(b, "status");
        if (status == null) status = "ACTIVE";
        checkStatus(status);
        String address = str(b, "address");
        var q = Wrappers.<Canteen>lambdaQuery().eq(Canteen::getCode, code);
        if (id != null) q.ne(Canteen::getId, id);
        blockIf(canteenMapper.selectCount(q), "餐厅编码 " + code + " 已存在");
        Canteen e = id == null ? new Canteen() : canteenMapper.selectById(id);
        requireExists(e != null, "餐厅档案");
        e.setCode(code); e.setName(name); e.setAddress(address); e.setStatus(status);
        if (id == null) canteenMapper.insert(e); else canteenMapper.updateById(e);
        audit(id == null ? "CREATE" : "UPDATE", "canteen", code, name + " / " + status);
        return e;
    }

    private DiningWindow saveWindow(Long id, Map<String, Object> b) {
        requirePermission(false, "窗口档案");
        Long canteenId = reqLng(b, "canteenId");
        requireExists(canteenMapper.selectById(canteenId) != null, "所属餐厅");
        SecurityUtils.requireScope(canteenId);
        String code = reqStr(b, "code"), name = reqStr(b, "name");
        String status = str(b, "status");
        if (status == null) status = "ACTIVE";
        checkStatus(status);
        DiningWindow e = id == null ? new DiningWindow() : windowMapper.selectById(id);
        requireExists(e != null, "窗口档案");
        if (id != null) SecurityUtils.requireScope(e.getCanteenId());
        var q = Wrappers.<DiningWindow>lambdaQuery().eq(DiningWindow::getCanteenId, canteenId)
                .eq(DiningWindow::getCode, code);
        if (id != null) q.ne(DiningWindow::getId, id);
        blockIf(windowMapper.selectCount(q), "同一餐厅下窗口编码 " + code + " 已存在");
        e.setCanteenId(canteenId); e.setCode(code); e.setName(name); e.setStatus(status);
        if (id == null) windowMapper.insert(e); else windowMapper.updateById(e);
        audit(id == null ? "CREATE" : "UPDATE", "window", code, name + " / " + status);
        return e;
    }

    private SampleCabinet saveCabinet(Long id, Map<String, Object> b) {
        requirePermission(false, "留样专柜");
        Long canteenId = reqLng(b, "canteenId");
        requireExists(canteenMapper.selectById(canteenId) != null, "所属餐厅");
        SecurityUtils.requireScope(canteenId);
        String code = reqStr(b, "code"), name = reqStr(b, "name"), location = str(b, "location");
        BigDecimal minTemp = decimal(b, "minTemp", "0.00"), maxTemp = decimal(b, "maxTemp", "8.00");
        if (minTemp.compareTo(maxTemp) >= 0) throw new BizException(400, "温度下限必须小于上限");
        String status = str(b, "status");
        if (status == null) status = "ACTIVE";
        checkStatus(status);
        var q = Wrappers.<SampleCabinet>lambdaQuery().eq(SampleCabinet::getCode, code);
        if (id != null) q.ne(SampleCabinet::getId, id);
        blockIf(cabinetMapper.selectCount(q), "专柜编码 " + code + " 已存在");
        SampleCabinet e = id == null ? new SampleCabinet() : cabinetMapper.selectById(id);
        requireExists(e != null, "留样专柜");
        if (id != null) SecurityUtils.requireScope(e.getCanteenId());
        e.setCanteenId(canteenId); e.setCode(code); e.setName(name); e.setLocation(location);
        e.setMinTemp(minTemp); e.setMaxTemp(maxTemp); e.setStatus(status);
        if (id == null) cabinetMapper.insert(e); else cabinetMapper.updateById(e);
        audit(id == null ? "CREATE" : "UPDATE", "cabinet", code, name + " / " + minTemp + "~" + maxTemp + "℃");
        return e;
    }

    private CabinetSlot saveSlot(Long id, Map<String, Object> b) {
        requirePermission(false, "专柜格位");
        Long cabinetId = reqLng(b, "cabinetId");
        SampleCabinet targetCabinet = cabinetMapper.selectById(cabinetId);
        requireExists(targetCabinet != null, "所属留样专柜");
        SecurityUtils.requireScope(targetCabinet.getCanteenId());
        String code = reqStr(b, "code");
        CabinetSlot e = id == null ? new CabinetSlot() : slotMapper.selectById(id);
        requireExists(e != null, "专柜格位");
        if (id != null) {
            // 修改格位时同时校验原所属专柜也在当前用户的数据范围内
            SampleCabinet origin = cabinetMapper.selectById(e.getCabinetId());
            requireExists(origin != null, "原所属留样专柜");
            SecurityUtils.requireScope(origin.getCanteenId());
        }
        var q = Wrappers.<CabinetSlot>lambdaQuery().eq(CabinetSlot::getCabinetId, cabinetId)
                .eq(CabinetSlot::getCode, code);
        if (id != null) q.ne(CabinetSlot::getId, id);
        blockIf(slotMapper.selectCount(q), "该专柜下格位 " + code + " 已存在");
        if (id == null) {
            e.setCabinetId(cabinetId);
            e.setCode(code);
            e.setStatus("EMPTY");
            e.setCurrentSampleCode(null);
            slotMapper.insert(e);
        } else {
            // 已占用格位禁止改码，避免与留样码脱钩
            if ("OCCUPIED".equals(e.getStatus()) || e.getCurrentSampleCode() != null) {
                throw new BizException(409, "格位当前存放留样 " + e.getCurrentSampleCode() + "，不能修改编号");
            }
            e.setCode(code);
            slotMapper.updateById(e);
        }
        audit(id == null ? "CREATE" : "UPDATE", "slot", code, "cabinetId=" + cabinetId);
        return e;
    }

    private Dish saveDish(Long id, Map<String, Object> b) {
        requirePermission(false, "菜品档案");
        String code = reqStr(b, "code"), name = reqStr(b, "name"), category = reqStr(b, "category");
        String status = str(b, "status");
        if (status == null) status = "ACTIVE";
        checkStatus(status);
        var q = Wrappers.<Dish>lambdaQuery().eq(Dish::getCode, code);
        if (id != null) q.ne(Dish::getId, id);
        blockIf(dishMapper.selectCount(q), "菜品编码 " + code + " 已存在");
        Dish e = id == null ? new Dish() : dishMapper.selectById(id);
        requireExists(e != null, "菜品档案");
        e.setCode(code); e.setName(name); e.setCategory(category);
        e.setIsHighRisk(bool(b, "isHighRisk", false) ? 1 : 0);
        e.setMustSample(bool(b, "mustSample", true) ? 1 : 0);
        e.setStatus(status);
        if (id == null) dishMapper.insert(e); else dishMapper.updateById(e);
        audit(id == null ? "CREATE" : "UPDATE", "dish", code, name + " / " + category + " / " + status);
        return e;
    }

    private Supplier saveSupplier(Long id, Map<String, Object> b) {
        requirePermission(false, "供应商档案");
        String code = reqStr(b, "code"), name = reqStr(b, "name");
        String status = str(b, "status");
        if (status == null) status = "ACTIVE";
        checkStatus(status);
        var q = Wrappers.<Supplier>lambdaQuery().eq(Supplier::getCode, code);
        if (id != null) q.ne(Supplier::getId, id);
        blockIf(supplierMapper.selectCount(q), "供应商编码 " + code + " 已存在");
        Supplier e = id == null ? new Supplier() : supplierMapper.selectById(id);
        requireExists(e != null, "供应商档案");
        e.setCode(code); e.setName(name); e.setContact(str(b, "contact"));
        e.setPhone(str(b, "phone")); e.setLicenseNo(str(b, "licenseNo")); e.setStatus(status);
        if (id == null) supplierMapper.insert(e); else supplierMapper.updateById(e);
        audit(id == null ? "CREATE" : "UPDATE", "supplier", code, name + " / " + status);
        return e;
    }

    private Ingredient saveIngredient(Long id, Map<String, Object> b) {
        requirePermission(false, "食材档案");
        Long supplierId = reqLng(b, "supplierId");
        requireExists(supplierMapper.selectById(supplierId) != null, "所属供应商");
        String code = reqStr(b, "code"), name = reqStr(b, "name");
        String status = str(b, "status");
        if (status == null) status = "ACTIVE";
        checkStatus(status);
        var q = Wrappers.<Ingredient>lambdaQuery().eq(Ingredient::getCode, code);
        if (id != null) q.ne(Ingredient::getId, id);
        blockIf(ingredientMapper.selectCount(q), "食材编码 " + code + " 已存在");
        Ingredient e = id == null ? new Ingredient() : ingredientMapper.selectById(id);
        requireExists(e != null, "食材档案");
        e.setCode(code); e.setName(name); e.setSupplierId(supplierId); e.setStatus(status);
        if (id == null) ingredientMapper.insert(e); else ingredientMapper.updateById(e);
        audit(id == null ? "CREATE" : "UPDATE", "ingredient", code, name + " / supplierId=" + supplierId);
        return e;
    }

    private ComplianceRule saveRule(Long id, Map<String, Object> b) {
        requirePermission(true, "合规规则");
        String code = reqStr(b, "ruleCode"), name = reqStr(b, "ruleName"), value = reqStr(b, "ruleValue");
        String desc = str(b, "description");
        var q = Wrappers.<ComplianceRule>lambdaQuery().eq(ComplianceRule::getRuleCode, code);
        if (id != null) q.ne(ComplianceRule::getId, id);
        blockIf(ruleMapper.selectCount(q), "规则编码 " + code + " 已存在");
        ComplianceRule e = id == null ? new ComplianceRule() : ruleMapper.selectById(id);
        requireExists(e != null, "合规规则");
        e.setRuleCode(code); e.setRuleName(name); e.setRuleValue(value);
        e.setDescription(desc); e.setEnabled(bool(b, "enabled", true) ? 1 : 0);
        if (id == null) ruleMapper.insert(e); else ruleMapper.updateById(e);
        audit(id == null ? "CREATE" : "UPDATE", "rule", code, name + " = " + value);
        return e;
    }

    private SysUser saveUser(Long id, Map<String, Object> b) {
        requirePermission(true, "人员与角色");
        String username = reqStr(b, "username"), realName = reqStr(b, "realName");
        String roleCode = reqStr(b, "roleCode"), phone = str(b, "phone");
        String status = str(b, "status");
        if (status == null) status = "ACTIVE";
        checkStatus(status);
        if (!VALID_ROLES.contains(roleCode)) throw new BizException(400, "角色代码不合法：" + roleCode);
        var q = Wrappers.<SysUser>lambdaQuery().eq(SysUser::getUsername, username);
        if (id != null) q.ne(SysUser::getId, id);
        blockIf(userMapper.selectCount(q), "账号 " + username + " 已存在");
        SysUser e = id == null ? new SysUser() : userMapper.selectById(id);
        requireExists(e != null, "人员档案");
        String pwd = str(b, "password");
        if (id == null && (pwd == null || pwd.isEmpty())) throw new BizException(400, "新增人员必须设置初始密码");
        if (pwd != null && !pwd.isEmpty()) {
            if (pwd.length() < 6) throw new BizException(400, "密码长度不能少于 6 位");
            e.setPassword(passwordEncoder.encode(pwd));
        }
        Long canteenId = lng(b, "canteenId");
        String nextStatus = status;
        validateUserQuota(roleCode, canteenId, nextStatus, id);
        if (id != null) {
            // 人员被调离原餐厅或停用/改角色时，原餐厅可能跌破留样员下限（每店至少 2 名启用留样员）
            SysUser origin = userMapper.selectById(id);
            if (origin != null && "SAMPLER".equals(origin.getRoleCode()) && "ACTIVE".equals(origin.getStatus())
                    && origin.getCanteenId() != null
                    && (!"SAMPLER".equals(roleCode) || !origin.getCanteenId().equals(canteenId)
                        || !"ACTIVE".equals(status))) {
                long remain = userMapper.selectCount(Wrappers.<SysUser>lambdaQuery()
                        .eq(SysUser::getRoleCode, "SAMPLER").eq(SysUser::getCanteenId, origin.getCanteenId())
                        .eq(SysUser::getStatus, "ACTIVE").ne(SysUser::getId, id));
                if (remain < 2) {
                    throw new BizException(409, "原餐厅至少需保留 2 名启用状态的留样员（双人复核销毁），无法调离或变更该人员");
                }
            }
        }
        e.setUsername(username); e.setRealName(realName); e.setRoleCode(roleCode);
        e.setCanteenId(canteenId); e.setPhone(phone); e.setStatus(status);
        if (id == null) {
            e.setCreatedAt(LocalDateTime.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS));
            userMapper.insert(e);
        } else {
            userMapper.updateById(e);
        }
        audit(id == null ? "CREATE" : "UPDATE", "user", username, realName + " / " + roleCode + " / " + status);
        e.setPassword(null);
        return e;
    }

    // ------------------------------------------------------------------ 删除（引用完整性拦截）

    @Transactional
    public void delete(String resource, Long id) {
        switch (resource) {
            case "canteens" -> deleteCanteen(id);
            case "windows" -> deleteWindow(id);
            case "cabinets" -> deleteCabinet(id);
            case "slots" -> deleteSlot(id);
            case "dishes" -> deleteDish(id);
            case "suppliers" -> deleteSupplier(id);
            case "ingredients" -> deleteIngredient(id);
            case "rules" -> deleteRule(id);
            case "users" -> deleteUser(id);
            default -> throw new BizException(400, "未知档案类型：" + resource);
        }
    }

    private void deleteCanteen(Long id) {
        SecurityUtils.requireAnyRole("ADMIN");
        Canteen e = canteenMapper.selectById(id);
        requireExists(e != null, "餐厅档案");
        blockIf(windowMapper.selectCount(Wrappers.<DiningWindow>lambdaQuery().eq(DiningWindow::getCanteenId, id)),
                "该餐厅下仍有窗口，请先删除或迁移窗口；如仍需保留餐厅请执行「停用」");
        blockIf(cabinetMapper.selectCount(Wrappers.<SampleCabinet>lambdaQuery().eq(SampleCabinet::getCanteenId, id)),
                "该餐厅下仍有留样专柜，不允许删除；请执行「停用」");
        blockIf(userMapper.selectCount(Wrappers.<SysUser>lambdaQuery().eq(SysUser::getCanteenId, id)),
                "该餐厅仍有关联人员，不允许删除；请调整人员所属餐厅或执行「停用」");
        blockIf(sampleMapper.selectCount(Wrappers.<SampleRecord>lambdaQuery().eq(SampleRecord::getCanteenId, id)),
                "该餐厅已产生留样记录，依法不得删除；请执行「停用」");
        canteenMapper.deleteById(id);
        audit("DELETE", "canteen", e.getCode(), e.getName());
    }

    private void deleteWindow(Long id) {
        requirePermission(false, "窗口档案");
        DiningWindow e = windowMapper.selectById(id);
        requireExists(e != null, "窗口档案");
        SecurityUtils.requireScope(e.getCanteenId());
        blockIf(sampleMapper.selectCount(Wrappers.<SampleRecord>lambdaQuery().eq(SampleRecord::getWindowId, id)),
                "该窗口已产生留样记录，依法不得删除；请执行「停用」");
        blockIf(recipeMapper.selectCount(Wrappers.<Recipe>lambdaQuery().eq(Recipe::getWindowId, id)),
                "该窗口仍有菜谱记录，不允许删除；请执行「停用」");
        blockIf(windowDishMapper.selectCount(Wrappers.<WindowDish>lambdaQuery().eq(WindowDish::getWindowId, id)),
                "该窗口已配置固定售卖菜品，不允许删除；请执行「停用」");
        windowMapper.deleteById(id);
        audit("DELETE", "window", e.getCode(), e.getName());
    }

    private void deleteCabinet(Long id) {
        requirePermission(false, "留样专柜");
        SampleCabinet e = cabinetMapper.selectById(id);
        requireExists(e != null, "留样专柜");
        SecurityUtils.requireScope(e.getCanteenId());
        blockIf(sampleMapper.selectCount(Wrappers.<SampleRecord>lambdaQuery().eq(SampleRecord::getCabinetId, id)),
                "该专柜已产生留样记录，依法不得删除；请执行「停用」");
        blockIf(temperatureMapper.selectCount(Wrappers.<TemperatureReading>lambdaQuery().eq(TemperatureReading::getCabinetId, id)),
                "该专柜已有温控采集数据，不允许删除；请执行「停用」");
        blockIf(alertMapper.selectCount(Wrappers.<AlertRecord>lambdaQuery().eq(AlertRecord::getCabinetId, id)),
                "该专柜已关联告警记录，不允许删除；请执行「停用」");
        slotMapper.delete(Wrappers.<CabinetSlot>lambdaQuery().eq(CabinetSlot::getCabinetId, id));
        cabinetMapper.deleteById(id);
        audit("DELETE", "cabinet", e.getCode(), e.getName());
    }

    private void deleteSlot(Long id) {
        requirePermission(false, "专柜格位");
        CabinetSlot e = slotMapper.selectById(id);
        requireExists(e != null, "专柜格位");
        SampleCabinet owner = cabinetMapper.selectById(e.getCabinetId());
        SecurityUtils.requireScope(owner == null ? null : owner.getCanteenId());
        if ("OCCUPIED".equals(e.getStatus()) || e.getCurrentSampleCode() != null
                || sampleMapper.selectCount(Wrappers.<SampleRecord>lambdaQuery().eq(SampleRecord::getSlotId, id)) > 0) {
            throw new BizException(409, "该格位正在存放留样或已有留样历史，不允许删除；请执行「停用」或等待销毁后清理");
        }
        slotMapper.deleteById(id);
        audit("DELETE", "slot", e.getCode(), "cabinetId=" + e.getCabinetId());
    }

    private void deleteDish(Long id) {
        requirePermission(false, "菜品档案");
        Dish e = dishMapper.selectById(id);
        requireExists(e != null, "菜品档案");
        blockIf(sampleMapper.selectCount(Wrappers.<SampleRecord>lambdaQuery().eq(SampleRecord::getDishId, id)),
                "该菜品已产生留样记录，依法不得删除；请执行「停用」");
        blockIf(recipeItemMapper.selectCount(Wrappers.<RecipeItem>lambdaQuery().eq(RecipeItem::getDishId, id)),
                "该菜品已被菜谱引用，不允许删除；请先从菜谱移除或执行「停用」");
        blockIf(windowDishMapper.selectCount(Wrappers.<WindowDish>lambdaQuery().eq(WindowDish::getDishId, id)),
                "该菜品已加入窗口固定售卖菜品池，不允许删除；请先从固定池移除或执行「停用」");
        dishIngredientMapper.delete(Wrappers.<DishIngredient>lambdaQuery().eq(DishIngredient::getDishId, id));
        dishMapper.deleteById(id);
        audit("DELETE", "dish", e.getCode(), e.getName());
    }

    private void deleteSupplier(Long id) {
        requirePermission(false, "供应商档案");
        Supplier e = supplierMapper.selectById(id);
        requireExists(e != null, "供应商档案");
        blockIf(ingredientMapper.selectCount(Wrappers.<Ingredient>lambdaQuery().eq(Ingredient::getSupplierId, id)),
                "该供应商名下仍有食材，请先删除或调整食材供应商；如仍需保留请执行「停用」");
        supplierMapper.deleteById(id);
        audit("DELETE", "supplier", e.getCode(), e.getName());
    }

    private void deleteIngredient(Long id) {
        requirePermission(false, "食材档案");
        Ingredient e = ingredientMapper.selectById(id);
        requireExists(e != null, "食材档案");
        dishIngredientMapper.delete(Wrappers.<DishIngredient>lambdaQuery().eq(DishIngredient::getIngredientId, id));
        ingredientMapper.deleteById(id);
        audit("DELETE", "ingredient", e.getCode(), e.getName());
    }

    private void deleteRule(Long id) {
        requirePermission(true, "合规规则");
        ComplianceRule e = ruleMapper.selectById(id);
        requireExists(e != null, "合规规则");
        ruleMapper.deleteById(id);
        audit("DELETE", "rule", e.getRuleCode(), e.getRuleName());
    }

    private void deleteUser(Long id) {
        requirePermission(true, "人员与角色");
        SysUser e = userMapper.selectById(id);
        requireExists(e != null, "人员档案");
        if (SecurityUtils.currentUser().getUser().getId().equals(id)) {
            throw new BizException(409, "不能删除当前登录账号");
        }
        if ("ADMIN".equals(e.getRoleCode())) blockActiveAdmins(id, "删除");
        if ("ACTIVE".equals(e.getStatus()) && "SAMPLER".equals(e.getRoleCode()) && e.getCanteenId() != null) {
            long remain = userMapper.selectCount(Wrappers.<SysUser>lambdaQuery()
                    .eq(SysUser::getRoleCode, "SAMPLER").eq(SysUser::getCanteenId, e.getCanteenId())
                    .eq(SysUser::getStatus, "ACTIVE").ne(SysUser::getId, id));
            if (remain < 2) {
                throw new BizException(409, "该餐厅至少需保留 2 名启用状态的留样员（双人复核销毁），无法删除该人员");
            }
        }
        blockIf(sampleMapper.selectCount(Wrappers.<SampleRecord>lambdaQuery().eq(SampleRecord::getSampleBy, id))
                        + sampleMapper.selectCount(Wrappers.<SampleRecord>lambdaQuery().eq(SampleRecord::getDestroyBy, id))
                        + sampleMapper.selectCount(Wrappers.<SampleRecord>lambdaQuery().eq(SampleRecord::getApprovedBy, id)),
                "该人员已产生留样/销毁/审批记录，依法不得删除；请执行「停用」");
        blockIf(alertMapper.selectCount(Wrappers.<AlertRecord>lambdaQuery().eq(AlertRecord::getHandleBy, id)),
                "该人员已处置过告警，不允许删除；请执行「停用」");
        userMapper.deleteById(id);
        audit("DELETE", "user", e.getUsername(), e.getRealName());
    }

    /**
     * 人员配比约束（均按「启用状态」计算）：
     * - 系统管理员、监管只读为全局账号，不绑定餐厅；
     * - 餐厅经理、食品安全员：每个餐厅同一时刻仅允许 1 名；
     * - 留样员：每个餐厅至少 2 名（支撑双人复核销毁），不设上限。
     */
    private void validateUserQuota(String roleCode, Long canteenId, String status, Long excludeId) {
        boolean globalRole = "ADMIN".equals(roleCode) || "INSPECTOR".equals(roleCode);
        if (globalRole) {
            if (canteenId != null) throw new BizException(400, "系统管理员与监管只读为全局账号，无需绑定餐厅");
            return;
        }
        if (canteenId == null) throw new BizException(400, "餐厅角色必须绑定所属餐厅");
        requireExists(canteenMapper.selectById(canteenId) != null, "所属餐厅");
        boolean active = "ACTIVE".equals(status);
        // 注：排除自身时 MyBatis-Plus 的 ne(id, null) 会生成 id <> NULL 恒为假，必须显式判断
        var otherQ = Wrappers.<SysUser>lambdaQuery()
                .eq(SysUser::getRoleCode, roleCode).eq(SysUser::getCanteenId, canteenId);
        if (excludeId != null) otherQ.ne(SysUser::getId, excludeId);
        long others = userMapper.selectCount(otherQ.eq(SysUser::getStatus, "ACTIVE"));
        if (("MANAGER".equals(roleCode) || "SAFETY".equals(roleCode)) && active) {
            // 每店唯一：仅允许 1 名启用状态的经理 / 食品安全员；停用状态的人员不占名额
            if (others >= 1) {
                throw new BizException(409, ("MANAGER".equals(roleCode) ? "该餐厅已配置餐厅经理" : "该餐厅已配置食品安全员")
                        + "，每个餐厅仅允许 1 名；如需更换请先停用原人员");
            }
        }
        if ("SAMPLER".equals(roleCode)) {
            if (excludeId != null && others < 2) {
                // 停用 / 改角色 / 调离后，该餐厅剩余启用留样员不足 2 名（无法支撑双人复核销毁）
                throw new BizException(409, active
                        ? "该餐厅至少需保留 2 名启用状态的留样员（双人复核销毁）"
                        : "每个餐厅至少需保留 2 名启用状态的留样员（双人复核销毁），无法停用或调离");
            }
        }
    }

    private void blockActiveAdmins(Long excludeId, String action) {
        long cnt = userMapper.selectCount(Wrappers.<SysUser>lambdaQuery()
                .eq(SysUser::getRoleCode, "ADMIN").eq(SysUser::getStatus, "ACTIVE")
                .ne(SysUser::getId, excludeId));
        if (cnt == 0) throw new BizException(409, "系统必须保留至少一名启用状态的系统管理员，无法" + action + "该账号");
    }

    // ------------------------------------------------------------------ 启用 / 停用

    @Transactional
    public Object toggleStatus(String resource, Long id, String status) {
        checkStatus(status);
        if ("canteens".equals(resource)) {
            SecurityUtils.requireAnyRole("ADMIN");
        } else {
            requirePermission("rules".equals(resource) || "users".equals(resource), "对应档案");
        }
        switch (resource) {
            case "canteens": {
                SecurityUtils.requireAnyRole("ADMIN");
                Canteen e = canteenMapper.selectById(id);
                requireExists(e != null, "餐厅档案");
                e.setStatus(status); canteenMapper.updateById(e);
                audit("STATUS", "canteen", e.getCode(), status);
                return e;
            }
            case "windows": {
                DiningWindow e = windowMapper.selectById(id);
                requireExists(e != null, "窗口档案");
                SecurityUtils.requireScope(e.getCanteenId());
                e.setStatus(status); windowMapper.updateById(e);
                audit("STATUS", "window", e.getCode(), status);
                return e;
            }
            case "cabinets": {
                SampleCabinet e = cabinetMapper.selectById(id);
                requireExists(e != null, "留样专柜");
                SecurityUtils.requireScope(e.getCanteenId());
                e.setStatus(status); cabinetMapper.updateById(e);
                audit("STATUS", "cabinet", e.getCode(), status);
                return e;
            }
            case "dishes": {
                Dish e = dishMapper.selectById(id);
                requireExists(e != null, "菜品档案");
                e.setStatus(status); dishMapper.updateById(e);
                audit("STATUS", "dish", e.getCode(), status);
                return e;
            }
            case "suppliers": {
                Supplier e = supplierMapper.selectById(id);
                requireExists(e != null, "供应商档案");
                e.setStatus(status); supplierMapper.updateById(e);
                audit("STATUS", "supplier", e.getCode(), status);
                return e;
            }
            case "ingredients": {
                Ingredient e = ingredientMapper.selectById(id);
                requireExists(e != null, "食材档案");
                e.setStatus(status); ingredientMapper.updateById(e);
                audit("STATUS", "ingredient", e.getCode(), status);
                return e;
            }
            case "rules": {
                ComplianceRule e = ruleMapper.selectById(id);
                requireExists(e != null, "合规规则");
                e.setEnabled("ACTIVE".equals(status) ? 1 : 0);
                ruleMapper.updateById(e);
                audit("STATUS", "rule", e.getRuleCode(), status);
                return e;
            }
            case "users": {
                SysUser e = userMapper.selectById(id);
                requireExists(e != null, "人员档案");
                if ("DISABLED".equals(status)) {
                    if (SecurityUtils.currentUser().getUser().getId().equals(id)) {
                        throw new BizException(409, "不能停用当前登录账号");
                    }
                    if ("ADMIN".equals(e.getRoleCode())) blockActiveAdmins(id, "停用");
                    validateUserQuota(e.getRoleCode(), e.getCanteenId(), "DISABLED", id);
                } else {
                    // 启用时同样要校验配额：每店仅 1 名经理/安全员、留样员不少于 2 名
                    validateUserQuota(e.getRoleCode(), e.getCanteenId(), "ACTIVE", id);
                }
                e.setStatus(status); userMapper.updateById(e);
                audit("STATUS", "user", e.getUsername(), status);
                return e;
            }
            case "slots": {
                CabinetSlot e = slotMapper.selectById(id);
                requireExists(e != null, "专柜格位");
                SampleCabinet owner = cabinetMapper.selectById(e.getCabinetId());
                SecurityUtils.requireScope(owner == null ? null : owner.getCanteenId());
                if ("DISABLED".equals(status) && "OCCUPIED".equals(e.getStatus())) {
                    throw new BizException(409, "格位正在存放留样，不允许停用");
                }
                e.setStatus("ACTIVE".equals(status) ? "EMPTY" : "DISABLED");
                if ("DISABLED".equals(status)) {
                    slotMapper.update(null, Wrappers.<CabinetSlot>lambdaUpdate()
                            .eq(CabinetSlot::getId, id)
                            .set(CabinetSlot::getStatus, "DISABLED")
                            .set(CabinetSlot::getCurrentSampleCode, null));
                    e.setCurrentSampleCode(null);
                } else {
                    slotMapper.updateById(e);
                }
                audit("STATUS", "slot", e.getCode(), status);
                return e;
            }
            default: throw new BizException(400, "未知档案类型：" + resource);
        }
    }

    // ------------------------------------------------------------------ 格位批量生成

    @Transactional
    public List<CabinetSlot> generateSlots(Long cabinetId, String prefix, Integer count, Integer startNo) {
        requirePermission(false, "专柜格位");
        SampleCabinet cab = cabinetMapper.selectById(cabinetId);
        requireExists(cab != null, "所属留样专柜");
        SecurityUtils.requireScope(cab.getCanteenId());
        String p = prefix == null ? "" : prefix.trim().toUpperCase();
        if (p.isEmpty() || p.length() > 8) throw new BizException(400, "格位前缀须为 1~8 位字符");
        int n = count == null ? 8 : count;
        if (n < 1 || n > 50) throw new BizException(400, "单次生成数量须在 1~50 之间");
        int start = startNo == null ? 1 : startNo;
        if (start < 1 || start > 99) throw new BizException(400, "起始编号须在 1~99 之间");
        List<CabinetSlot> created = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            String code = p + String.format("%02d", start + i);
            long exists = slotMapper.selectCount(Wrappers.<CabinetSlot>lambdaQuery()
                    .eq(CabinetSlot::getCabinetId, cabinetId).eq(CabinetSlot::getCode, code));
            if (exists > 0) continue;
            CabinetSlot s = new CabinetSlot();
            s.setCabinetId(cabinetId);
            s.setCode(code);
            s.setStatus("EMPTY");
            slotMapper.insert(s);
            created.add(s);
        }
        audit("GENERATE_SLOTS", "cabinet:" + cabinetId, p, "生成 " + created.size() + " 个格位");
        return created;
    }
}
