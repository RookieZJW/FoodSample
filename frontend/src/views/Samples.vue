<template>
  <div>
    <div class="page-head">
      <div><h1 class="page-title">留样台账</h1><p class="page-subtitle">{{ isGlobal ? '留样记录、双人销毁、补录审批与监管台账导出' : '本餐厅留样记录、双人销毁与补录审批' }}</p></div>
      <el-button v-if="can(auth.user?.roleCode, 'REPORT_EXPORT')" type="primary" :loading="exporting" @click="exportExcel">导出台账 Excel</el-button>
    </div>
    <section class="panel">
      <div class="filter-bar">
        <el-date-picker v-model="date" type="date" clearable value-format="YYYY-MM-DD" placeholder="餐次日期" style="width:150px" @change="load" />
        <el-select v-model="mealType" clearable placeholder="餐次" style="width:120px" @change="load">
          <el-option label="早餐" value="BREAKFAST" /><el-option label="午餐" value="LUNCH" /><el-option label="晚餐" value="DINNER" />
        </el-select>
        <el-select v-model="status" clearable placeholder="状态" style="width:140px" @change="load">
          <el-option label="在柜保存" value="IN_CABINET" /><el-option label="补录待审批" value="PENDING_SUPPLEMENT" />
          <el-option label="已销毁" value="DESTROYED" /><el-option label="超期未销毁" value="EXPIRED" /><el-option label="补录驳回" value="REJECTED" />
        </el-select>
        <el-input v-model="keyword" placeholder="菜品或留样码" clearable style="width:180px" @keyup.enter="load" />
        <el-button @click="load">查询</el-button>
      </div>
      <el-table :data="rows" size="small" border>
        <el-table-column prop="sampleCode" label="留样码" width="172" />
        <el-table-column prop="dishName" label="菜品" width="130" />
        <el-table-column label="餐次" width="120"><template #default="{ row }">{{ row.mealDate }} {{ mealMap[row.mealType] }}</template></el-table-column>
        <el-table-column prop="weightG" label="重量(g)" width="90" />
        <el-table-column prop="sampleByName" label="留样人" width="90" />
        <el-table-column label="留样时间" width="150"><template #default="{ row }">{{ fmt(row.sampleAt) }}</template></el-table-column>
        <el-table-column label="应销毁时间" width="150"><template #default="{ row }">{{ fmt(row.expireAt) }}</template></el-table-column>
        <el-table-column label="状态" width="120"><template #default="{ row }"><span :class="statusTag(row.status)">{{ statusText(row.status) }}</span></template></el-table-column>
        <el-table-column label="补录" width="70"><template #default="{ row }">{{ row.isSupplement ? '是' : '否' }}</template></el-table-column>
        <el-table-column label="操作" width="190" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="trace(row.sampleCode)">追溯</el-button>
            <el-button v-if="row.status === 'PENDING_SUPPLEMENT' && can(auth.user?.roleCode, 'SAMPLE_APPROVE')" link type="warning" size="small" @click="openApprove(row)">审批</el-button>
            <el-button v-if="(row.status === 'IN_CABINET' || row.status === 'EXPIRED') && can(auth.user?.roleCode, 'SAMPLE_DESTROY')" link type="danger" size="small" @click="openDestroy(row)">销毁</el-button>
          </template>
        </el-table-column>
      </el-table>
    </section>

    <el-dialog v-model="destroyVisible" title="留样销毁双人确认" width="480px">
      <el-descriptions :column="1" border size="small">
        <el-descriptions-item label="留样码">{{ current?.sampleCode }}</el-descriptions-item>
        <el-descriptions-item label="菜品">{{ current?.dishName }}</el-descriptions-item>
        <el-descriptions-item label="原留样人">{{ current?.sampleByName }}</el-descriptions-item>
        <el-descriptions-item label="应销毁时间">{{ fmt(current?.expireAt) }}</el-descriptions-item>
      </el-descriptions>
      <el-alert type="info" :closable="false" style="margin-top:12px" text="须满足保存满 48 小时，且当前确认人与原留样人不同。" />
      <div class="dialog-note">销毁照片可选；留空时系统自动生成带时间水印的销毁凭证。</div>
      <input type="file" accept="image/*" @change="onDestroyFile" />
      <template #footer>
        <el-button @click="destroyVisible = false">取消</el-button>
        <el-button type="danger" :loading="submitting" @click="confirmDestroy">确认销毁</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="approveVisible" title="补录留样审批" width="460px">
      <el-descriptions :column="1" border size="small">
        <el-descriptions-item label="留样码">{{ current?.sampleCode }}</el-descriptions-item>
        <el-descriptions-item label="菜品">{{ current?.dishName }}</el-descriptions-item>
        <el-descriptions-item label="补录原因">{{ current?.supplementReason }}</el-descriptions-item>
      </el-descriptions>
      <el-input v-model="approveNote" placeholder="审批意见（驳回时必填）" style="margin-top:12px" />
      <template #footer>
        <el-button @click="approveVisible = false">取消</el-button>
        <el-button type="danger" @click="submitApprove(false)">驳回</el-button>
        <el-button type="primary" @click="submitApprove(true)">通过</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import http from '../api'
