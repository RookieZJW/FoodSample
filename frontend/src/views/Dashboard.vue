<template>
  <div>
    <div class="page-head">
      <div>
        <h1 class="page-title">运行概览</h1>
        <p class="page-subtitle">{{ isGlobal ? '全部餐厅的留样合规状态、专柜温度与待处置告警' : `本餐厅：${canteenName || '已绑定餐厅'} · 留样合规状态、专柜温度与待处置告警` }}</p>
      </div>
      <el-button @click="load">刷新数据</el-button>
    </div>

    <div class="metric-grid">
      <div class="metric-card"><div class="metric-label">今日应留品种</div><div class="metric-value">{{ data.todayExpected }}</div><div class="metric-note">按菜谱自动推导</div></div>
      <div class="metric-card"><div class="metric-label">今日已留品种</div><div class="metric-value tone-brand">{{ data.todaySampled }}</div><div class="metric-note">含补录待审批</div></div>
      <div class="metric-card"><div class="metric-label">当前缺留</div><div class="metric-value" :class="data.todayMissing ? 'tone-danger' : 'tone-success'">{{ data.todayMissing }}</div><div class="metric-note">需尽快补留或审批</div></div>
      <div class="metric-card"><div class="metric-label">今日留样合规率</div><div class="metric-value" :class="data.complianceRate >= 100 ? 'tone-success' : 'tone-warning'">{{ data.complianceRate }}%</div><div class="metric-note">已留 / 应留</div></div>
      <div class="metric-card"><div class="metric-label">在柜保存样本</div><div class="metric-value">{{ data.inCabinet }}</div><div class="metric-note">超期 {{ data.expired }} 条</div></div>
      <div class="metric-card"><div class="metric-label">待处理告警</div><div class="metric-value" :class="data.openAlerts ? 'tone-warning' : 'tone-success'">{{ data.openAlerts }}</div><div class="metric-note">含补录待审 {{ data.pendingSupplement }}</div></div>
    </div>

    <div class="two-col">
      <section class="panel">
        <h2 class="panel-title">近 7 日应留与实留对比</h2>
        <div ref="trendEl" style="height: 260px;"></div>
      </section>
      <section class="panel">
        <h2 class="panel-title">留样专柜实时温度</h2>
        <el-table :data="data.cabinetTemps || []" size="small">
          <el-table-column prop="cabinetName" label="专柜" />
          <el-table-column label="当前温度" width="100">
            <template #default="{ row }">
              <span :class="overTemp(row) ? 'tone-danger' : ''">{{ row.temperature === null ? '-' : row.temperature + ' ℃' }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="humidity" label="湿度" width="80" />
          <el-table-column label="允许范围" width="110">
            <template #default="{ row }">{{ row.minTemp }} ~ {{ row.maxTemp }} ℃</template>
          </el-table-column>
          <el-table-column label="采集时间" width="150">
            <template #default="{ row }">{{ formatTime(row.collectedAt) }}</template>
          </el-table-column>
        </el-table>
        <div class="panel-note">数据由 MQTT 主题上报或本地模拟器写入，超出 0~8℃ 自动生成告警。</div>
      </section>
    </div>

    <section class="panel">
      <h2 class="panel-title">最近告警</h2>
      <el-table :data="alerts" size="small">
        <el-table-column prop="alertType" label="类型" width="140" :formatter="typeText" />
        <el-table-column prop="title" label="标题" min-width="200" />
        <el-table-column prop="content" label="说明" min-width="280" show-overflow-tooltip />
        <el-table-column prop="status" label="状态" width="100"><template #default="{ row }"><span :class="statusTag(row.status)">{{ statusText(row.status) }}</span></template></el-table-column>
        <el-table-column label="时间" width="150"><template #default="{ row }">{{ formatTime(row.createdAt) }}</template></el-table-column>
      </el-table>
    </section>
  </div>
</template>

<script setup>
import { ref, computed, onMounted, onUnmounted, nextTick } from 'vue'
import * as echarts from 'echarts'
import http from '../api'
import { useAuthStore } from '../stores/auth'
import { isGlobalRole } from '../utils/permissions'

const auth = useAuthStore()
const isGlobal = isGlobalRole(auth.user?.roleCode)
const canteenName = computed(() => auth.canteenName || '')
const data = ref({ trend: [], cabinetTemps: [], todayExpected: 0, todaySampled: 0, todayMissing: 0, complianceRate: 100, inCabinet: 0, expired: 0, pendingSupplement: 0, openAlerts: 0 })
const alerts = ref([])
const trendEl = ref(null)
let chart = null
const fmt = v => v ? String(v).replace('T', ' ').slice(0, 19) : '-'
const formatTime = fmt
const overTemp = r => r.temperature !== null && (r.temperature < r.minTemp || r.temperature > r.maxTemp)
const typeMap = { MISSING_SAMPLE: '缺留', OVER_TEMP: '超温', EXPIRED_UNDESTROYED: '超期未销毁', LOW_WEIGHT: '重量不足', SUPPLEMENT_PENDING: '补录待审批' }
const typeText = (_, __, v) => typeMap[v] || v
const statusText = v => ({ OPEN: '待处理', HANDLING: '处理中', CLOSED: '已关闭' }[v] || v)
const statusTag = v => v === 'CLOSED' ? 'tag tag-success' : v === 'HANDLING' ? 'tag tag-info' : 'tag tag-warning'

function renderChart() {
  if (!trendEl.value) return
  if (!chart) chart = echarts.init(trendEl.value)
  chart.setOption({
    animationDuration: 250,
    grid: { left: 40, right: 16, top: 32, bottom: 28 },
    legend: { data: ['应留', '实留'], right: 8, top: 0, textStyle: { fontSize: 12, color: '#5C6672' } },
    tooltip: { trigger: 'axis' },
    xAxis: { type: 'category', data: data.value.trend.map(p => p.date), axisLine: { lineStyle: { color: '#CBD1DA' } }, axisTick: { show: false }, axisLabel: { color: '#5C6672', fontSize: 12 } },
    yAxis: { type: 'value', minInterval: 1, splitLine: { lineStyle: { color: '#EBEEF2' } }, axisLabel: { color: '#5C6672', fontSize: 12 } },
    series: [
      { name: '应留', type: 'bar', barWidth: 14, data: data.value.trend.map(p => p.expected), itemStyle: { color: '#A8BCCD', borderRadius: [2, 2, 0, 0] } },
      { name: '实留', type: 'bar', barWidth: 14, data: data.value.trend.map(p => p.sampled), itemStyle: { color: '#1F4E79', borderRadius: [2, 2, 0, 0] } }
    ]
  })
}
async function load() {
  const [s, a] = await Promise.all([http.get('/api/dashboard/summary'), http.get('/api/alerts', { params: { limit: 6 } })])
  data.value = s.data
  alerts.value = a.data
  await nextTick()
  renderChart()
}
const resize = () => chart && chart.resize()
onMounted(() => { load(); window.addEventListener('resize', resize) })
onUnmounted(() => { window.removeEventListener('resize', resize); chart && chart.dispose() })
</script>

<style scoped>
.two-col { display: grid; grid-template-columns: 1.2fr 1fr; gap: 16px; }
.panel-note { font-size: 12px; color: var(--text-muted); margin-top: 12px; }
@media (max-width: 1000px) { .two-col { grid-template-columns: 1fr; } }
</style>
