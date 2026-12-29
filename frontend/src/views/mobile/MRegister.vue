<template>
  <div>
    <div class="m-card" v-if="created">
      <h2 class="m-card-title">留样登记成功</h2>
      <div class="m-list-title">{{ created.dishName }} · {{ created.weightG }} g</div>
      <div class="m-list-sub">留样码：{{ created.sampleCode }}</div>
      <div class="m-list-sub">留样时间：{{ fmt(created.sampleAt) }}</div>
      <div class="m-list-sub">应销毁时间：{{ fmt(created.expireAt) }}</div>
      <div class="m-list-sub" v-if="created.status === 'PENDING_SUPPLEMENT'">当前状态：补录待审批</div>
      <div class="print-label" id="print-label">
        <div style="font-weight:600;font-size:14px">食品留样标签</div>
        <div>留样码：{{ created.sampleCode }}</div>
        <div>菜品：{{ created.dishName }}　{{ created.weightG }}g</div>
        <div>餐次：{{ created.mealDate }} {{ mealMap[created.mealType] }}</div>
        <div>留样人：{{ created.sampleByName }}　{{ fmt(created.sampleAt) }}</div>
        <div>保存：0~8℃ 冷藏 48 小时</div>
      </div>
      <div class="m-btn-row" style="margin-top:14px">
        <button class="m-btn" @click="printLabel">打印标签</button>
        <router-link :to="{ path: '/trace', query: { code: created.sampleCode } }" class="m-btn m-btn-primary" style="text-align:center;line-height:44px">查看追溯</router-link>
      </div>
      <button class="m-btn m-btn-block" style="margin-top:10px" @click="resetForm">继续登记下一项</button>
    </div>

    <div v-else-if="!canCreate" class="m-card">
      <div class="m-empty">当前角色无留样登记权限，仅可查看</div>
    </div>

    <template v-else-if="canCreate">
      <div class="m-card">
        <h2 class="m-card-title">现场留样登记</h2>
        <div class="m-field">
          <label class="m-label">应留菜品</label>
          <select v-model="form.dishId" class="m-select">
            <option :value="null" disabled>请选择菜品</option>
            <option v-for="e in available" :key="e.dishId" :value="e.dishId">
              {{ e.dishName }} · {{ e.windowName }} · {{ e.sampled ? '已留（可再登记）' : '缺留' }}
            </option>
          </select>
          <div class="m-hint">仅列出当日应留清单中的菜品，避免无计划留样</div>
        </div>
        <div class="m-actions">
          <div class="m-field" style="flex:1">
            <label class="m-label">餐次日期</label>
            <input v-model="form.mealDate" type="date" class="m-input" />
          </div>
          <div class="m-field" style="width:120px">
            <label class="m-label">餐次</label>
            <select v-model="form.mealType" class="m-select">
              <option value="BREAKFAST">早餐</option><option value="LUNCH">午餐</option><option value="DINNER">晚餐</option>
            </select>
          </div>
        </div>
        <div class="m-field">
          <label class="m-label">留样重量（g）</label>
          <input v-model.number="form.weightG" type="number" min="1" step="1" class="m-input" />
          <div class="m-hint">依据《餐饮服务食品安全操作规范》，每品种不少于 125g；低于阈值由服务端直接拦截</div>
        </div>
        <div class="m-field">
          <label class="m-label">留样专柜</label>
          <select v-model="form.cabinetId" class="m-select" @change="form.slotId = freeSlots[0]?.id || null">
            <option v-for="c in cabinets" :key="c.id" :value="c.id">{{ c.name }}（{{ c.minTemp }}~{{ c.maxTemp }}℃）</option>
          </select>
        </div>
        <div class="m-field">
          <label class="m-label">存放格位</label>
          <select v-model="form.slotId" class="m-select">
            <option :value="null" disabled>请选择空闲格位</option>
            <option v-for="s in freeSlots" :key="s.id" :value="s.id">{{ s.code }}</option>
          </select>
          <div class="m-hint">当前可用格位 {{ freeSlots.length }} 个</div>
        </div>
        <div class="m-field">
          <label class="m-label">留样照片（自动生成时间与留样码水印）</label>
          <input type="file" accept="image/*" capture="environment" class="m-input" @change="onPhoto" />
          <img v-if="photoPreview" :src="photoPreview" class="preview" alt="留样照片预览" />
          <div class="m-hint">未拍照时系统自动生成带水印的凭证图，实际使用建议现场拍照</div>
        </div>
        <div class="m-field">
          <label class="m-actions" style="margin:0">
            <span style="font-size:13px;font-weight:500">事后补录</span>
            <input v-model="form.isSupplement" type="checkbox" style="width:18px;height:18px" />
          </label>
          <div v-if="form.isSupplement">
            <input v-model="form.supplementReason" class="m-input" placeholder="请填写补录原因，提交后需安全员审批" />
          </div>
        </div>
        <button class="m-btn m-btn-primary m-btn-block" :disabled="submitting" @click="submit">
          {{ submitting ? '提交中...' : '确认留样登记' }}
        </button>
      </div>
    </template>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import http from '../../api'
