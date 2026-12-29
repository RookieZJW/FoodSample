<template>
  <div class="mobile-shell">
    <header class="m-header">
      <div class="m-header-inner">
        <span class="m-title">{{ currentTitle }}</span>
        <div class="m-header-right">
          <span class="m-scope">{{ scopeText }}</span>
          <router-link v-if="canDesktop" to="/dashboard" class="m-link">桌面端</router-link>
          <span class="m-user">{{ auth.user?.realName }}</span>
          <button type="button" class="m-logout" @click="logout">退出</button>
        </div>
      </div>
    </header>
    <main class="m-main"><router-view /></main>
    <nav class="m-tabs">
      <router-link v-for="t in tabs" :key="t.path" :to="t.path" class="m-tab" active-class="active">
        <span>{{ t.label }}</span>
      </router-link>
    </nav>
  </div>
</template>

<script setup>
import { computed, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import http from '../api'
import { useAuthStore } from '../stores/auth'
import { can, canUseDesktop, isGlobalRole } from '../utils/permissions'
const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
// 顶栏展示所属餐厅名称（餐厅角色直接登录移动端时也要回填一次）
async function ensureCanteenName() {
  if (isGlobalRole(auth.user?.roleCode) || !auth.user?.canteenId) { auth.setCanteenName(''); return }
  if (auth.canteenName) return
  try {
    const res = await http.get('/api/meta/canteens')
    const hit = (res.data || [])[0]
    if (hit?.name) auth.setCanteenName(hit.name)
  } catch { /* 忽略：仅影响顶栏展示 */ }
}
onMounted(ensureCanteenName)
// 退出登录：清空本地会话并回到登录页（移动端无侧边栏，入口放在顶栏）
function logout() {
  auth.logout()
  router.replace('/login')
}
const roleCode = computed(() => auth.user?.roleCode)
const currentTitle = computed(() => route.meta.title || '留样工作台')
const scopeText = computed(() => isGlobalRole(roleCode.value) ? '全部餐厅' : (auth.canteenName || '本餐厅'))
// 留样员不参与审批与告警处置，移动端底部只保留其实际需要的入口
const tabs = computed(() => [
  { path: '/m/home', label: '工作台' },
  { path: '/m/expectations', label: '应留' },
  { path: '/m/register', label: '登记', roles: can(roleCode.value, 'SAMPLE_CREATE') },
  { path: '/m/destroy', label: '销毁', roles: can(roleCode.value, 'SAMPLE_DESTROY') },
  { path: '/m/approve', label: '审批', roles: can(roleCode.value, 'SAMPLE_APPROVE') }
].filter(t => t.roles !== false))
// 桌面端仅对可进入后台的角色开放（留样员为纯现场岗，不展示）
const canDesktop = computed(() => canUseDesktop(roleCode.value))
</script>

<style scoped>
.mobile-shell { min-height: 100%; display: flex; flex-direction: column; background: var(--bg-page); }
.m-header { background: var(--bg-surface); border-bottom: 1px solid var(--border); position: sticky; top: 0; z-index: 10; }
.m-header-inner { max-width: 480px; margin: 0 auto; height: 52px; padding: 0 16px; display: flex; align-items: center; justify-content: space-between; }
.m-title { font-size: 16px; font-weight: 600; }
.m-header-right { display: flex; align-items: center; gap: 10px; font-size: 12px; }
.m-scope { font-size: 11px; padding: 1px 6px; border-radius: 2px; color: #2F6B3A; background: #EEF6EE; border: 1px solid #C8E3CC; }
.m-link { color: var(--brand); }
.m-user { color: var(--text-secondary); }
.m-logout {
  border: none; background: none; padding: 0; margin: 0; font: inherit; font-size: 12px;
  color: var(--brand); cursor: pointer; text-decoration: underline;
}
.m-main { flex: 1; width: 100%; max-width: 480px; margin: 0 auto; padding: 12px 12px 24px; }
.m-tabs {
  display: flex; background: var(--bg-surface);
  border-top: 1px solid var(--border); position: sticky; bottom: 0; z-index: 10;
}
.m-tab {
  flex: 1; height: 56px; display: flex; align-items: center; justify-content: center;
  font-size: 13px; color: var(--text-secondary); border-top: 2px solid transparent;
}
.m-tab.active { color: var(--brand); border-top-color: var(--brand); font-weight: 500; }
</style>
