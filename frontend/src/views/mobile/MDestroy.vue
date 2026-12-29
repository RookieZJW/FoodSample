<template>
  <div>
    <div v-if="!canDestroy" class="m-card">
      <div class="m-empty">当前角色无销毁权限</div>
    </div>
    <div v-else class="m-card">
      <h2 class="m-card-title">到期留样销毁</h2>
      <div class="m-hint">保存满 48 小时且由非原留样人二次确认后方可销毁，释放格位并写入哈希链存证。</div>
    </div>
    <div v-if="canDestroy" class="m-card">
      <h2 class="m-card-title">待销毁清单（{{ rows.length }}）</h2>
      <div v-if="!rows.length" class="m-empty">当前无到期留样</div>
      <div v-for="r in rows" :key="r.sampleCode" class="m-list-item">
        <div class="m-actions" style="margin:0">
          <div class="m-list-title">{{ r.dishName }} <span :class="r.status === 'EXPIRED' ? 'tag tag-danger' : 'tag tag-warning'">{{ r.status === 'EXPIRED' ? '已超期' : '已到期' }}</span></div>
          <span class="m-hint">{{ r.weightG }}g</span>
        </div>
        <div class="m-list-sub">{{ r.sampleCode }}</div>
        <div class="m-list-sub">原留样人：{{ r.sampleByName }} · 应销毁：{{ fmt(r.expireAt) }}</div>
        <div class="m-actions">
          <span class="m-hint">当前确认人：{{ auth.user?.realName }}</span>
          <button v-if="auth.user?.realName !== r.sampleByName" class="m-btn m-btn-danger" style="min-height:34px;font-size:12px" @click="open(r)">双人复核销毁</button>
          <span v-else class="m-hint">须由其他人员复核</span>
        </div>
      </div>
    </div>

    <div v-if="current" class="m-card">
      <h2 class="m-card-title">销毁确认：{{ current.sampleCode }}</h2>
      <div class="m-list-sub">菜品：{{ current.dishName }} · 原留样人：{{ current.sampleByName }}</div>
      <div class="m-field" style="margin-top:12px">
        <label class="m-label">销毁凭证照片（可选，自动生成水印）</label>
        <input type="file" accept="image/*" capture="environment" class="m-input" @change="onPhoto" />
      </div>
      <div class="m-btn-row">
        <button class="m-btn" @click="current = null">取消</button>
        <button class="m-btn m-btn-danger" :disabled="submitting" @click="confirm">{{ submitting ? '提交中...' : '确认销毁' }}</button>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import http from '../../api'
import { useAuthStore } from '../../stores/auth'
import { can } from '../../utils/permissions'
const auth = useAuthStore()
const canDestroy = can(auth.user?.roleCode, 'SAMPLE_DESTROY')
const rows = ref([]), current = ref(null), photoBase64 = ref(''), submitting = ref(false)
const fmt = v => v ? String(v).replace('T', ' ').slice(0, 19) : '-'
async function load() {
  const res = await http.get('/api/samples')
  rows.value = res.data.filter(r => (r.status === 'EXPIRED' || r.status === 'IN_CABINET')
    && new Date(r.expireAt.replace(' ', 'T')) <= new Date())
}
function open(r) { current.value = r; photoBase64.value = '' }
function onPhoto(e) {
  const f = e.target.files?.[0]; if (!f) return
  const reader = new FileReader(); reader.onload = () => { photoBase64.value = reader.result }; reader.readAsDataURL(f)
}
async function confirm() {
  submitting.value = true
  try {
    await http.post(`/api/samples/${current.value.sampleCode}/destroy`, { photoBase64: photoBase64.value })
    ElMessage.success('销毁完成，格位已释放'); current.value = null; load()
  } finally { submitting.value = false }
}
onMounted(() => { if (canDestroy) load() })
</script>
