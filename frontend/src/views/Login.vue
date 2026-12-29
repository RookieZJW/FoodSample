<template>
  <div class="login-page">
    <div class="login-card">
      <div class="login-head">
        <div class="login-title">高校餐厅食品留样管理系统</div>
        <div class="login-sub">食品留样合规闭环平台 · 后台登录</div>
      </div>
      <el-form :model="form" label-position="top" @submit.prevent="submit">
        <el-form-item label="账号"><el-input v-model="form.username" placeholder="请输入账号" size="large" /></el-form-item>
        <el-form-item label="密码"><el-input v-model="form.password" type="password" show-password placeholder="请输入密码" size="large" @keyup.enter="submit" /></el-form-item>
        <el-button type="primary" size="large" style="width:100%" :loading="loading" @click="submit">登录</el-button>
      </el-form>
      <div class="demo-box">
        <div class="demo-title">演示账号（点击填入）</div>
        <div v-for="g in accountGroups" :key="g.title" class="demo-group">
          <div class="demo-group-title">{{ g.title }}</div>
          <div class="demo-grid" :class="{ 'demo-grid-1': !g.cols }">
            <button v-for="a in g.items" :key="a.u" type="button" class="demo-item" @click="fill(a.u, a.p)">
              <span>{{ a.role }}<template v-if="a.name"> · {{ a.name }}</template></span>
              <strong>{{ a.u }} / {{ a.p }}</strong>
            </button>
          </div>
        </div>
        <div class="demo-note">每个餐厅独立配置：1 名餐厅经理、1 名食品安全员、至少 2 名留样员；登录后仅可见所属餐厅的数据。</div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import http from '../api'
import { useAuthStore } from '../stores/auth'
import { ElMessage } from 'element-plus'

const router = useRouter()
const auth = useAuthStore()
const loading = ref(false)
const form = ref({ username: 'admin', password: 'admin123' })
const accountGroups = [
  {
    title: '全局账号（可见全部餐厅）',
    cols: true,
    items: [
      { role: '系统管理员', name: '全量与系统配置', u: 'admin', p: 'admin123' },
      { role: '监管只读', name: '只读追溯', u: 'inspector', p: '123456' }
    ]
  },
  {
    title: '西西里餐厅',
    cols: false,
    items: [
      { role: '餐厅经理', name: '张建国', u: 'manager', p: '123456' },
      { role: '食品安全员', name: '李敏', u: 'safety', p: '123456' },
      { role: '留样员', name: '王秀兰', u: 'sampler', p: '123456' },
      { role: '留样员', name: '陈志强', u: 'sampler2', p: '123456' }
    ]
  },
  {
    title: '枫林餐厅',
    cols: false,
    items: [
      { role: '餐厅经理', name: '刘晓峰', u: 'manager2', p: '123456' },
      { role: '食品安全员', name: '周静', u: 'safety2', p: '123456' },
      { role: '留样员', name: '赵丽', u: 'sampler3', p: '123456' },
      { role: '留样员', name: '孙伟', u: 'sampler4', p: '123456' }
    ]
  },
  {
    title: '东湖畔餐厅',
    cols: false,
    items: [
      { role: '餐厅经理', name: '陈明远', u: 'manager3', p: '123456' },
      { role: '食品安全员', name: '吴芳', u: 'safety3', p: '123456' },
      { role: '留样员', name: '郑艳', u: 'sampler5', p: '123456' },
      { role: '留样员', name: '黄磊', u: 'sampler6', p: '123456' }
    ]
  }
]
function fill(u, p) { form.value.username = u; form.value.password = p }
async function submit() {
  loading.value = true
  try {
    const res = await http.post('/api/auth/login', form.value)
    auth.setSession(res.data.token, res.data.user)
    ElMessage.success('登录成功')
    router.push(window.innerWidth <= 768 ? '/m/home' : '/dashboard')
  } finally { loading.value = false }
}
</script>

<style scoped>
.login-page { min-height: 100%; display: flex; align-items: center; justify-content: center; padding: 24px; }
.login-card { width: 100%; max-width: 400px; background: var(--bg-surface); border: 1px solid var(--border); border-radius: var(--radius); padding: 32px; }
.login-title { font-size: 20px; font-weight: 600; }
.login-sub { font-size: 13px; color: var(--text-secondary); margin-top: 6px; }
.login-head { padding-bottom: 20px; border-bottom: 1px solid var(--border); margin-bottom: 20px; }
.demo-box { margin-top: 24px; padding-top: 16px; border-top: 1px solid var(--border); }
.demo-title { font-size: 12px; color: var(--text-muted); margin-bottom: 8px; }
.demo-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 8px; }
.demo-grid-1 { grid-template-columns: 1fr; }
.demo-item { display: flex; flex-direction: column; align-items: flex-start; gap: 2px; padding: 8px; background: var(--bg-subtle); border: 1px solid var(--border); border-radius: var(--radius); cursor: pointer; font-family: inherit; }
.demo-item:hover { border-color: var(--brand); }
.demo-item span { font-size: 12px; color: var(--text-secondary); }
.demo-item strong { font-size: 12px; font-weight: 500; color: var(--text-primary); font-variant-numeric: tabular-nums; }
.demo-group { margin-bottom: 10px; }
.demo-group-title { font-size: 11px; color: var(--text-muted); margin: 0 0 4px; }
.demo-grid-1 { grid-template-columns: 1fr; }
.demo-note { margin-top: 10px; font-size: 11px; line-height: 1.6; color: var(--text-muted); }
</style>
