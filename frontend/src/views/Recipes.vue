<template>
  <div>
    <div class="page-head">
      <div>
        <h1 class="page-title">菜谱管理</h1>
        <p class="page-subtitle">先确定窗口「能卖什么」，再安排每天「实际做什么」；每日排餐是应留清单的计算依据</p>
      </div>
      <span class="perm-hint">{{ permHint }}</span>
    </div>

    <!-- 两层模型的顺序说明，点击可直接进入对应环节 -->
    <section class="panel flow-panel">
      <div class="flow-steps">
        <button type="button" class="flow-step" :class="{ active: mode === 'pool' }" @click="mode = 'pool'">
          <span class="step-index">1</span>
          <span class="step-body">
            <span class="step-title">窗口固定售卖菜品</span>
            <span class="step-desc">定义每个窗口、每餐允许售卖的范围（长期规则）</span>
          </span>
        </button>
        <span class="flow-arrow" aria-hidden="true">→</span>
        <button type="button" class="flow-step" :class="{ active: mode === 'recipe' }" @click="mode = 'recipe'">
          <span class="step-index">2</span>
          <span class="step-body">
            <span class="step-title">每日排餐</span>
            <span class="step-desc">从固定范围内勾选当天实际供应的菜品</span>
          </span>
        </button>
        <span class="flow-arrow" aria-hidden="true">→</span>
        <button type="button" class="flow-step" @click="router.push('/expectations')">
          <span class="step-index">3</span>
          <span class="step-body">
            <span class="step-title">应留清单自动推导</span>
            <span class="step-desc">按排餐结果与留样规则实时比对，生成缺留项</span>
          </span>
        </button>
      </div>
    </section>

    <!-- 模式切换 -->
    <div class="mode-bar">
      <div class="mode-tabs">
        <button type="button" class="mode-tab" :class="{ active: mode === 'recipe' }" @click="mode = 'recipe'">每日排餐</button>
        <button type="button" class="mode-tab" :class="{ active: mode === 'pool' }" @click="mode = 'pool'">固定售卖菜品</button>
      </div>
      <span v-if="dirty" class="dirty-flag">有未保存修改</span>
    </div>

    <!-- 模式一：每日排餐 -->
    <section v-if="mode === 'recipe'" class="panel editor-panel" v-loading="loading">
      <div class="editor-layout">
        <aside class="selector-col">
          <div class="selector-head">
            <span class="selector-label">排餐日期</span>
            <el-date-picker v-model="recipeDate" type="date" value-format="YYYY-MM-DD"
                            size="small" style="width:100%" :clearable="false" />
          </div>

          <div class="selector-head">
            <span class="selector-label">选择窗口</span>
          </div>
          <div class="canteen-block" v-for="c in canteens" :key="c.id">
            <div class="canteen-head">{{ c.name }}<span class="canteen-code">{{ c.code }}</span></div>
            <button v-for="w in windowsOfCanteen(c.id)" :key="w.id" type="button"
                    class="window-item" :class="{ active: selectedWindowId === w.id }"
                    @click="selectedWindowId = w.id">
              <span class="window-item-name">{{ w.name }}</span>
              <span class="window-item-code">{{ w.code }}</span>
            </button>
          </div>

          <div class="selector-head">
            <span class="selector-label">选择餐次</span>
          </div>
          <div class="meal-switch">
            <button v-for="m in mealOrder" :key="m" type="button"
                    class="meal-btn" :class="{ active: selectedMeal === m }"
                    @click="selectedMeal = m">
              <span>{{ mealMap[m] }}</span>
              <span class="meal-btn-count">{{ recipeDishIds.length }} 道</span>
            </button>
          </div>
        </aside>

        <div class="work-col">
          <div class="work-head">
            <div class="work-title-line">
              <h2 class="work-title">{{ recipeDate }} · {{ canteenName(selectedCanteenId) }} · {{ selectedWindowName }} · {{ mealMap[selectedMeal] }}</h2>
              <span class="tag" :class="currentRecipe ? 'tag-success' : 'tag-muted'">
                {{ currentRecipe ? '已发布' : '尚未排餐' }}
              </span>
            </div>
            <div class="work-actions">
              <el-button size="small" :disabled="!canEdit" @click="selectAllRecipe">全选固定池</el-button>
              <el-button size="small" :disabled="!canEdit" @click="recipeDishIds = []">清空已排</el-button>
              <el-button type="primary" size="small" :disabled="!canEdit" :loading="saving" @click="saveRecipe">保存排餐</el-button>
            </div>
          </div>

          <div class="stat-strip">
            <span>固定可售 <strong>{{ poolDishes.length }}</strong> 道</span>
            <span class="strip-sep"></span>
            <span>今日已排 <strong>{{ recipeDishIds.length }}</strong> 道</span>
            <span class="strip-sep"></span>
            <span>其中高风险 <strong>{{ selectedDishStats.highRisk }}</strong> · 免留主食 <strong>{{ selectedDishStats.exempt }}</strong></span>
          </div>

          <div class="dish-block">
            <div class="block-head">
              <span class="block-title">已排菜品</span>
              <span class="block-count">{{ recipeDishIds.length }}</span>
              <span class="block-hint">按固定池范围勾选，点击 × 可移除</span>
            </div>
            <div v-if="!selectedRecipeDishes.length" class="block-empty">尚未选择菜品，请从下方「固定池可选菜品」中点选</div>
            <div v-else class="chip-list">
              <span v-for="d in selectedRecipeDishes" :key="d.id" class="selected-chip">
                <span class="chip-name">{{ d.name }}</span>
                <span v-if="d.isHighRisk" class="tag tag-danger">高风险</span>
                <span v-if="!d.mustSample" class="tag tag-info">免留</span>
                <button v-if="canEdit" type="button" class="chip-remove" :title="'移除 ' + d.name" @click="removeRecipeDish(d.id)">×</button>
              </span>
            </div>
          </div>

          <div class="dish-block">
            <div class="block-head">
              <span class="block-title">固定池可选菜品</span>
              <span class="block-count">{{ poolDishes.length }}</span>
              <el-input v-model="recipeKeyword" placeholder="搜索菜名或编码" clearable size="small" class="block-search" />
            </div>
            <div v-if="!filteredPool.length" class="block-empty">
              {{ poolDishes.length ? '没有匹配的菜品' : '该窗口此餐次尚未配置固定售卖菜品，请先到「固定售卖菜品」中配置' }}
            </div>
            <div v-else class="picker-list">
              <button v-for="d in filteredPool" :key="d.id" type="button"
                      class="picker-item" :class="{ picked: recipeDishIds.includes(d.id) }"
                      :disabled="!canEdit" @click="toggleRecipeDish(d.id)">
                <span class="picker-check">{{ recipeDishIds.includes(d.id) ? '✓' : '+' }}</span>
                <span class="picker-code">{{ d.code }}</span>
                <span class="picker-name">{{ d.name }}</span>
                <span class="tag tag-muted">{{ d.category }}</span>
                <span v-if="d.isHighRisk" class="tag tag-danger">高风险</span>
                <span v-if="!d.mustSample" class="tag tag-info">免留</span>
              </button>
            </div>
          </div>

          <p class="work-note">保存后，系统按「需留样菜品」规则同步更新 {{ recipeDate }} 应留清单；已经生成的留样记录不受影响。</p>
        </div>
      </div>
    </section>

    <!-- 模式二：固定售卖菜品 -->
    <section v-else class="panel editor-panel" v-loading="loading">
      <div class="editor-layout">
        <aside class="selector-col">
          <div class="selector-head"><span class="selector-label">选择窗口</span></div>
          <div class="canteen-block" v-for="c in canteens" :key="c.id">
            <div class="canteen-head">{{ c.name }}<span class="canteen-code">{{ c.code }}</span></div>
            <button v-for="w in windowsOfCanteen(c.id)" :key="w.id" type="button"
                    class="window-item" :class="{ active: poolWindowId === w.id }"
                    @click="poolWindowId = w.id">
              <span class="window-item-name">{{ w.name }}</span>
              <span class="window-item-code">{{ w.code }}</span>
            </button>
          </div>

          <div class="selector-head"><span class="selector-label">选择餐次</span></div>
          <div class="meal-switch">
            <button v-for="m in mealOrder" :key="m" type="button"
                    class="meal-btn" :class="{ active: poolMeal === m }"
                    @click="poolMeal = m">
              <span>{{ mealMap[m] }}</span>
              <span class="meal-btn-count">{{ poolDishIds.length }} 道</span>
            </button>
          </div>
        </aside>

        <div class="work-col">
          <div class="work-head">
            <div class="work-title-line">
              <h2 class="work-title">{{ canteenName(poolCanteenId) }} · {{ poolWindowName }} · {{ mealMap[poolMeal] }}固定售卖菜品</h2>
              <span class="tag tag-info">固定池 {{ poolDishIds.length }} 道</span>
            </div>
            <div class="work-actions">
              <el-button size="small" :disabled="!canEdit" @click="poolDishIds = []">清空</el-button>
              <el-button type="primary" size="small" :disabled="!canEdit" :loading="saving" @click="savePool">保存固定池</el-button>
            </div>
          </div>

          <div class="scope-note">
            此处定义该窗口在此餐次<strong>允许售卖</strong>的菜品范围，每日排餐只能从中选择。保存后会自动清理当天及以后超出范围的排餐，历史餐次与已产生留样不受影响。
          </div>

          <div class="dish-block">
            <div class="block-head">
              <span class="block-title">当前固定池</span>
              <span class="block-count">{{ poolDishIds.length }}</span>
              <span class="block-hint">点击 × 移出固定池</span>
            </div>
            <div v-if="!selectedPoolDishes.length" class="block-empty">固定池为空，请从下方菜品库添加</div>
            <div v-else class="chip-list">
              <span v-for="d in selectedPoolDishes" :key="d.id" class="selected-chip in-pool">
                <span class="chip-code">{{ d.code }}</span>
                <span class="chip-name">{{ d.name }}</span>
                <span class="tag tag-muted">{{ d.category }}</span>
                <span v-if="d.isHighRisk" class="tag tag-danger">高风险</span>
                <span v-if="!d.mustSample" class="tag tag-info">免留</span>
                <button v-if="canEdit" type="button" class="chip-remove" :title="'移出 ' + d.name" @click="removePoolDish(d.id)">×</button>
              </span>
            </div>
          </div>

          <div class="dish-block">
            <div class="block-head">
              <span class="block-title">菜品库</span>
              <span class="block-count">{{ allDishes.length }}</span>
              <el-input v-model="poolKeyword" placeholder="搜索菜名或编码" clearable size="small" class="block-search" />
              <el-select v-model="poolCategory" placeholder="全部分类" clearable size="small" style="width:120px">
                <el-option v-for="c in categories" :key="c" :label="c" :value="c" />
              </el-select>
            </div>
            <div v-if="!filteredAllDishes.length" class="block-empty">没有匹配的菜品</div>
            <div v-else class="picker-list">
              <button v-for="d in filteredAllDishes" :key="d.id" type="button"
                      class="picker-item" :class="{ picked: poolDishIds.includes(d.id) }"
                      :disabled="!canEdit" @click="togglePoolDish(d.id)">
                <span class="picker-check">{{ poolDishIds.includes(d.id) ? '✓' : '+' }}</span>
                <span class="picker-code">{{ d.code }}</span>
                <span class="picker-name">{{ d.name }}</span>
                <span class="tag tag-muted">{{ d.category }}</span>
                <span v-if="d.isHighRisk" class="tag tag-danger">高风险</span>
                <span v-if="!d.mustSample" class="tag tag-info">免留</span>
              </button>
            </div>
          </div>
        </div>
      </div>
    </section>

    <!-- 当日排餐总览：按窗口 × 餐次平铺，点击直接编辑 -->
    <section class="panel overview-panel">
      <div class="overview-head">
        <div>
          <h2 class="panel-title" style="margin:0;padding:0;border:none">当日排餐总览</h2>
          <p class="overview-sub">按窗口与餐次查看 {{ recipeDate }} 已排菜品，点击任一餐次可直接进入编辑</p>
        </div>
        <span class="overview-stat">已排 {{ publishedMealCount }} / {{ totalMealCount }} 餐次 · 共 {{ overviewDishCount }} 道次</span>
      </div>
      <div v-if="!overviewWindows.length" class="block-empty">当前日期没有窗口数据</div>
      <div v-for="c in canteens" :key="c.id" class="overview-canteen">
        <div class="overview-canteen-title">{{ c.name }}<span class="canteen-code">{{ c.code }}</span></div>
        <div class="overview-grid">
          <div v-for="w in windowsOfCanteen(c.id)" :key="w.id" class="overview-card">
            <div class="overview-card-head">
              <span class="overview-window">{{ w.name }}</span>
              <span class="window-item-code">{{ w.code }}</span>
            </div>
            <div v-for="m in mealOrder" :key="m" class="overview-meal">
              <span class="overview-meal-label">{{ mealMap[m] }}</span>
              <div class="overview-meal-body">
                <template v-if="overviewDishes(w.id, m).length">
                  <span v-for="d in overviewDishes(w.id, m).slice(0, 6)" :key="d.id" class="overview-chip">{{ d.name }}</span>
                  <span v-if="overviewDishes(w.id, m).length > 6" class="overview-more">等 {{ overviewDishes(w.id, m).length }} 道</span>
                </template>
                <span v-else class="overview-none">未排餐</span>
              </div>
              <button type="button" class="overview-edit" @click="editCell(w.id, m)">编辑</button>
            </div>
          </div>
        </div>
      </div>
    </section>
  </div>
