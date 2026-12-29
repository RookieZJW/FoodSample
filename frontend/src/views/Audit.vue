<template>
  <div>
    <div class="page-head">
      <div><h1 class="page-title">存证审计</h1><p class="page-subtitle">基于 SHA-256 哈希链的关键操作留痕与完整性校验</p></div>
      <el-button @click="load">重新校验</el-button>
    </div>
    <section class="panel">
      <div class="verify-row">
        <span :class="verify.valid ? 'tag tag-success' : 'tag tag-danger'">{{ verify.valid ? '校验通过' : '校验异常' }}</span>
        <span class="muted">日志总数：{{ verify.total }}</span>
        <span class="muted">链头哈希：<code>{{ verify.headHash }}</code></span>
        <span v-if="!verify.valid" class="tone-danger">异常位置：第 {{ verify.brokenIndex + 1 }} 条</span>
      </div>
      <div class="panel-note">每条日志以前一条摘要、事件内容、操作人与服务端时间为输入计算 SHA-256，任一历史记录被删改都会导致后续链校验失败。</div>
    </section>
    <section class="panel">
      <h2 class="panel-title">审计日志</h2>
      <el-table :data="logs" size="small" border>
        <el-table-column prop="id" label="#" width="60" />
        <el-table-column prop="eventType" label="事件" width="170" />
        <el-table-column prop="entityCode" label="关联留样码" width="172" />
        <el-table-column prop="operator" label="操作人" width="90" />
        <el-table-column prop="payload" label="摘要" min-width="240" show-overflow-tooltip />
        <el-table-column prop="currHash" label="哈希" width="200" show-overflow-tooltip />
        <el-table-column label="时间" width="150"><template #default="{ row }">{{ fmt(row.createdAt) }}</template></el-table-column>
      </el-table>
    </section>
  </div>
</template>
<script setup>
import { ref, onMounted } from 'vue'
import http from '../api'
const verify = ref({ valid: true, total: 0, headHash: '-', brokenIndex: -1 })
const logs = ref([])
const fmt = v => v ? String(v).replace('T', ' ').slice(0, 19) : '-'
async function load() {
  const [v, l] = await Promise.all([http.get('/api/audit/verify'), http.get('/api/audit/logs')])
  verify.value = v.data; logs.value = l.data
}
onMounted(load)
</script>
<style scoped>
.verify-row { display: flex; flex-wrap: wrap; align-items: center; gap: 16px; font-size: 13px; }
.muted { color: var(--text-secondary); }
code { font-family: ui-monospace, Consolas, monospace; font-size: 12px; background: var(--bg-subtle); padding: 2px 6px; border: 1px solid var(--border); border-radius: 2px; }
.panel-note { font-size: 12px; color: var(--text-muted); margin-top: 12px; }
</style>
