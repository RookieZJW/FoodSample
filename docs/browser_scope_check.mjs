/* 前端菜单与路由守卫的浏览器实测（Playwright + 本机 Edge）。

验证每个角色登录后：
- 侧边菜单只展示其有权限的入口；
- 直接输入越权地址（如经理访问 /audit、留样员访问 /dashboard 或 /recipes）会被路由守卫拦截回默认页；
- 顶栏「数据范围」展示所属餐厅名称或「全部餐厅」。

运行：node docs/browser_scope_check.mjs（需前端 5173、后端 8080 已启动）
Playwright 取自 npx 缓存，避免改动项目依赖。
*/
import fs from 'node:fs'
import path from 'node:path'
import os from 'node:os'
import { pathToFileURL } from 'node:url'

const FRONT = process.env.FRONTEND_URL || 'http://localhost:5181'
const EDGE = process.env.EDGE_PATH || 'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe'
const PW_DIR = process.env.PLAYWRIGHT_DIR || path.join(os.homedir(), 'AppData/Local/npm-cache/_npx/e41f203b7505f1fb/node_modules')

const { chromium } = await import(pathToFileURL(path.join(PW_DIR, 'playwright-core/index.mjs')).href)

const passed = []
const failures = []
function check(cond, msg) {
  if (cond) { passed.push(msg); console.log('  [PASS] ' + msg) }
  else { failures.push(msg); console.log('  [FAIL] ' + msg) }
}

async function login(page, username, password) {
  await page.goto(FRONT + '/login', { waitUntil: 'domcontentloaded' })
  await page.evaluate(() => localStorage.clear())
  await page.goto(FRONT + '/login', { waitUntil: 'domcontentloaded' })
  await page.locator('input').nth(0).fill(username)
  await page.locator('input').nth(1).fill(password)
  await page.locator('button:has-text("登录")').last().click()
  await page.waitForTimeout(1500)
}

async function menuTitles(page) {
  return page.locator('.sidebar .nav-item').allInnerTexts().then(a => a.map(s => s.trim()))
}

async function scopeText(page) {
  return (await page.locator('.scope-chip').innerText()).trim()
}

async function currentPath(page) {
  return new URL(page.url()).pathname
}

const browser = await chromium.launch({ executablePath: EDGE, headless: true })

