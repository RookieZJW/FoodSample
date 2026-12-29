<template>
  <div>
    <div class="m-card">
      <div class="m-actions" style="margin:0">
        <input v-model="date" type="date" class="m-input" @change="load" />
        <select v-model="mealType" class="m-select" style="width:110px" @change="load">
          <option value="">全部餐次</option><option value="BREAKFAST">早餐</option><option value="LUNCH">午餐</option><option value="DINNER">晚餐</option>
        </select>
      </div>
      <div class="m-hint" style="margin-top:8px">应留 {{ rows.length }} 项 · 缺留 {{ missingCount }} 项</div>
    </div>
    <div class="m-card">
      <h2 class="m-card-title">菜品清单</h2>
      <div v-if="!rows.length" class="m-empty">当前条件下暂无菜谱</div>
      <div v-for="r in rows" :key="r.recipeId + '-' + r.dishId" class="m-list-item">
        <div class="m-actions" style="margin:0">
          <div>
            <div class="m-list-title">{{ r.dishName }} <span v-if="r.highRisk" class="tag tag-danger">高风险</span></div>
            <div class="m-list-sub">{{ r.windowName }} · {{ mealMap[r.mealType] }} · {{ r.category }}</div>
          </div>
          <span :class="r.sampled ? 'tag tag-success' : 'tag tag-warning'">{{ r.sampled ? '已留' : '缺留' }}</span>
        </div>
        <div v-if="!r.sampled" class="m-actions">
          <span class="m-hint">{{ r.sampleCode ? r.sampleCode : '请现场登记留样' }}</span>
          <router-link v-if="can(auth.user?.roleCode, 'SAMPLE_CREATE')" :to="{ path: '/m/register', query: { dishId: r.dishId, mealType: r.mealType, date } }" class="m-btn m-btn-primary" style="min-height:34px;font-size:12px">去登记</router-link>
        </div>
        <div v-else class="m-list-sub">留样码 {{ r.sampleCode }} · {{ r.weightG }}g · {{ fmt(r.sampleAt) }}</div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import http from '../../api'
import { useAuthStore } from '../../stores/auth'
import { can } from '../../utils/permissions'
const auth = useAuthStore()
const date = ref(new Date().toISOString().slice(0, 10)), mealType = ref(''), rows = ref([])
const mealMap = { BREAKFAST: '早餐', LUNCH: '午餐', DINNER: '晚餐' }
const missingCount = computed(() => rows.value.filter(r => !r.sampled).length)
const fmt = v => v ? String(v).replace('T', ' ').slice(5, 16) : '-'
async function load() {
  const res = await http.get('/api/expectations', { params: { date: date.value, mealType: mealType.value || undefined } })
  rows.value = res.data
}
onMounted(load)
</script>
