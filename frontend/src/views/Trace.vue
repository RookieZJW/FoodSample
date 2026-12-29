<template>
  <div>
    <div class="page-head">
      <div><h1 class="page-title">全链追溯</h1><p class="page-subtitle">按留样码还原菜品、食材供应商、柜内温度与操作存证链</p></div>
    </div>
    <section class="panel">
      <div class="filter-bar" style="margin:0">
        <el-input v-model="code" placeholder="请输入留样码，如 SAM-20261225-ABC123" style="width:340px" @keyup.enter="search" />
        <el-button type="primary" @click="search">查询追溯链</el-button>
      </div>
    </section>
    <template v-if="trace">
      <section class="panel">
        <h2 class="panel-title">留样基础信息</h2>
        <el-descriptions :column="4" border size="small">
          <el-descriptions-item label="留样码">{{ trace.sample.sampleCode }}</el-descriptions-item>
          <el-descriptions-item label="菜品">{{ trace.sample.dishName }}</el-descriptions-item>
          <el-descriptions-item label="餐次">{{ trace.sample.mealDate }} {{ mealMap[trace.sample.mealType] }}</el-descriptions-item>
          <el-descriptions-item label="留样量">{{ trace.sample.weightG }} g</el-descriptions-item>
          <el-descriptions-item label="留样人">{{ trace.sample.sampleByName }}</el-descriptions-item>
          <el-descriptions-item label="留样时间">{{ fmt(trace.sample.sampleAt) }}</el-descriptions-item>
          <el-descriptions-item label="应销毁时间">{{ fmt(trace.sample.expireAt) }}</el-descriptions-item>
          <el-descriptions-item label="状态">{{ statusText(trace.sample.status) }}</el-descriptions-item>
          <el-descriptions-item label="留样柜">{{ trace.cabinet?.name }}</el-descriptions-item>
          <el-descriptions-item label="格位">{{ trace.slot?.code }}</el-descriptions-item>
          <el-descriptions-item label="销毁确认人">{{ trace.sample.destroyByName || '-' }}</el-descriptions-item>
          <el-descriptions-item label="补录说明">{{ trace.sample.supplementReason || '-' }}</el-descriptions-item>
        </el-descriptions>
        <div v-if="trace.sample.photoUrl" class="evidence">
          <div class="evidence-label">留样水印凭证</div>
          <img :src="trace.sample.photoUrl" alt="留样水印照片" />
        </div>
      </section>

      <div class="two-col">
        <section class="panel">
          <h2 class="panel-title">食材与供应商</h2>
          <el-table :data="trace.ingredients" size="small" border>
            <el-table-column prop="ingredientName" label="食材" width="140" />
            <el-table-column prop="supplierName" label="供应商" min-width="200" />
            <el-table-column prop="licenseNo" label="许可证号" width="190" />
          </el-table>
          <div v-if="!trace.ingredients.length" class="empty-note">该菜品未登记食材关联</div>
        </section>
        <section class="panel">
          <h2 class="panel-title">留样时段柜内温度</h2>
          <el-table :data="trace.temperatures.slice(0, 10)" size="small" border>
            <el-table-column label="采集时间" width="160"><template #default="{ row }">{{ fmt(row.collectedAt) }}</template></el-table-column>
            <el-table-column prop="temperature" label="温度(℃)" width="100" />
            <el-table-column prop="deviceCode" label="设备" min-width="130" />
          </el-table>
          <div v-if="!trace.temperatures.length" class="empty-note">该时段暂无温度采集记录</div>
        </section>
      </div>

      <section v-if="trace.auditVisible" class="panel">
        <h2 class="panel-title">操作存证链</h2>
        <div class="verify-bar">
          <span :class="trace.hashValid ? 'tag tag-success' : 'tag tag-danger'">{{ trace.hashValid ? '哈希链校验通过 · 记录完整' : '哈希链校验异常 · 存在篡改风险' }}</span>
          <span class="muted">审计日志总数：{{ trace.auditTotal }}</span>
        </div>
        <el-table :data="trace.auditLogs" size="small" border>
          <el-table-column prop="eventType" label="事件" width="160" />
          <el-table-column prop="operator" label="操作人" width="100" />
          <el-table-column prop="payload" label="摘要" min-width="220" show-overflow-tooltip />
          <el-table-column prop="currHash" label="当前哈希" width="220" show-overflow-tooltip />
          <el-table-column label="时间" width="150"><template #default="{ row }">{{ fmt(row.createdAt) }}</template></el-table-column>
        </el-table>
      </section>
      <div v-if="!trace.auditVisible" class="audit-muted-note">操作存证链、哈希校验与审计日志仅对系统管理员与监管只读账号开放。</div>
    </template>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import http from '../api'
const route = useRoute()
const code = ref(route.query.code || '')
const trace = ref(null)
const mealMap = { BREAKFAST: '早餐', LUNCH: '午餐', DINNER: '晚餐' }
const statusText = v => ({ IN_CABINET: '在柜保存', PENDING_SUPPLEMENT: '补录待审批', DESTROYED: '已销毁', EXPIRED: '超期未销毁', REJECTED: '补录驳回' }[v] || v)
const fmt = v => v ? String(v).replace('T', ' ').slice(0, 19) : '-'
async function search() {
  if (!code.value) return
  const res = await http.get(`/api/samples/${code.value.trim()}/trace`)
  trace.value = res.data
}
onMounted(() => { if (code.value) search() })
</script>
<style scoped>
.two-col { display: grid; grid-template-columns: 1fr 1fr; gap: 16px; }
.evidence { margin-top: 16px; }
.evidence-label { font-size: 12px; color: var(--text-secondary); margin-bottom: 8px; }
.evidence img { max-width: 320px; max-height: 220px; border: 1px solid var(--border); display: block; }
.empty-note, .muted { font-size: 12px; color: var(--text-muted); }
.verify-bar { display: flex; align-items: center; gap: 12px; margin-bottom: 12px; }
.audit-muted-note { font-size: 12px; color: var(--text-muted); margin-top: 12px; }
@media (max-width: 900px) { .two-col { grid-template-columns: 1fr; } }
</style>