try {
  // ------------------------------------------------------------------ ADMIN
  console.log('\n== admin（系统管理员）==')
  let ctx = await browser.newContext({ viewport: { width: 1440, height: 900 } })
  let page = await ctx.newPage()
  await login(page, 'admin', 'admin123')
  let menus = await menuTitles(page)
  check(JSON.stringify(menus) === JSON.stringify(['运行概览', '应留清单', '留样台账', '菜谱管理', '告警中心', '温控监测', '全链追溯', '存证审计', '基础档案']),
    '管理员菜单全量 9 项：' + menus.join('/'))
  check((await scopeText(page)) === '全部餐厅', '管理员顶栏数据范围为「全部餐厅」')
  await page.goto(FRONT + '/audit', { waitUntil: 'domcontentloaded' }); await page.waitForTimeout(500)
  check((await currentPath(page)) === '/audit', '管理员可进入存证审计')
  await page.goto(FRONT + '/master', { waitUntil: 'domcontentloaded' }); await page.waitForTimeout(800)
  const adminTabs = await page.locator('.el-tabs__item').allInnerTexts().then(a => a.map(s => s.trim()))
  check(adminTabs.includes('人员与角色') && adminTabs.includes('合规规则') && adminTabs.includes('供应商与食材'),
    '管理员基础档案含系统配置页签：' + adminTabs.join('/'))
  await ctx.close()

  // ------------------------------------------------------------------ MANAGER（西西里）
  console.log('\n== manager（西西里餐厅经理）==')
  ctx = await browser.newContext({ viewport: { width: 1440, height: 900 } })
  page = await ctx.newPage()
  await login(page, 'manager', '123456')
  menus = await menuTitles(page)
  check(JSON.stringify(menus) === JSON.stringify(['运行概览', '应留清单', '留样台账', '菜谱管理', '告警中心', '温控监测', '全链追溯', '基础档案']),
    '经理菜单不含「存证审计」：' + menus.join('/'))
  check((await scopeText(page)) === '西西里餐厅', '经理顶栏数据范围为所属餐厅「西西里餐厅」')
  await page.goto(FRONT + '/audit', { waitUntil: 'domcontentloaded' }); await page.waitForTimeout(600)
  check((await currentPath(page)) === '/dashboard', '经理直接输入 /audit 被路由守卫拦截回运行概览')
  await page.goto(FRONT + '/recipes', { waitUntil: 'domcontentloaded' }); await page.waitForTimeout(600)
  // 经理在菜谱页只看到本餐厅窗口
  check((await currentPath(page)) === '/recipes', '经理可进入菜谱管理（仅本餐厅）')
  await page.goto(FRONT + '/samples', { waitUntil: 'domcontentloaded' }); await page.waitForTimeout(800)
  const body = await page.locator('body').innerText()
  check(!/枫林餐厅|东湖畔餐厅/.test(body), '经理留样台账不出现其他餐厅名称')
  await page.goto(FRONT + '/master', { waitUntil: 'domcontentloaded' }); await page.waitForTimeout(900)
  const mgrTabs = await page.locator('.el-tabs__item').allInnerTexts().then(a => a.map(s => s.trim()))
  check(!mgrTabs.includes('人员与角色') && !mgrTabs.includes('合规规则') && !mgrTabs.includes('供应商与食材'),
    '经理基础档案不展示人员/规则/供应商页签：' + mgrTabs.join('/'))
  // 菜谱页窗口下拉只含本餐厅
  await page.goto(FRONT + '/recipes', { waitUntil: 'domcontentloaded' }); await page.waitForTimeout(1000)
  const recipeBody = await page.locator('body').innerText()
  check(recipeBody.includes('炉火家常') && !recipeBody.includes('枫林热炒'), '经理菜谱页仅出现本餐厅窗口（炉火家常）')
  await ctx.close()

  // ------------------------------------------------------------------ SAFETY（枫林）
  console.log('\n== safety2（枫林餐厅食品安全员）==')
  ctx = await browser.newContext({ viewport: { width: 1440, height: 900 } })
  page = await ctx.newPage()
  await login(page, 'safety2', '123456')
  menus = await menuTitles(page)
  check(!menus.includes('菜谱管理') && menus.includes('告警中心') && !menus.includes('存证审计'),
    '安全员菜单：无菜谱管理/存证审计，保留告警中心：' + menus.join('/'))
  check((await scopeText(page)) === '枫林餐厅', '安全员顶栏数据范围为「枫林餐厅」')
  await page.goto(FRONT + '/recipes', { waitUntil: 'domcontentloaded' }); await page.waitForTimeout(600)
  check((await currentPath(page)) === '/dashboard', '安全员直接输入 /recipes 被拦截回运行概览')
  await page.goto(FRONT + '/master', { waitUntil: 'domcontentloaded' }); await page.waitForTimeout(900)
  const safeTabs = await page.locator('.el-tabs__item').allInnerTexts().then(a => a.map(s => s.trim()))
  check(!safeTabs.includes('人员与角色') && !safeTabs.includes('合规规则') && !safeTabs.includes('供应商与食材'),
    '安全员基础档案不展示人员/规则/供应商页签：' + safeTabs.join('/'))
  await page.goto(FRONT + '/samples', { waitUntil: 'domcontentloaded' }); await page.waitForTimeout(800)
  const safeBody = await page.locator('body').innerText()
  check(!/西西里餐厅|东湖畔餐厅/.test(safeBody), '安全员页面不出现其他餐厅')
  await ctx.close()

  // ------------------------------------------------------------------ SAMPLER（东湖畔）
  console.log('\n== sampler5（东湖畔餐厅留样员）==')
  ctx = await browser.newContext({ viewport: { width: 1440, height: 900 } })
  page = await ctx.newPage()
  await login(page, 'sampler5', '123456')
  check((await currentPath(page)) === '/m/home', '留样员登录后进入移动工作台（/m/home），不进入桌面后台')
  const tabs = await page.locator('.m-tab').allInnerTexts().then(a => a.map(s => s.trim()))
  check(JSON.stringify(tabs) === JSON.stringify(['工作台', '应留', '登记', '销毁']),
    '留样员移动端底部仅保留 工作台/应留/登记/销毁（无审批入口）：' + tabs.join('/'))
  check((await page.locator('.m-header-right').innerText()).includes('东湖畔餐厅'), '留样员移动顶栏显示所属餐厅「东湖畔餐厅」')
  check((await page.locator('.m-link').count()) === 0, '留样员不展示「桌面端」入口')
  await page.goto(FRONT + '/dashboard', { waitUntil: 'domcontentloaded' }); await page.waitForTimeout(800)
  check((await currentPath(page)) === '/m/home', '留样员直接输入 /dashboard 被送回移动工作台')
  await page.goto(FRONT + '/audit', { waitUntil: 'domcontentloaded' }); await page.waitForTimeout(800)
  check((await currentPath(page)) === '/m/home', '留样员直接输入 /audit 被送回移动工作台')
  await page.goto(FRONT + '/m/approve', { waitUntil: 'domcontentloaded' }); await page.waitForTimeout(700)
  const approveBody = await page.locator('body').innerText()
  check(approveBody.includes('无补录审批权限') && (await page.locator('.m-btn-primary').count()) === 0,
    '留样员进入审批页仅显示「无补录审批权限」空状态，无审批按钮')
  await ctx.close()

  // ------------------------------------------------------------------ INSPECTOR
  console.log('\n== inspector（监管只读）==')
  ctx = await browser.newContext({ viewport: { width: 1440, height: 900 } })
  page = await ctx.newPage()
  await login(page, 'inspector', '123456')
  menus = await menuTitles(page)
  check(JSON.stringify(menus) === JSON.stringify(['运行概览', '应留清单', '留样台账', '温控监测', '全链追溯', '存证审计', '基础档案']),
    '监管只读菜单无菜谱管理/告警中心：' + menus.join('/'))
  check((await scopeText(page)) === '全部餐厅', '监管只读顶栏数据范围为「全部餐厅」')
  await page.goto(FRONT + '/audit', { waitUntil: 'domcontentloaded' }); await page.waitForTimeout(600)
  check((await currentPath(page)) === '/audit', '监管只读可进入存证审计')
  await page.goto(FRONT + '/recipes', { waitUntil: 'domcontentloaded' }); await page.waitForTimeout(600)
  check((await currentPath(page)) === '/dashboard', '监管只读直接输入 /recipes 被拦截')
  await ctx.close()
} finally {
  await browser.close()
}

console.log('\n通过 ' + passed.length + ' 项，失败 ' + failures.length + ' 项')
if (failures.length) {
  console.log('失败项：\n - ' + failures.join('\n - '))
  process.exit(1)
}
