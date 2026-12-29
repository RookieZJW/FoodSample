package com.campus.sample.common;

import com.campus.sample.security.LoginUser;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import java.util.Set;

public final class SecurityUtils {
    private static final Set<String> GLOBAL_ROLES = Set.of("ADMIN", "INSPECTOR");

    private SecurityUtils() {}

    /** 当前请求是否为后台系统任务（定时任务、设备上报、内部调用），不受用户角色限制 */
    public static boolean isSystem() {
        return Boolean.TRUE.equals(SYSTEM_CALL.get());
    }

    private static final ThreadLocal<Boolean> SYSTEM_CALL = new ThreadLocal<>();

    /** 以系统身份执行：用于定时任务与内部服务调用，执行完毕自动恢复 */
    public static void runAsSystem(Runnable action) {
        Boolean prev = SYSTEM_CALL.get();
        SYSTEM_CALL.set(true);
        try {
            action.run();
        } finally {
            SYSTEM_CALL.set(prev);
        }
    }

    public static <T> T callAsSystem(java.util.function.Supplier<T> action) {
        Boolean prev = SYSTEM_CALL.get();
        SYSTEM_CALL.set(true);
        try {
            return action.get();
        } finally {
            SYSTEM_CALL.set(prev);
        }
    }

    public static LoginUser currentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof LoginUser user)) {
            throw new BizException(401, "未登录或登录已过期");
        }
        return user;
    }

    /** 全局角色（系统管理员、监管只读）不受餐厅范围限制 */
    public static boolean isGlobalScope() {
        if (isSystem()) return true;
        return GLOBAL_ROLES.contains(currentUser().getUser().getRoleCode());
    }

    /**
     * 返回当前用户可见的餐厅范围：全局角色或系统任务返回 null（不限），餐厅角色返回其所属餐厅 ID。
     * 餐厅角色若未绑定餐厅则拒绝访问业务数据。
     */
    public static Long scopeCanteenId() {
        if (isSystem()) return null;
        var u = currentUser().getUser();
        if (GLOBAL_ROLES.contains(u.getRoleCode())) return null;
        if (u.getCanteenId() == null) {
            throw new BizException(403, "当前账号未绑定餐厅，无法访问餐厅业务数据");
        }
        return u.getCanteenId();
    }

    /** 将调用方传入的 canteenId 与当前用户范围求交：越权直接拒绝，未指定则自动收敛到所属餐厅 */
    public static Long resolveCanteenFilter(Long requestedCanteenId) {
        Long scope = scopeCanteenId();
        if (scope == null) return requestedCanteenId;
        if (requestedCanteenId != null && scope.longValue() != requestedCanteenId.longValue()) {
            throw new BizException(403, "无权访问其他餐厅的业务数据");
        }
        return scope;
    }

    /** 校验目标餐厅是否在当前用户的数据范围内 */
    public static void requireScope(Long canteenId) {
        boolean sys = isSystem();
        Long scope = scopeCanteenId();
        // 注意：必须用 long 值比较。canteenId 可能来自 Jackson 反序列化的 Integer，而 scope 是 Long，
        // 直接 scope.equals(canteenId) 会因包装类型不同对同一数值 1 返回 false，导致本餐厅写操作被误判越权。
        if (scope != null && (canteenId == null || scope.longValue() != canteenId.longValue())) {
            throw new BizException(403, "无权访问其他餐厅的业务数据");
        }
    }

    public static void requireAnyRole(String... roles) {
        if (isSystem()) return;
        String role = currentUser().getUser().getRoleCode();
        for (String r : roles) {
            if (r.equals(role)) return;
        }
        throw new BizException(403, "当前角色无权执行该操作");
    }
}