</template>

<script setup>
import { ref, computed, watch, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import http from '../api'
import { useAuthStore } from '../stores/auth'
import { ROLE_MATRIX } from '../utils/permissions'

const auth = useAuthStore()
const router = useRouter()
const canEdit = computed(() => ['ADMIN', 'MANAGER'].includes(auth.user?.roleCode))
const permHint = computed(() => {
  const label = ROLE_MATRIX[auth.user?.roleCode]?.label || '用户'
  return canEdit.value ? label + ' · 可维护固定菜品与每日排餐' : label + ' · 菜谱只读'
})

const mealMap = { BREAKFAST: '早餐', LUNCH: '午餐', DINNER: '晚餐' }
const mealOrder = ['BREAKFAST', 'LUNCH', 'DINNER']
const today = new Date()
const todayStr = `${today.getFullYear()}-${String(today.getMonth() + 1).padStart(2, '0')}-${String(today.getDate()).padStart(2, '0')}`

const mode = ref('recipe')
const loading = ref(false), saving = ref(false)
const canteens = ref([]), windows = ref([]), dishes = ref([]), recipes = ref([]), itemsByRecipe = ref({})
const bindings = ref([])

const recipeDate = ref(todayStr)
const selectedWindowId = ref(null)
const selectedMeal = ref('LUNCH')
const recipeDishIds = ref([])
const recipeKeyword = ref('')

const poolWindowId = ref(null)
const poolMeal = ref('LUNCH')
const poolDishIds = ref([])
const poolKeyword = ref(''), poolCategory = ref('')

const allDishes = computed(() => dishes.value.filter(d => d.status === 'ACTIVE'))
const categories = computed(() => [...new Set(allDishes.value.map(d => d.category))].sort())
const dishById = computed(() => {
  const m = {}
  for (const d of dishes.value) m[d.id] = d
  return m
})
const windowsOfCanteen = id => windows.value.filter(w => w.canteenId === id)
const canteenName = id => canteens.value.find(c => c.id === id)?.name || '-'
const selectedWindow = computed(() => windows.value.find(w => w.id === selectedWindowId.value))
const selectedCanteenId = computed(() => selectedWindow.value?.canteenId)
const selectedWindowName = computed(() => selectedWindow.value?.name || '-')
const poolWindow = computed(() => windows.value.find(w => w.id === poolWindowId.value))
const poolCanteenId = computed(() => poolWindow.value?.canteenId)
const poolWindowName = computed(() => poolWindow.value?.name || '-')
const overviewWindows = computed(() => windows.value.filter(w => canteens.value.some(c => c.id === w.canteenId)))

const bindingIds = computed(() => bindings.value
  .filter(b => b.windowId === selectedWindowId.value && b.mealType === selectedMeal.value)
  .map(b => b.dishId))
const poolDishes = computed(() => bindingIds.value
  .map(id => dishById.value[id])
  .filter(d => d && d.status === 'ACTIVE')
  .sort((a, b) => String(a.code).localeCompare(String(b.code))))
const filteredPool = computed(() => {
  const kw = recipeKeyword.value.trim().toLowerCase()
  return kw ? poolDishes.value.filter(d => (d.name + ' ' + d.code).toLowerCase().includes(kw)) : poolDishes.value
})
const currentRecipe = computed(() => recipes.value.find(r =>
  r.recipeDate === recipeDate.value && r.windowId === selectedWindowId.value && r.mealType === selectedMeal.value))
const selectedRecipeDishes = computed(() => recipeDishIds.value
  .map(id => dishById.value[id]).filter(Boolean)
  .sort((a, b) => String(a.code).localeCompare(String(b.code))))
const selectedDishStats = computed(() => ({
  highRisk: selectedRecipeDishes.value.filter(d => d.isHighRisk).length,
  exempt: selectedRecipeDishes.value.filter(d => !d.mustSample).length
}))

const selectedPoolDishes = computed(() => poolDishIds.value
  .map(id => dishById.value[id]).filter(Boolean)
  .sort((a, b) => String(a.code).localeCompare(String(b.code))))
const filteredAllDishes = computed(() => {
  const kw = poolKeyword.value.trim().toLowerCase()
  return allDishes.value.filter(d => {
    if (poolCategory.value && d.category !== poolCategory.value) return false
    return !kw || (d.name + ' ' + d.code).toLowerCase().includes(kw)
  })
})

const dirty = computed(() => {
  const savedRecipe = currentRecipe.value ? (itemsByRecipe.value[currentRecipe.value.id] || []).map(i => i.dishId) : []
  const savedPool = bindings.value
    .filter(b => b.windowId === poolWindowId.value && b.mealType === poolMeal.value)
    .map(b => b.dishId)
  return sameSet(recipeDishIds.value, savedRecipe) === false || sameSet(poolDishIds.value, savedPool) === false
})
function sameSet(a, b) {
  if (a.length !== b.length) return false
  const s = new Set(b)
  return a.every(x => s.has(x))
}

const recipeById = computed(() => {
  const m = {}
  for (const r of recipes.value) {
    if (r.recipeDate === recipeDate.value) m[`${r.windowId}|${r.mealType}`] = r
  }
  return m
})
function overviewDishes(windowId, mealType) {
  const r = recipeById.value[`${windowId}|${mealType}`]
  return r ? (itemsByRecipe.value[r.id] || []).map(i => dishById.value[i.dishId]).filter(Boolean) : []
}
const publishedMealCount = computed(() => Object.keys(recipeById.value).length)
const totalMealCount = computed(() => windows.value.length * mealOrder.length)
const overviewDishCount = computed(() => windows.value.reduce((sum, w) =>
  sum + mealOrder.reduce((s, m) => s + overviewDishes(w.id, m).length, 0), 0))

async function loadMeta() {
  const [c, w, d] = await Promise.all([
    http.get('/api/meta/canteens'), http.get('/api/meta/windows'), http.get('/api/meta/dishes')
  ])
  canteens.value = c.data; windows.value = w.data; dishes.value = d.data
  if (!windows.value.some(x => x.id === selectedWindowId.value)) selectedWindowId.value = windows.value[0]?.id ?? null
  if (!windows.value.some(x => x.id === poolWindowId.value)) poolWindowId.value = windows.value[0]?.id ?? null
}
async function loadBindings() {
  bindings.value = (await http.get('/api/window-dishes')).data
}
async function loadRecipes() {
  const r = await http.get('/api/recipes')
  recipes.value = r.data
  const map = {}
  await Promise.all(r.data.map(async recipe => {
    const items = await http.get(`/api/recipes/${recipe.id}/items`)
    map[recipe.id] = items.data
  }))
  itemsByRecipe.value = map
}
function syncRecipeDraft() {
  const r = currentRecipe.value
  recipeDishIds.value = r ? (itemsByRecipe.value[r.id] || []).map(i => i.dishId) : []
}
function syncPoolDraft() {
  poolDishIds.value = bindings.value
    .filter(b => b.windowId === poolWindowId.value && b.mealType === poolMeal.value)
    .map(b => b.dishId)
}
async function loadAll() {
  loading.value = true
  try {
    await loadMeta()
    await Promise.all([loadBindings(), loadRecipes()])
    syncRecipeDraft()
    syncPoolDraft()
  } finally { loading.value = false }
}

watch([recipeDate, selectedWindowId, selectedMeal], () => {
  recipeKeyword.value = ''
  syncRecipeDraft()
})
watch([poolWindowId, poolMeal], () => {
  poolKeyword.value = ''
  poolCategory.value = ''
  syncPoolDraft()
})

function toggleRecipeDish(id) {
  if (!canEdit.value) return
  recipeDishIds.value = recipeDishIds.value.includes(id)
    ? recipeDishIds.value.filter(x => x !== id)
    : [...recipeDishIds.value, id]
}
function removeRecipeDish(id) { toggleRecipeDish(id) }
function selectAllRecipe() { recipeDishIds.value = poolDishes.value.map(d => d.id) }

function togglePoolDish(id) {
  if (!canEdit.value) return
  poolDishIds.value = poolDishIds.value.includes(id)
    ? poolDishIds.value.filter(x => x !== id)
    : [...poolDishIds.value, id]
}
function removePoolDish(id) { togglePoolDish(id) }

function editCell(windowId, mealType) {
  selectedWindowId.value = windowId
  selectedMeal.value = mealType
  mode.value = 'recipe'
  window.scrollTo({ top: 0, behavior: 'smooth' })
}

async function saveRecipe() {
  if (!recipeDishIds.value.length) { ElMessage.warning('请至少选择一个菜品'); return }
  saving.value = true
  try {
    await http.post('/api/recipes', {
      recipeDate: recipeDate.value,
      canteenId: selectedCanteenId.value,
      windowId: selectedWindowId.value,
      mealType: selectedMeal.value,
      dishIds: recipeDishIds.value
    })
    ElMessage.success('排餐已保存，应留清单同步更新')
    await loadRecipes()
    syncRecipeDraft()
  } finally { saving.value = false }
}
async function savePool() {
  saving.value = true
  try {
    const res = await http.put('/api/window-dishes', {
      windowId: poolWindowId.value,
      mealType: poolMeal.value,
      dishIds: poolDishIds.value
    })
    ElMessage.success(`固定池已保存（${res.data.count} 项）` +
      (res.data.prunedRecipeItems ? `，同步清理未来餐次菜品 ${res.data.prunedRecipeItems} 项` : ''))
    await loadAll()
  } finally { saving.value = false }
}
onMounted(loadAll)
</script>

<style scoped>
.perm-hint { font-size: 12px; color: var(--text-secondary); border: 1px solid var(--border); background: var(--bg-subtle); padding: 5px 10px; border-radius: var(--radius); }

.flow-panel { padding: 14px 20px; margin-bottom: 14px; }
.flow-steps { display: flex; align-items: center; gap: 12px; }
.flow-step { appearance: none; display: flex; align-items: center; gap: 10px; flex: 1; min-width: 0;
  font-family: inherit; text-align: left; background: var(--bg-subtle); border: 1px solid var(--border);
  border-radius: var(--radius); padding: 10px 12px; cursor: pointer; color: var(--text-primary); }
.flow-step:hover { border-color: var(--border-strong); }
.flow-step.active { background: var(--brand-tint); border-color: #C7D9EA; }
.step-index { width: 24px; height: 24px; flex-shrink: 0; display: inline-flex; align-items: center; justify-content: center;
  font-size: 12px; font-weight: 600; color: var(--brand); background: var(--bg-surface); border: 1px solid #C7D9EA; border-radius: 2px; }
.step-body { display: flex; flex-direction: column; min-width: 0; }
.step-title { font-size: 13px; font-weight: 600; }
.step-desc { font-size: 12px; color: var(--text-secondary); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.flow-arrow { color: var(--text-muted); font-size: 14px; flex-shrink: 0; }

.mode-bar { display: flex; align-items: center; justify-content: space-between; margin-bottom: 10px; }
.mode-tabs { display: inline-flex; background: var(--bg-surface); border: 1px solid var(--border); border-radius: var(--radius); padding: 3px; }
.mode-tab { appearance: none; font-family: inherit; font-size: 13px; padding: 6px 16px; border: none; background: transparent;
  color: var(--text-secondary); border-radius: 2px; cursor: pointer; }
.mode-tab.active { background: var(--brand); color: #fff; }
.dirty-flag { font-size: 12px; color: var(--warning); }

.editor-layout { display: grid; grid-template-columns: 224px minmax(0, 1fr); gap: 20px; align-items: start; }
.selector-col { border-right: 1px solid var(--border); padding-right: 16px; }
.selector-head { margin-bottom: 8px; }
.selector-head + .canteen-block { margin-top: 0; }
.selector-label { display: block; font-size: 12px; color: var(--text-secondary); font-weight: 500; margin-bottom: 6px; }
.canteen-block { margin: 14px 0; }
.canteen-head { font-size: 12px; font-weight: 600; color: var(--text-secondary); padding: 2px 0 6px;
  display: flex; align-items: center; justify-content: space-between; }
.canteen-code { font-size: 11px; color: var(--text-muted); font-family: ui-monospace, SFMono-Regular, Consolas, monospace; font-weight: 400; }
.window-item { appearance: none; width: 100%; display: flex; align-items: center; justify-content: space-between; gap: 6px;
  font-family: inherit; font-size: 13px; text-align: left; padding: 8px 10px; margin-bottom: 4px;
  background: var(--bg-surface); border: 1px solid var(--border); border-radius: var(--radius); cursor: pointer; color: var(--text-primary); }
.window-item:hover { border-color: var(--border-strong); }
.window-item.active { background: var(--brand-tint); border-color: #C7D9EA; color: var(--brand); font-weight: 500; }
.window-item-name { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.window-item-code { font-size: 11px; color: var(--text-muted); font-family: ui-monospace, SFMono-Regular, Consolas, monospace; }
.meal-switch { display: flex; flex-direction: column; gap: 4px; }
.meal-btn { appearance: none; display: flex; align-items: center; justify-content: space-between;
  font-family: inherit; font-size: 13px; padding: 8px 10px; background: var(--bg-surface);
  border: 1px solid var(--border); border-radius: var(--radius); cursor: pointer; color: var(--text-primary); }
.meal-btn:hover { border-color: var(--border-strong); }
.meal-btn.active { background: var(--brand-tint); border-color: #C7D9EA; color: var(--brand); font-weight: 500; }
.meal-btn-count { font-size: 12px; color: var(--text-secondary); font-variant-numeric: tabular-nums; }

.work-col { min-width: 0; }
.work-head { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 10px; }
.work-title-line { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.work-title { font-size: 16px; font-weight: 600; margin: 0; }
.work-actions { display: flex; gap: 8px; }
.stat-strip { display: flex; flex-wrap: wrap; align-items: center; gap: 10px; margin: 12px 0 16px;
  font-size: 12px; color: var(--text-secondary); background: var(--bg-subtle); border: 1px solid var(--border);
  border-radius: var(--radius); padding: 8px 12px; font-variant-numeric: tabular-nums; }
.stat-strip strong { color: var(--text-primary); font-weight: 600; }
.strip-sep { width: 1px; height: 12px; background: var(--border); }
.scope-note { font-size: 12px; color: var(--text-secondary); background: var(--bg-subtle);
  border: 1px solid var(--border); border-radius: var(--radius); padding: 9px 12px; margin-bottom: 16px; }
.work-note { font-size: 12px; color: var(--text-muted); margin: 14px 0 0; }

.dish-block { border: 1px solid var(--border); border-radius: var(--radius); margin-bottom: 14px; }
.block-head { display: flex; flex-wrap: wrap; align-items: center; gap: 8px; padding: 10px 12px;
  border-bottom: 1px solid var(--border); background: var(--bg-subtle); }
.block-title { font-size: 13px; font-weight: 600; }
.block-count { font-size: 11px; color: var(--text-secondary); background: var(--bg-surface);
  border: 1px solid var(--border); border-radius: 2px; padding: 1px 6px; font-variant-numeric: tabular-nums; }
.block-hint { font-size: 12px; color: var(--text-muted); margin-left: 4px; }
.block-search { width: 170px; margin-left: auto; }
.block-empty { padding: 22px 12px; text-align: center; font-size: 13px; color: var(--text-muted); }

.chip-list { display: flex; flex-wrap: wrap; gap: 6px; padding: 12px; }
.selected-chip { display: inline-flex; align-items: center; gap: 6px; padding: 5px 8px; font-size: 12px;
  background: var(--bg-surface); border: 1px solid var(--border-strong); border-radius: 2px; }
.selected-chip.in-pool { background: var(--brand-tint); border-color: #C7D9EA; }
.chip-code { font-size: 11px; color: var(--text-muted); font-family: ui-monospace, SFMono-Regular, Consolas, monospace; }
.chip-name { font-size: 12px; color: var(--text-primary); font-weight: 500; }
.chip-remove { appearance: none; border: none; background: transparent; color: var(--text-muted);
  font-size: 15px; line-height: 14px; padding: 0 0 0 2px; cursor: pointer; }
.chip-remove:hover { color: var(--danger); }

.picker-list { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 6px; padding: 12px;
  max-height: 340px; overflow-y: auto; }
.picker-item { appearance: none; display: flex; align-items: center; gap: 7px; min-width: 0;
  font-family: inherit; font-size: 12px; text-align: left; padding: 7px 9px;
  background: var(--bg-surface); border: 1px solid var(--border); border-radius: 2px; cursor: pointer; color: var(--text-primary); }
.picker-item:hover:not(:disabled) { border-color: var(--border-strong); }
.picker-item:disabled { cursor: default; }
.picker-item.picked { background: var(--brand-tint); border-color: #C7D9EA; }
.picker-check { width: 16px; height: 16px; flex-shrink: 0; display: inline-flex; align-items: center; justify-content: center;
  font-size: 11px; color: var(--text-muted); border: 1px solid var(--border-strong); border-radius: 2px; }
.picker-item.picked .picker-check { background: var(--brand); border-color: var(--brand); color: #fff; }
.picker-code { font-size: 11px; color: var(--text-muted); font-family: ui-monospace, SFMono-Regular, Consolas, monospace; flex-shrink: 0; }
.picker-name { flex: 1 1 auto; min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.picker-item .tag { font-size: 11px; padding: 1px 5px; line-height: 16px; }

.overview-panel { margin-top: 16px; }
.overview-head { display: flex; flex-wrap: wrap; align-items: flex-start; justify-content: space-between; gap: 10px;
  padding-bottom: 12px; border-bottom: 1px solid var(--border); }
.overview-sub { font-size: 12px; color: var(--text-secondary); margin: 4px 0 0; }
.overview-stat { font-size: 12px; color: var(--text-secondary); font-variant-numeric: tabular-nums; }
.overview-canteen { margin-top: 16px; }
.overview-canteen-title { font-size: 13px; font-weight: 600; margin-bottom: 8px; display: flex; align-items: center; gap: 8px; }
.overview-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 12px; }
.overview-card { border: 1px solid var(--border); border-radius: var(--radius); background: var(--bg-surface); }
.overview-card-head { display: flex; align-items: center; gap: 8px; padding: 9px 12px; border-bottom: 1px solid var(--border); }
.overview-window { font-size: 13px; font-weight: 600; }
.overview-meal { display: flex; align-items: flex-start; gap: 10px; padding: 8px 12px; border-bottom: 1px solid var(--bg-subtle); }
.overview-meal:last-child { border-bottom: none; }
.overview-meal-label { width: 30px; flex-shrink: 0; font-size: 12px; color: var(--text-secondary); padding-top: 3px; }
.overview-meal-body { flex: 1; min-width: 0; display: flex; flex-wrap: wrap; gap: 4px; }
.overview-chip { font-size: 12px; padding: 2px 7px; background: var(--bg-subtle); border: 1px solid var(--border);
  border-radius: 2px; color: var(--text-primary); white-space: nowrap; }
.overview-more, .overview-none { font-size: 12px; color: var(--text-muted); padding-top: 3px; }
.overview-edit { appearance: none; font-family: inherit; font-size: 12px; color: var(--brand);
  background: transparent; border: none; cursor: pointer; padding: 2px 0; flex-shrink: 0; }
.overview-edit:hover { text-decoration: underline; }

@media (max-width: 1100px) {
  .flow-steps { flex-direction: column; align-items: stretch; }
  .flow-arrow { display: none; }
  .editor-layout { grid-template-columns: 1fr; }
  .selector-col { border-right: none; border-bottom: 1px solid var(--border); padding-right: 0; padding-bottom: 14px; }
  .picker-list, .overview-grid { grid-template-columns: 1fr; }
}
</style>
