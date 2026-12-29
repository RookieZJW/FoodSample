<template>
  <div>
    <div class="page-head">
      <div>
        <h1 class="page-title">应留清单</h1>
        <p class="page-subtitle">{{ isGlobal ? '由当日全量菜谱与合规规则自动推导，按餐厅、窗口、餐次实时比对' : '本餐厅当日菜谱与合规规则自动推导，按窗口、餐次实时比对' }}</p>
      </div>
      <el-button size="small" @click="load">刷新</el-button>
    </div>

    <section class="panel">
      <div class="filter-bar">
        <el-date-picker v-model="date" type="date" value-format="YYYY-MM-DD" placeholder="选择日期"
                        style="width:150px" @change="load" />
        <el-select v-model="mealType" placeholder="全部餐次" clearable style="width:120px">
          <el-option label="早餐" value="BREAKFAST" /><el-option label="午餐" value="LUNCH" /><el-option label="晚餐" value="DINNER" />
        </el-select>
        <el-select v-if="isGlobal" v-model="canteenId" placeholder="全部餐厅" clearable style="width:150px">
          <el-option v-for="c in canteens" :key="c.id" :label="c.name" :value="c.id" />
        </el-select>
        <el-input v-model="keyword" placeholder="搜索菜品或留样码" clearable size="small" class="search-input" />
        <div class="toolbar-right legend">
          <span class="legend-item"><i class="legend-dot dot-sampled"></i>今日已留 {{ sampledCount }}</span>
          <span class="legend-item"><i class="legend-dot dot-missing"></i>今日缺留 {{ missingCount }}</span>
          <span class="summary-text">应留 <strong>{{ rows.length }}</strong> · 合规率 <strong>{{ rate }}%</strong></span>
          <button type="button" class="cabinet-link" title="查看留样柜与格位" @click="router.push('/master?tab=cabinets')">
            在柜 {{ todayInCabinet + priorInCabinet }}（今日 {{ todayInCabinet }} + 往日 {{ priorInCabinet }}
            <template v-if="overdueInCabinet">，超期 {{ overdueInCabinet }}</template>）
          </button>
        </div>
      </div>

      <div v-if="!groupedCanteens.length" class="empty-note">当前筛选条件下没有应留菜品</div>

      <div v-for="gc in groupedCanteens" :key="gc.canteen.id" class="canteen-section">
        <div class="canteen-title-row">
          <span class="canteen-title">{{ gc.canteen.name }}</span>
          <span class="canteen-code">{{ gc.canteen.code }}</span>
          <span class="canteen-stat">应留 {{ gc.total }} · 已留 {{ gc.sampled }} · 缺留
            <strong :class="gc.missing ? 'tone-danger' : 'tone-success'">{{ gc.missing }}</strong>
          </span>
        </div>
        <div class="window-grid">
          <section v-for="gw in gc.windows" :key="gw.window.id" class="window-card">
            <header class="window-head">
              <div class="window-name-line">
                <span class="window-name">{{ gw.window.name }}</span>
                <span class="window-code">{{ gw.window.code }}</span>
              </div>
              <span class="window-count" :class="{ 'has-missing': gw.missing > 0 }">
                已留 {{ gw.sampled }}/{{ gw.total }}
              </span>
            </header>
            <div class="progress-track"><div class="progress-fill" :style="{ width: gw.rate + '%' }" /></div>
            <div v-for="gm in gw.meals" :key="gm.mealType" class="meal-row">
              <span class="meal-label">{{ mealMap[gm.mealType] }}</span>
              <div class="meal-items">
                <button v-for="item in gm.items" :key="item.dishId" type="button"
                        class="dish-chip" :class="chipClass(item)" :title="chipTitle(item)"
                        @click="onChipClick(item)">
                  <span class="chip-mark">{{ item.sampled ? '✓' : (item.highRisk ? '!' : '缺') }}</span>
                  <span class="chip-name">{{ item.dishName }}</span>
                  <span v-if="item.sampled && item.status === 'PENDING_SUPPLEMENT'" class="chip-pending">待审</span>
                  <span v-if="item.highRisk && !item.sampled" class="chip-risk">高风险</span>
                </button>
                <span v-if="!gm.items.length" class="meal-empty">—</span>
              </div>
            </div>
          </section>
        </div>
      </div>
      <div class="panel-note">
        口径说明：本页「今日已留」仅统计所选日期菜谱对应的实留；留样柜「在柜」= 当日实留 + 仍在 48 小时保存期或超期未销毁的往日留样，因此两者可能相差往日留样数。
        点击「已留样」菜品可进入全链追溯；点击「缺留」菜品可直接进入现场登记；免留主食（如米饭、粥、豆浆）不计入应留清单。
      </div>
    </section>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import http from '../api'
