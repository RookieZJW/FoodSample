<template>
  <div>
    <div class="page-head">
      <div><h1 class="page-title">温控监测</h1><p class="page-subtitle">留样专柜温湿度时序曲线，超限自动告警</p></div>
      <div class="filter-bar" style="margin:0">
        <el-select v-model="cabinetId" style="width:180px" @change="load">
          <el-option v-for="c in cabinets" :key="c.id" :label="c.name" :value="c.id" />
        </el-select>
        <el-button @click="load">刷新</el-button>
      </div>
    </div>
    <section class="panel">
      <h2 class="panel-title">温度曲线（℃）</h2>
      <div ref="chartEl" style="height: 300px;"></div>
      <div class="panel-note">虚线为允许范围上下限；温度由 MQTT 主题上报（本地模式由设备模拟器按相同协议生成）。</div>
    </section>
    <section class="panel">
      <h2 class="panel-title">最近采集记录</h2>
      <el-table :data="rows.slice(0, 30)" size="small" border>
        <el-table-column prop="deviceCode" label="设备编号" width="160" />
        <el-table-column label="温度(℃)" width="100"><template #default="{ row }"><span :class="over(row.temperature) ? 'tone-danger' : ''">{{ row.temperature }}</span></template></el-table-column>
        <el-table-column prop="humidity" label="湿度(%)" width="100" />
        <el-table-column label="采集时间" width="170"><template #default="{ row }">{{ fmt(row.collectedAt) }}</template></el-table-column>
        <el-table-column label="判定" width="100"><template #default="{ row }"><span :class="over(row.temperature) ? 'tag tag-danger' : 'tag tag-success'">{{ over(row.temperature) ? '超限' : '正常' }}</span></template></el-table-column>
      </el-table>
    </section>
  </div>
</template>

<script setup>
import { ref, onMounted, onUnmounted, nextTick, computed } from 'vue'
import * as echarts from 'echarts'
import http from '../api'
const cabinets = ref([]), cabinetId = ref(null), rows = ref([]), chartEl = ref(null)
let chart = null
const currentCabinet = computed(() => cabinets.value.find(c => c.id === cabinetId.value))
const over = t => currentCabinet.value ? (t < currentCabinet.value.minTemp || t > currentCabinet.value.maxTemp) : false
const fmt = v => v ? String(v).replace('T', ' ').slice(0, 19) : '-'
function render() {
  if (!chartEl.value) return
  if (!chart) chart = echarts.init(chartEl.value)
  const list = [...rows.value].reverse()
  const cabinet = currentCabinet.value
  chart.setOption({
    animationDuration: 250,
    grid: { left: 48, right: 20, top: 24, bottom: 36 },
    tooltip: { trigger: 'axis' },
    xAxis: { type: 'category', data: list.map(r => fmt(r.collectedAt).slice(5, 16)), axisLine: { lineStyle: { color: '#CBD1DA' } }, axisTick: { show: false }, axisLabel: { color: '#5C6672', fontSize: 11, interval: Math.max(0, Math.floor(list.length / 8)) } },
    yAxis: { type: 'value', min: 0, max: 12, splitLine: { lineStyle: { color: '#EBEEF2' } }, axisLabel: { color: '#5C6672', fontSize: 12 } },
    series: [{
      name: '温度', type: 'line', smooth: false, showSymbol: false,
      data: list.map(r => r.temperature), lineStyle: { color: '#1F4E79', width: 2 },
      itemStyle: { color: '#1F4E79' },
      markLine: {
        silent: true, symbol: 'none',
        lineStyle: { color: '#C0392B', type: 'dashed', width: 1 },
        label: { color: '#C0392B', fontSize: 11 },
        data: cabinet ? [{ yAxis: cabinet.minTemp, name: '下限' }, { yAxis: cabinet.maxTemp, name: '上限' }] : []
      }
    }]
  }, true)
}
async function load() {
  const c = await http.get('/api/meta/cabinets')
  cabinets.value = c.data
  if (!cabinets.value.some(x => x.id === cabinetId.value)) {
    cabinetId.value = cabinets.value[0]?.id ?? null
  }
  if (cabinetId.value == null) { rows.value = []; await nextTick(); render(); return }
  const t = await http.get('/api/telemetry', { params: { cabinetId: cabinetId.value, limit: 120 } })
  rows.value = t.data
  await nextTick(); render()
}
const resize = () => chart && chart.resize()
onMounted(() => { load(); window.addEventListener('resize', resize) })
onUnmounted(() => { window.removeEventListener('resize', resize); chart && chart.dispose() })
</script>
<style scoped>.panel-note { font-size: 12px; color: var(--text-muted); margin-top: 12px; }</style>
