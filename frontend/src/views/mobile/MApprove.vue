<template>
  <div>
    <div class="m-card">
      <h2 class="m-card-title">补录留样审批</h2>
      <div class="m-hint">{{ isGlobal ? '事后补录须经审批，原因与审批结论均写入审计链。' : `本餐厅（${auth.canteenName || '已绑定餐厅'}）事后补录留样审批，原因与审批结论均写入审计链。` }}</div>
    </div>
    <div v-if="!canApprove" class="m-card">
      <div class="m-empty">当前角色为只读或现场操作权限，无补录审批权限</div>
    </div>
    <div v-else class="m-card">
      <h2 class="m-card-title">待审批（{{ rows.length }}）</h2>
      <div v-if="!rows.length" class="m-empty">暂无待审批补录</div>
      <div v-for="r in rows" :key="r.sampleCode" class="m-list-item">
        <div class="m-actions" style="margin:0">
          <div class="m-list-title">{{ r.dishName }} <span class="tag tag-info">补录待审批</span></div>
          <span class="m-hint">{{ r.weightG }}g</span>
        </div>
        <div class="m-list-sub">{{ r.sampleCode }}</div>
        <div class="m-list-sub">补录人：{{ r.sampleByName }} · {{ fmt(r.sampleAt) }}</div>
        <div class="m-list-sub">原因：{{ r.supplementReason }}</div>
        <div class="m-field" style="margin-top:8px;margin-bottom:8px">
          <input v-model="notes[r.sampleCode]" class="m-input" placeholder="审批意见（驳回时必填）" />
        </div>
        <div class="m-btn-row">
          <button class="m-btn" @click="submit(r, false)">驳回</button>
          <button class="m-btn m-btn-primary" @click="submit(r, true)">通过</button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import http from '../../api'
import { useAuthStore } from '../../stores/auth'
import { can, isGlobalRole } from '../../utils/permissions'
const auth = useAuthStore()
const isGlobal = isGlobalRole(auth.user?.roleCode)
const canApprove = can(auth.user?.roleCode, 'SAMPLE_APPROVE')
const rows = ref([]), notes = reactive({})
const fmt = v => v ? String(v).replace('T', ' ').slice(0, 19) : '-'
async function load() {
  const res = await http.get('/api/samples', { params: { status: 'PENDING_SUPPLEMENT' } })
  rows.value = res.data
}
async function submit(r, approved) {
  if (!approved && !notes[r.sampleCode]) { ElMessage.warning('驳回时请填写审批意见'); return }
  await http.post(`/api/samples/${r.sampleCode}/approve`, { approved, note: notes[r.sampleCode] || '' })
  ElMessage.success(approved ? '已通过' : '已驳回'); load()
}
onMounted(() => { if (canApprove) load() })
</script>
