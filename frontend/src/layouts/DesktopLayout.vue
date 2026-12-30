<template>
  <div class="desktop-shell">
    <header class="topbar">
      <div class="brand">
        <span class="brand-mark">FS</span>
        <span class="brand-name">高校餐厅食品留样管理系统</span>
      </div>
      <div class="topbar-right">
        <span class="scope-chip" :class="isGlobal ? 'scope-global' : 'scope-canteen'">{{ scopeText }}</span>
        <span class="role-label">{{ roleLabel }}</span>
        <span class="perm-desc">{{ roleDesc }}</span>
        <span class="user-name">{{ auth.user?.realName }}</span>
        <el-button link type="primary" @click="goMobile">移动工作台</el-button>
        <el-button link @click="logout">退出</el-button>
      </div>
    </header>
    <div class="body-row">
      <aside class="sidebar">
        <div class="nav-group" v-for="g in menus" :key="g.label">
          <div class="nav-group-title">{{ g.label }}</div>
          <router-link v-for="item in g.items" :key="item.path" :to="item.path"
                       class="nav-item" active-class="active">
            <el-icon class="nav-icon"><component :is="ICONS[item.icon]" /></el-icon>
            <span class="nav-text">{{ item.title }}</span>
          </router-link>
        </div>
      </aside>
      <main class="main-content">
        <router-view />
      </main>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, watch } from 'vue'
import { useRouter } from 'vue-router'
import { useAuthStore } from '../stores/auth'
import { ROLE_MATRIX, canUseDesktop, isGlobalRole, visibleMenus } from '../utils/permissions'
import {
  DataAnalysis, Tickets, Notebook, Memo, Bell, Odometer, Connection, DocumentChecked, Files
} from '@element-plus/icons-vue'
import http from '../api'

// 菜单图标：按 permissions.js 中的 icon 字段映射
const ICONS = { DataAnalysis, Tickets, Notebook, Memo, Bell, Odometer, Connection, DocumentChecked, Files }

const auth = useAuthStore()
const router = useRouter()
const roleCode = computed(() => auth.user?.roleCode)
const roleLabel = computed(() => ROLE_MATRIX[roleCode.value]?.label || '用户')
const roleDesc = computed(() => ROLE_MATRIX[roleCode.value]?.summary || '')
const isGlobal = computed(() => isGlobalRole(roleCode.value))
const scopeText = computed(() => isGlobal.value ? '全部餐厅' : (auth.canteenName || '本餐厅'))
const menus = computed(() => visibleMenus(roleCode.value))
const canDesktop = computed(() => canUseDesktop(roleCode.value))
// 顶栏展示所属餐厅名称（餐厅角色登录后自动回填一次，供各页面复用）
async function ensureCanteenName() {
  if (isGlobal.value || !auth.user?.canteenId) { auth.setCanteenName(''); return }
  if (auth.canteenName) return
  try {
    const res = await http.get('/api/meta/canteens')
    const hit = (res.data || [])[0]
    if (hit?.name) auth.setCanteenName(hit.name)
  } catch { /* 忽略：仅影响顶栏展示 */ }
}
onMounted(() => { ensureCanteenName(); guardEntry() })
watch(roleCode, () => { ensureCanteenName(); guardEntry() })
// 留样员为纯现场岗：不进入桌面后台，访问桌面端直接回到移动工作台
function guardEntry() {
  if (!canDesktop.value) router.replace('/m/home')
}
function goMobile() { router.push('/m/home') }
function logout() { auth.logout(); router.push('/login') }
</script>

<style scoped>
.desktop-shell { min-height: 100%; display: flex; flex-direction: column; }
.topbar {
  height: 56px; background: var(--bg-surface); border-bottom: 1px solid var(--border);
  display: flex; align-items: center; justify-content: space-between; padding: 0 24px; flex-shrink: 0;
}
.brand { display: flex; align-items: center; gap: 12px; }
.brand-mark {
  width: 28px; height: 28px; background: var(--brand); color: #fff;
  font-size: 12px; font-weight: 600; display: inline-flex; align-items: center; justify-content: center; border-radius: 2px;
}
.brand-name { font-size: 16px; font-weight: 600; }
.topbar-right { display: flex; align-items: center; gap: 16px; font-size: 13px; }
.scope-chip { font-size: 12px; padding: 2px 8px; border-radius: 2px; font-weight: 500; }
.scope-global { color: var(--brand); background: var(--brand-tint); border: 1px solid #C7D7E8; }
.scope-canteen { color: #2F6B3A; background: #EEF6EE; border: 1px solid #C8E3CC; }
.role-label { color: var(--text-secondary); border: 1px solid var(--border); padding: 2px 8px; border-radius: 2px; }
.perm-desc { color: var(--text-muted); font-size: 12px; }
.user-name { font-weight: 500; }
.body-row { flex: 1; display: flex; min-height: 0; }
/* 侧边导航：分组标题（弱）→ 菜单项（中）→ 当前项（强）三级层次 */
.sidebar {
  width: 224px; flex-shrink: 0; background: var(--bg-surface); border-right: 1px solid var(--border);
  padding: 18px 12px 24px; overflow-y: auto;
}
.nav-group + .nav-group { margin-top: 20px; padding-top: 16px; border-top: 1px solid var(--border); }
.nav-group-title {
  display: flex; align-items: center; gap: 8px; padding: 0 10px 6px;
  font-size: 11px; font-weight: 700; letter-spacing: 1.6px; color: #98A2B0;
}
.nav-group-title::before {
  content: ''; width: 3px; height: 10px; border-radius: 1px; background: var(--brand); opacity: .45;
}
.nav-item {
  display: flex; align-items: center; gap: 10px; height: 40px; padding: 0 12px; margin-top: 4px;
  border-radius: var(--radius); font-size: 14px; color: #4A5564;
  transition: background .15s ease, color .15s ease;
}
.nav-icon { font-size: 16px; color: #97A2B0; transition: color .15s ease; }
.nav-text { line-height: 1; }
.nav-item:hover { background: #F3F6FA; color: var(--text-primary); }
.nav-item:hover .nav-icon { color: var(--brand); }
.nav-item.active {
  background: var(--brand); color: #fff; font-weight: 600;
  box-shadow: 0 2px 6px rgba(31, 78, 121, .22);
}
.nav-item.active .nav-icon { color: #fff; }
.main-content { flex: 1; min-width: 0; padding: 24px; }
@media (max-width: 768px) {
  .sidebar { display: none; }
  .brand-name { font-size: 14px; }
  .main-content { padding: 12px; }
}
</style>