import { useAuthStore } from '../../stores/auth'
import { can } from '../../utils/permissions'

const auth = useAuthStore()
const canCreate = can(auth.user?.roleCode, 'SAMPLE_CREATE')
const route = useRoute()
const cabinets = ref([]), slots = ref([]), expectations = ref([]), photoBase64 = ref(''), photoPreview = ref('')
const submitting = ref(false), created = ref(null)
const form = ref({
  dishId: route.query.dishId ? Number(route.query.dishId) : null,
  mealType: route.query.mealType || 'LUNCH',
  mealDate: route.query.date || new Date().toISOString().slice(0, 10),
  weightG: 125, cabinetId: null, slotId: null, isSupplement: false, supplementReason: ''
})
const mealMap = { BREAKFAST: '早餐', LUNCH: '午餐', DINNER: '晚餐' }
const fmt = v => v ? String(v).replace('T', ' ').slice(0, 19) : '-'
const available = computed(() => expectations.value.filter(e => e.mealType === form.value.mealType))
const freeSlots = computed(() => slots.value.filter(s => s.cabinetId === form.value.cabinetId && s.status === 'EMPTY'))

async function load() {
  const [c, s, e] = await Promise.all([
    http.get('/api/meta/cabinets'), http.get('/api/meta/slots'),
    http.get('/api/expectations', { params: { date: form.value.mealDate } })
  ])
  cabinets.value = c.data; slots.value = s.data; expectations.value = e.data
  // 餐厅角色仅会拿到本餐厅专柜；选中项失效时回落到第一个可用专柜
  if (!cabinets.value.some(x => x.id === form.value.cabinetId)) {
    form.value.cabinetId = cabinets.value[0]?.id ?? null
  }
  form.value.slotId = freeSlots.value[0]?.id || null
}
function onPhoto(e) {
  const f = e.target.files?.[0]; if (!f) return
  const reader = new FileReader()
  reader.onload = () => { photoBase64.value = reader.result; photoPreview.value = reader.result }
  reader.readAsDataURL(f)
}
async function submit() {
  if (!form.value.dishId) { ElMessage.warning('请选择应留菜品'); return }
  if (!form.value.cabinetId) { ElMessage.warning('当前餐厅暂无可用留样专柜'); return }
  if (!form.value.slotId) { ElMessage.warning('当前专柜无空闲格位'); return }
  if (form.value.isSupplement && !form.value.supplementReason) { ElMessage.warning('补录须填写原因'); return }
  submitting.value = true
  try {
    const res = await http.post('/api/samples', { ...form.value, photoBase64: photoBase64.value })
    created.value = res.data
    ElMessage.success('留样登记成功')
  } finally { submitting.value = false }
}
function resetForm() { created.value = null; photoBase64.value = ''; photoPreview.value = ''; load() }
function printLabel() { window.print() }
onMounted(() => { if (canCreate) load() })
</script>

<style scoped>
.preview { width: 100%; max-height: 180px; object-fit: cover; margin-top: 8px; border: 1px solid var(--border); border-radius: var(--radius); }
.print-label { display: none; }
@media print {
  body * { visibility: hidden; }
  .print-label, .print-label * { visibility: visible; }
  .print-label { display: block; position: absolute; left: 0; top: 0; width: 90mm; border: 1px solid #000; padding: 8mm; font-size: 12px; line-height: 1.8; }
}
</style>