import { useAuthStore } from '../stores/auth'
import { can, isGlobalRole } from '../utils/permissions'

const auth = useAuthStore()
const isGlobal = isGlobalRole(auth.user?.roleCode)
const router = useRouter()
const todayStr = (() => {
  const d = new Date()
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
})()
const date = ref(todayStr)
const mealType = ref('')
const canteenId = ref(null)
const keyword = ref('')
const rows = ref([])
const canteens = ref([])
const windows = ref([])
const samples = ref([])
const mealMap = { BREAKFAST: '早餐', LUNCH: '午餐', DINNER: '晚餐' }
const mealOrder = ['BREAKFAST', 'LUNCH', 'DINNER']

const sampledCount = computed(() => rows.value.filter(r => r.sampled).length)
const missingCount = computed(() => rows.value.length - sampledCount.value)
const rate = computed(() => rows.value.length
  ? Math.round(sampledCount.value * 10000 / rows.value.length) / 100 : 100)
const activeSamples = computed(() => samples.value.filter(s => s.status !== 'DESTROYED' && s.status !== 'REJECTED'))
const todayInCabinet = computed(() => activeSamples.value.filter(s => s.mealDate === date.value).length)
const priorInCabinet = computed(() => activeSamples.value.filter(s => s.mealDate !== date.value).length)
const overdueInCabinet = computed(() => activeSamples.value.filter(s =>
  s.status === 'EXPIRED' || (s.expireAt && new Date(s.expireAt) <= new Date())).length)

const visibleRows = computed(() => {
  const kw = keyword.value.trim().toLowerCase()
  return rows.value.filter(r => {
    if (mealType.value && r.mealType !== mealType.value) return false
    if (canteenId.value) {
      const w = windows.value.find(x => x.id === r.windowId)
      if (!w || w.canteenId !== canteenId.value) return false
    }
    if (kw) return (r.dishName + ' ' + (r.sampleCode || '')).toLowerCase().includes(kw)
    return true
  })
})

const groupedCanteens = computed(() => {
  const byCanteen = []
  for (const c of canteens.value) {
    if (canteenId.value && c.id !== canteenId.value) continue
    const cs = windows.value.filter(w => w.canteenId === c.id)
    const cw = []
    for (const w of cs) {
      const wRows = visibleRows.value.filter(r => r.windowId === w.id)
      if (!wRows.length) continue
      const meals = mealOrder
        .filter(m => !mealType.value || m === mealType.value)
        .map(m => ({ mealType: m, items: wRows.filter(r => r.mealType === m) }))
        .filter(m => m.items.length)
      const sampled = wRows.filter(r => r.sampled).length
      cw.push({
        window: w, meals,
        total: wRows.length, sampled, missing: wRows.length - sampled,
        rate: Math.round(sampled * 100 / wRows.length)
      })
    }
    if (!cw.length) continue
    const total = cw.reduce((a, b) => a + b.total, 0)
    const sampled = cw.reduce((a, b) => a + b.sampled, 0)
    byCanteen.push({ canteen: c, windows: cw, total, sampled, missing: total - sampled })
  }
  return byCanteen
})

const chipClass = item => item.sampled ? 'chip-sampled'
  : (item.highRisk ? 'chip-risk-missing' : 'chip-missing')
const chipTitle = item => item.sampled
  ? `${item.dishName} · 已留样 ${item.weightG}g · ${item.sampleCode} · ${fmt(item.sampleAt)}`
    + (item.status === 'PENDING_SUPPLEMENT' ? ' · 补录待审' : '')
  : `${item.dishName} · 缺留${item.highRisk ? '（高风险必留）' : ''} · 点击登记`
const fmt = v => v ? String(v).replace('T', ' ').slice(0, 19) : '-'

function onChipClick(item) {
  if (item.sampled) {
    router.push({ path: '/trace', query: { code: item.sampleCode } })
  } else if (can(auth.user?.roleCode, 'SAMPLE_CREATE')) {
    router.push({ path: '/m/register', query: { dishId: item.dishId, mealType: item.mealType, date: date.value } })
  } else {
    ElMessage.warning('当前角色无留样登记权限，仅可查看')
  }
}

