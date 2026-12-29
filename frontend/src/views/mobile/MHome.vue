<template>
  <div>
    <div class="m-grid-2" style="margin-bottom:12px">
      <div class="m-stat"><div class="m-stat-label">今日应留</div><div class="m-stat-value">{{ summary.todayExpected }}</div></div>
      <div class="m-stat"><div class="m-stat-label">今日已留</div><div class="m-stat-value tone-brand">{{ summary.todaySampled }}</div></div>
      <div class="m-stat"><div class="m-stat-label">当前缺留</div><div class="m-stat-value" :class="summary.todayMissing ? 'tone-danger' : 'tone-success'">{{ summary.todayMissing }}</div></div>
      <div class="m-stat"><div class="m-stat-label">{{ isGlobal ? '全部餐厅待处理告警' : '本餐厅待处理告警' }}</div><div class="m-stat-value" :class="summary.openAlerts ? 'tone-warning' : 'tone-success'">{{ summary.openAlerts }}</div></div>
    </div>
    <div class="m-card">
      <h2 class="m-card-title">现场操作</h2>
      <div class="m-hint" style="margin-bottom:10px">当前角色：{{ roleLabel }}（{{ roleDesc }}）</div>
      <div class="m-actions" style="margin:0">
        <router-link v-if="can(auth.user?.roleCode, 'SAMPLE_CREATE')" to="/m/register" class="m-btn m-btn-primary m-btn-block" style="text-align:center;line-height:44px">扫码留样登记</router-link>
        <router-link to="/m/expectations" class="m-btn m-btn-block" style="text-align:center;line-height:44px">查看应留清单</router-link>
      </div>
      <div class="m-actions" style="margin-top:10px">
        <router-link v-if="can(auth.user?.roleCode, 'SAMPLE_DESTROY')" to="/m/destroy" class="m-btn m-btn-block" style="text-align:center;line-height:44px">到期销毁复核</router-link>
        <router-link v-if="can(auth.user?.roleCode, 'SAMPLE_APPROVE')" to="/m/approve" class="m-btn m-btn-block" style="text-align:center;line-height:44px">补录审批</router-link>
      </div>
    </div>
    <div class="m-card">
      <h2 class="m-card-title">最近告警</h2>
      <div v-if="!canSeeAlerts" class="m-empty">当前岗位无需处置告警，仅保留现场留样与销毁职责</div>
      <template v-else>
        <div v-if="!alerts.length" class="m-empty">暂无待处理告警</div>
        <div v-for="a in alerts" :key="a.id" class="m-list-item">
          <div class="m-list-title">{{ a.title }}</div>
          <div class="m-list-sub">{{ a.content }}</div>
          <div class="m-list-sub">{{ fmt(a.createdAt) }}</div>
        </div>
      </template>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import http from '../../api'
import { useAuthStore } from '../../stores/auth'
import { ROLE_MATRIX, can, isGlobalRole } from '../../utils/permissions'
const auth = useAuthStore()
const roleCode = computed(() => auth.user?.roleCode)
const isGlobal = isGlobalRole(roleCode.value)
// 留样员不参与告警处置：移动工作台不展示告警信息
const canSeeAlerts = computed(() => can(roleCode.value, 'ALERT_HANDLE'))
const roleLabel = ROLE_MATRIX[auth.user?.roleCode]?.label || '用户'
const roleDesc = ROLE_MATRIX[auth.user?.roleCode]?.summary || ''
const summary = ref({ todayExpected: 0, todaySampled: 0, todayMissing: 0, openAlerts: 0 })
const alerts = ref([])
const fmt = v => v ? String(v).replace('T', ' ').slice(5, 16) : '-'
onMounted(async () => {
  const [s, a] = await Promise.all([
    http.get('/api/dashboard/summary'),
    canSeeAlerts.value ? http.get('/api/alerts', { params: { status: 'OPEN', limit: 10 } }) : Promise.resolve({ data: [] })
  ])
  summary.value = s.data; alerts.value = a.data
})
</script>