import { useAuthStore } from '../stores/auth'
import { can, isGlobalRole } from '../utils/permissions'
const auth = useAuthStore()
const isGlobal = isGlobalRole(auth.user?.roleCode)
const router = useRouter()
const date = ref(null), mealType = ref(''), status = ref(''), keyword = ref('')
const rows = ref([]), current = ref(null), destroyVisible = ref(false), approveVisible = ref(false)
const approveNote = ref(''), destroyPhoto = ref(''), submitting = ref(false), exporting = ref(false)
const mealMap = { BREAKFAST: '早餐', LUNCH: '午餐', DINNER: '晚餐' }
const fmt = v => v ? String(v).replace('T', ' ').slice(0, 19) : '-'
const statusText = v => ({ IN_CABINET: '在柜保存', PENDING_SUPPLEMENT: '补录待审批', DESTROYED: '已销毁', EXPIRED: '超期未销毁', REJECTED: '补录驳回' }[v] || v)
const statusTag = v => ({ IN_CABINET: 'tag tag-success', PENDING_SUPPLEMENT: 'tag tag-info', DESTROYED: 'tag tag-muted', EXPIRED: 'tag tag-danger', REJECTED: 'tag tag-warning' }[v] || 'tag tag-muted')
async function load() {
  const res = await http.get('/api/samples', { params: { date: date.value || undefined, mealType: mealType.value || undefined, status: status.value || undefined, keyword: keyword.value || undefined } })
  rows.value = res.data
}
function trace(code) { router.push({ path: '/trace', query: { code } }) }
function openDestroy(row) { current.value = row; destroyPhoto.value = ''; destroyVisible.value = true }
function openApprove(row) { current.value = row; approveNote.value = ''; approveVisible.value = true }
function onDestroyFile(e) {
  const f = e.target.files?.[0]; if (!f) return
  const reader = new FileReader(); reader.onload = () => { destroyPhoto.value = reader.result }; reader.readAsDataURL(f)
}
async function confirmDestroy() {
  submitting.value = true
  try {
    await http.post(`/api/samples/${current.value.sampleCode}/destroy`, { photoBase64: destroyPhoto.value })
    ElMessage.success('销毁完成，格位已释放'); destroyVisible.value = false; load()
  } finally { submitting.value = false }
}
async function submitApprove(approved) {
  if (!approved && !approveNote.value) { ElMessage.warning('驳回时请填写审批意见'); return }
  await http.post(`/api/samples/${current.value.sampleCode}/approve`, { approved, note: approveNote.value })
  ElMessage.success(approved ? '补录已通过' : '补录已驳回'); approveVisible.value = false; load()
}
async function exportExcel() {
  exporting.value = true
  try {
    const blob = await http.get('/api/samples/reports/export', { params: { date: date.value || undefined, mealType: mealType.value || undefined }, responseType: 'blob' })
    const url = URL.createObjectURL(blob)
    const a = document.createElement('a'); a.href = url; a.download = '食品留样台账.xlsx'; a.click()
    URL.revokeObjectURL(url)
  } finally { exporting.value = false }
}
onMounted(load)
</script>
<style scoped>.dialog-note { font-size: 12px; color: var(--text-muted); margin: 12px 0 8px; }</style>