async function load() {
  const [r, c, w, s] = await Promise.all([
    http.get('/api/expectations', { params: { date: date.value } }),
    http.get('/api/meta/canteens'),
    http.get('/api/meta/windows'),
    http.get('/api/samples')
  ])
  rows.value = r.data
  canteens.value = c.data
  windows.value = w.data
  samples.value = s.data
}
onMounted(load)
</script>

<style scoped>
.search-input { width: 190px; }
.legend { display: flex; flex-wrap: wrap; gap: 14px; align-items: center; font-size: 12px; color: var(--text-secondary); }
.legend-item { display: inline-flex; align-items: center; gap: 6px; }
.legend-dot { width: 8px; height: 8px; border-radius: 2px; display: inline-block; }
.dot-sampled { background: var(--success); }
.dot-missing { background: var(--warning); }
.summary-text { font-variant-numeric: tabular-nums; }
.summary-text strong { font-weight: 500; }
.cabinet-link { appearance: none; font-family: inherit; font-size: 12px; color: var(--brand);
  background: var(--brand-tint); border: 1px solid #C7D9EA; border-radius: 2px; padding: 3px 8px;
  cursor: pointer; font-variant-numeric: tabular-nums; white-space: nowrap; }
.cabinet-link:hover { border-color: var(--brand); }
.chip-pending { font-size: 11px; color: var(--warning); }

.canteen-section { margin-top: 18px; }
.canteen-section + .canteen-section { padding-top: 18px; border-top: 1px solid var(--border); }
.canteen-title-row { display: flex; align-items: center; gap: 8px; margin-bottom: 10px; }
.canteen-title { font-size: 14px; font-weight: 600; }
.canteen-code { font-size: 12px; color: var(--text-muted); font-family: ui-monospace, SFMono-Regular, Consolas, monospace; }
.canteen-stat { margin-left: auto; font-size: 12px; color: var(--text-secondary); font-variant-numeric: tabular-nums; }
.window-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 12px; }
@media (max-width: 1100px) { .window-grid { grid-template-columns: 1fr; } }

.window-card { border: 1px solid var(--border); border-radius: var(--radius); background: var(--bg-surface); overflow: hidden; }
.window-head { display: flex; align-items: center; justify-content: space-between; gap: 10px; padding: 10px 12px; border-bottom: 1px solid var(--border); }
.window-name-line { display: flex; align-items: center; gap: 8px; min-width: 0; }
.window-name { font-size: 14px; font-weight: 600; }
.window-code { font-size: 11px; color: var(--text-secondary); font-family: ui-monospace, SFMono-Regular, Consolas, monospace; }
.window-count { font-size: 12px; color: var(--success); font-variant-numeric: tabular-nums; white-space: nowrap; }
.window-count.has-missing { color: var(--warning); }
.progress-track { height: 2px; background: var(--border); }
.progress-fill { height: 2px; background: var(--success); }
.meal-row { display: flex; align-items: flex-start; gap: 10px; padding: 9px 12px; border-bottom: 1px solid var(--bg-subtle); }
.meal-row:last-child { border-bottom: none; }
.meal-label { width: 34px; flex-shrink: 0; font-size: 12px; color: var(--text-secondary); padding-top: 4px; }
.meal-items { display: flex; flex-wrap: wrap; gap: 6px; flex: 1; min-width: 0; }
.meal-empty { font-size: 12px; color: var(--text-muted); }
.dish-chip { appearance: none; display: inline-flex; align-items: center; gap: 5px; padding: 4px 8px;
  font-family: inherit; font-size: 12px; line-height: 18px; border-radius: 2px; border: 1px solid transparent;
  cursor: pointer; white-space: nowrap; }
.dish-chip:hover { border-color: var(--border-strong); }
.chip-mark { font-size: 11px; font-weight: 500; }
.chip-name { color: var(--text-primary); }
.chip-sampled { background: var(--success-bg); border-color: #C8E3BA; }
.chip-sampled .chip-mark { color: var(--success); }
.chip-missing { background: var(--warning-bg); border-color: #F2D9A8; }
.chip-missing .chip-mark { color: var(--warning); }
.chip-risk-missing { background: var(--danger-bg); border-color: #F0C4BE; }
.chip-risk-missing .chip-mark, .chip-risk-missing .chip-risk { color: var(--danger); }
.chip-risk { font-size: 11px; }
.empty-note { padding: 32px 12px; text-align: center; color: var(--text-muted); font-size: 13px; }
.panel-note { font-size: 12px; color: var(--text-muted); margin-top: 14px; }
</style>
