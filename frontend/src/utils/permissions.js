/**
 * 角色权限与数据范围定义。
 *
 * 权限 = 角色能力（能做什么） + 所属餐厅范围（能看哪家）。
 * - ADMIN（系统管理员）、INSPECTOR（监管只读）为全局账号，canteenId 为空，可见全部餐厅；
 * - MANAGER（餐厅经理）、SAFETY（食品安全员）、SAMPLER（留样员）必须绑定一家餐厅，
 *   只能看到自己餐厅的相关数据，越权访问会被路由守卫与后端接口同时拦截。
 */
export const ROLE_MATRIX = {
  ADMIN: {
    label: '系统管理员',
    summary: '全量管理与系统配置',
    description: '全部餐厅业务、人员角色与合规规则等系统配置、存证审计',
    scope: 'global',
    RECIPE_EDIT: true, MASTER_EDIT: true, SYSTEM_ADMIN: true,
    SAMPLE_CREATE: true, SAMPLE_APPROVE: true,
    SAMPLE_DESTROY: true, ALERT_HANDLE: true, REPORT_EXPORT: true
  },
  MANAGER: {
    label: '餐厅经理',
    summary: '本餐厅全面管理',
    description: '仅本餐厅：菜谱与固定菜品池、窗口/专柜/格位/菜品档案、留样登记、补录审批、双人销毁与告警处置',
    scope: 'canteen',
    RECIPE_EDIT: true, MASTER_EDIT: true, SYSTEM_ADMIN: false,
    SAMPLE_CREATE: true, SAMPLE_APPROVE: true,
    SAMPLE_DESTROY: true, ALERT_HANDLE: true, REPORT_EXPORT: false
  },
  SAFETY: {
    label: '食品安全员',
    summary: '本餐厅审批与告警处置',
    description: '仅本餐厅：现场登记、补录审批、双人销毁与告警处置；菜谱与档案只读',
    scope: 'canteen',
    RECIPE_EDIT: false, MASTER_EDIT: false, SYSTEM_ADMIN: false,
    SAMPLE_CREATE: true, SAMPLE_APPROVE: true,
    SAMPLE_DESTROY: true, ALERT_HANDLE: true, REPORT_EXPORT: false
  },
  SAMPLER: {
    label: '留样员',
    summary: '本餐厅现场登记',
    description: '仅本餐厅：现场留样登记、补录申请与双人销毁；档案只读，不参与审批与告警处置',
    scope: 'canteen',
    RECIPE_EDIT: false, MASTER_EDIT: false, SYSTEM_ADMIN: false,
    SAMPLE_CREATE: true, SAMPLE_APPROVE: false,
    SAMPLE_DESTROY: true, ALERT_HANDLE: false, REPORT_EXPORT: false
  },
  INSPECTOR: {
    label: '监管只读',
    summary: '全量只读与追溯',
    description: '全部餐厅只读：看板、留样、温控、追溯、档案、存证审计与导出台账',
    scope: 'global',
    RECIPE_EDIT: false, MASTER_EDIT: false, SYSTEM_ADMIN: false,
    SAMPLE_CREATE: false, SAMPLE_APPROVE: false,
    SAMPLE_DESTROY: false, ALERT_HANDLE: false, REPORT_EXPORT: true
  }
}

export function can(roleCode, permission) {
  return !!(ROLE_MATRIX[roleCode] && ROLE_MATRIX[roleCode][permission])
}

/** 角色是否为全局范围（不绑定餐厅） */
export function isGlobalRole(roleCode) {
  return ROLE_MATRIX[roleCode]?.scope === 'global'
}

/**
 * 桌面端菜单：按角色 + 业务边界收敛。
 * - recipes：仅管理员与经理（经理只能维护本餐厅菜谱与固定池）
 * - audit：存证审计仅全局角色（管理员、监管只读）
 * - master：餐厅经理只保留「窗口 / 专柜与格位 / 菜品」，不展示餐厅本身、供应商、食材、规则、人员
 */
export const DESKTOP_MENUS = [
  { label: '业务总览', items: [{ path: '/dashboard', title: '运行概览', icon: 'DataAnalysis' }] },
  {
    label: '留样业务',
    items: [
      { path: '/expectations', title: '应留清单', icon: 'Tickets' },
      { path: '/samples', title: '留样台账', icon: 'Notebook' },
      { path: '/recipes', title: '菜谱管理', icon: 'Memo', roles: ['ADMIN', 'MANAGER'] },
      { path: '/alerts', title: '告警中心', icon: 'Bell', roles: ['ADMIN', 'MANAGER', 'SAFETY'] }
    ]
  },
  {
    label: '监管与追溯',
    items: [
      { path: '/telemetry', title: '温控监测', icon: 'Odometer' },
      { path: '/trace', title: '全链追溯', icon: 'Connection' },
      { path: '/audit', title: '存证审计', icon: 'DocumentChecked', roles: ['ADMIN', 'INSPECTOR'] }
    ]
  },
  {
    label: '系统设置',
    items: [{ path: '/master', title: '基础档案', icon: 'Files' }]
  }
]

export function visibleMenus(roleCode) {
  return DESKTOP_MENUS
    .map(g => ({ label: g.label, items: g.items.filter(i => !i.roles || i.roles.includes(roleCode)) }))
    .filter(g => g.items.length)
}

/** 路由准入：路径前缀 -> 允许的角色 */
export const ROUTE_ROLES = {
  '/recipes': ['ADMIN', 'MANAGER'],
  '/alerts': ['ADMIN', 'MANAGER', 'SAFETY'],
  '/audit': ['ADMIN', 'INSPECTOR']
}

export function canVisit(roleCode, path) {
  for (const [prefix, roles] of Object.entries(ROUTE_ROLES)) {
    if (path === prefix || path.startsWith(prefix + '/') || path.startsWith(prefix + '?')) {
      return roles.includes(roleCode)
    }
  }
  return true
}

/** 登录后默认落地页：桌面端进入运行概览；移动端进入移动工作台 */
export function landingPath(user, isMobile) {
  if (isMobile) return '/m/home'
  return '/dashboard'
}

/** 移动端是否展示「桌面端」入口：留样员为纯现场岗，不进入桌面后台 */
export function canUseDesktop(roleCode) {
  return roleCode !== 'SAMPLER'
}
