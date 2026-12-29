<template>
  <div>
    <div class="page-head">
      <div><h1 class="page-title">告警中心</h1><p class="page-subtitle">{{ isGlobal ? '缺留、超温、超期未销毁与重量不足告警的统一处置' : '本餐厅缺留、超温、超期未销毁与重量不足告警的处置' }}</p></div>
      <el-button @click="load">刷新</el-button>
    </div>
    <section class="panel">
      <div class="filter-bar">
        <el-select v-model="status" clearable placeholder="状态" style="width:130px" @change="load">
          <el-option label="待处理" value="OPEN" /><el-option label="处理中" value="HANDLING" /><el-option label="已关闭" value="CLOSED" />
        </el-select>
        <el-select v-model="type" clearable placeholder="告警类型" style="width:160px" @change="load">
          <el-option label="缺留" value="MISSING_SAMPLE" /><el-option label="超温" value="OVER_TEMP" />
          <el-option label="超期未销毁" value="EXPIRED_UNDESTROYED" /><el-option label="留样量不足" value="LOW_WEIGHT" />
          <el-option label="补录待审批" value="SUPPLEMENT_PENDING" />
        </el-select>
      </div>
      <el-table :data="rows" size="small" border>
        <el-table-column label="类型" width="130"><template #default="{ row }"><span :class="levelTag(row.alertType)">{{ typeText(row.alertType) }}</span></template></el-table-column>
        <el-table-column prop="title" label="告警标题" min-width="200" />
        <el-table-column prop="content" label="详细说明" min-width="300" show-overflow-tooltip />
        <el-table-column prop="sampleCode" label="关联留样码" width="172" />
        <el-table-column label="状态" width="100"><template #default="{ row }"><span :class="statusTag(row.status)">{{ statusText(row.status) }}</span></template></el-table-column>
        <el-table-column prop="handleByName" label="处置人" width="90" />
        <el-table-column label="产生时间" width="150"><template #default="{ row }">{{ fmt(row.createdAt) }}</template></el-table-column>
        <el-table-column label="操作" width="110" fixed="right">
          <template #default="{ row }">
            <el-button v-if="row.status !== 'CLOSED' && can(auth.user?.roleCode, 'ALERT_HANDLE')" link type="primary" size="small" @click="openHandle(row)">处置</el-button>
            <span v-else-if="row.status === 'CLOSED'" class="muted">已闭环</span>
            <span v-else class="muted">只读</span>
          </template>
        </el-table-column>
      </el-table>
    </section>

    <el-dialog v-model="visible" title="告警处置" width="460px">
      <el-descriptions :column="1" border size="small">
        <el-descriptions-item label="告警标题">{{ current?.title }}</el-descriptions-item>
        <el-descriptions-item label="详细说明">{{ current?.content }}</el-descriptions-item>
      </el-descriptions>
      <el-input v-model="note" type="textarea" :rows="3" placeholder="填写处置说明" style="margin-top:12px" />
      <template #footer>
        <el-button @click="visible = false">取消</el-button>
        <el-button @click="submit(false)">标记处理中</el-button>
        <el-button type="primary" @click="submit(true)">关闭告警</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import http from '../api'
import { useAuthStore } from '../stores/auth'
import { can, isGlobalRole } from '../utils/permissions'
const auth = useAuthStore()
const isGlobal = isGlobalRole(auth.user?.roleCode)
const status = ref(''), type = ref(''), rows = ref([]), visible = ref(false), current = ref(null), note = ref('')
const fmt = v => v ? String(v).replace('T', ' ').slice(0, 19) : '-'
const typeMap = { MISSING_SAMPLE: '缺留', OVER_TEMP: '超温', EXPIRED_UNDESTROYED: '超期未销毁', LOW_WEIGHT: '重量不足', SUPPLEMENT_PENDING: '补录待审批' }
const typeText = v => typeMap[v] || v
const levelTag = v => v === 'OVER_TEMP' ? 'tag tag-danger' : v === 'SUPPLEMENT_PENDING' ? 'tag tag-info' : 'tag tag-warning'
const statusText = v => ({ OPEN: '待处理', HANDLING: '处理中', CLOSED: '已关闭' }[v] || v)
const statusTag = v => v === 'CLOSED' ? 'tag tag-success' : v === 'HANDLING' ? 'tag tag-info' : 'tag tag-warning'
async function load() {
  const res = await http.get('/api/alerts', { params: { status: status.value || undefined, type: type.value || undefined, limit: 200 } })
  rows.value = res.data
}
function openHandle(row) { current.value = row; note.value = row.handleNote || ''; visible.value = true }
async function submit(close) {
  await http.post(`/api/alerts/${current.value.id}/handle`, { note: note.value, close })
  ElMessage.success('处置记录已保存'); visible.value = false; load()
}
onMounted(load)
</script>
<style scoped>.muted { color: var(--text-muted); font-size: 12px; }</style>
