<template>
  <div>
    <div class="page-head">
      <div>
        <h1 class="page-title">基础档案</h1>
        <p class="page-subtitle">{{ pageSubtitle }}</p>
      </div>
      <span class="perm-hint">{{ permHint }}</span>
    </div>

    <section class="panel">
      <el-tabs v-model="tab">
        <el-tab-pane v-for="t in visibleTabs" :key="t.name" :label="t.label" :name="t.name">
          <div class="tab-toolbar">
            <el-input v-model="keyword" :placeholder="t.name === 'cabinets' ? '搜索专柜、格位编号、留样码或菜品'
              : (t.name === 'canteens' ? '搜索餐厅或窗口（名称、编码）' : ('搜索' + t.label + '（编码、名称、联系人等）'))"
                      clearable size="small" class="search-input" />
            <div class="toolbar-right">
              <template v-if="t.name === 'cabinets'">
                <el-button v-if="canWriteCabinet" size="small" @click="openCreate(EXTRA_TABS.cabinets)">新增专柜</el-button>
                <el-button v-if="canWriteCabinet" size="small" @click="openSlotBatch">批量生成格位</el-button>
                <el-button v-if="canWriteCabinet" type="primary" size="small" @click="openCreate(t, { cabinetId: cabinets[0]?.id })">新增格位</el-button>
                <span v-else class="read-only-tag">只读</span>
              </template>
              <template v-else>
                <el-button v-if="t.name === 'slots' && tabWritable(t)" size="small" @click="openSlotBatch">
                  批量生成格位
                </el-button>
                <el-button v-if="t.extraResource && tabWritable(t)" size="small"
                           @click="openCreate(EXTRA_TABS[t.extraResource])">
                  新增{{ t.extraItem }}
                </el-button>
                <el-button v-if="tabWritable(t)" type="primary" size="small" @click="openCreate(t)">
                  新增{{ t.item }}
                </el-button>
                <span v-else class="read-only-tag">只读</span>
              </template>
            </div>
          </div>

          <template v-if="t.name === 'cabinets'">
            <div class="cabinet-summary">
              <div class="cabinet-legend">
                <span class="legend-item"><i class="legend-dot dot-occupied"></i>占用 {{ slotStats.occupied }}</span>
                <span class="legend-item"><i class="legend-dot dot-empty"></i>空闲 {{ slotStats.empty }}</span>
                <span class="legend-item"><i class="legend-dot dot-disabled"></i>停用 {{ slotStats.disabled }}</span>
              </div>
              <span class="summary-note">
                在柜 {{ slotStats.occupied }} = 今日 {{ slotStats.today }} + 往日 {{ slotStats.prior }}
                <template v-if="slotStats.overdue">（含超期未销毁 {{ slotStats.overdue }}）</template>
                <template v-if="slotStats.pending">（含补录待审 {{ slotStats.pending }}）</template>
                · 共 {{ cabinets.length }} 柜 {{ slots.length }} 格
              </span>
            </div>
            <div v-if="!filteredCabinetViews.length" class="cabinet-empty">未找到匹配的专柜或格位</div>
            <div v-else class="cabinet-grid" v-loading="loading">
              <section v-for="cv in filteredCabinetViews" :key="cv.cabinet.id" class="cabinet-unit"
                       :class="{ 'is-disabled': cv.cabinet.status !== 'ACTIVE' }">
                <header class="cabinet-head">
                  <div class="cabinet-head-main">
                    <div class="cabinet-name-line">
                      <span class="cabinet-name">{{ cv.cabinet.name }}</span>
                      <span class="cabinet-code">{{ cv.cabinet.code }}</span>
                      <span :class="cv.cabinet.status === 'ACTIVE' ? 'tag tag-success' : 'tag tag-muted'">
                        {{ cv.cabinet.status === 'ACTIVE' ? '启用' : '停用' }}
                      </span>
                    </div>
                    <div class="cabinet-meta">
                      <span>{{ canteenName(cv.cabinet.canteenId) }}</span>
                      <span class="sep">|</span>
                      <span>{{ cv.cabinet.location || '未填写位置' }}</span>
                      <span class="sep">|</span>
                      <span>温控 {{ cv.cabinet.minTemp }}~{{ cv.cabinet.maxTemp }}℃</span>
                    </div>
                  </div>
                  <div class="cabinet-head-side">
                    <div class="cabinet-temp" :class="{ 'temp-alarm': cv.tempAlarmed }">
                      <span class="temp-value">{{ cv.temperature === null ? '--' : cv.temperature.toFixed(1) + '℃' }}</span>
                      <span class="temp-label">{{ cv.tempAlarmed ? '超温' : '当前温度' }}</span>
                    </div>
                    <div class="cabinet-count"><strong>{{ cv.occupied }}</strong> / {{ cv.slots.length }} 占用</div>
                  </div>
                </header>
                <div v-if="canWriteCabinet" class="cabinet-head-actions">
                  <el-button link type="primary" size="small" @click="openEdit(EXTRA_TABS.cabinets, cv.cabinet)">编辑专柜</el-button>
                  <el-button link type="primary" size="small" @click="toggleStatus(EXTRA_TABS.cabinets, cv.cabinet)">
                    {{ isActive(cv.cabinet, EXTRA_TABS.cabinets) ? '停用专柜' : '启用专柜' }}
                  </el-button>
                  <el-button link type="danger" size="small" @click="remove(EXTRA_TABS.cabinets, cv.cabinet)">删除专柜</el-button>
                  <el-button link type="primary" size="small" class="add-slot-btn" @click="openCreate(t, { cabinetId: cv.cabinet.id })">+ 格位</el-button>
                </div>
                <div class="cabinet-body">
                  <div v-if="!cv.slots.length" class="cabinet-empty">该专柜暂无格位，可通过「批量生成格位」快速扩容</div>
                  <div v-else class="slot-grid">
                    <button v-for="s in cv.slots" :key="s.id" type="button"
                            class="slot-cell"
                            :class="['slot-' + s.status.toLowerCase(), { 'slot-hit': s.hit, 'slot-overdue': isOverdue(s.sample) }]"
                            :title="slotTitle(s)" @click="openSlotDetail(s, cv.cabinet)">
                      <div class="slot-top">
                        <span class="slot-code">{{ s.code }}</span>
                        <span class="slot-badge">{{ slotStatusLabel(s) }}</span>
                      </div>
                      <template v-if="s.status === 'OCCUPIED' && s.sample">
                        <div class="slot-dish">{{ s.sample.dishName || '留样菜品' }}</div>
                        <div class="slot-code-sub">{{ shortCode(s.currentSampleCode) }}</div>
                        <div class="slot-day" :class="{ 'day-overdue': isOverdue(s.sample), 'day-pending': s.sample.status === 'PENDING_SUPPLEMENT' }">
                          {{ slotTag(s.sample) }}
                        </div>
                      </template>
                      <div v-else class="slot-idle">{{ s.status === 'DISABLED' ? '已停用' : '空闲可用' }}</div>
                    </button>
                  </div>
                </div>
              </section>
            </div>
            <div class="panel-note">格位占用时禁止删除或修改编号；点击格位可查看当前留样信息与维护操作，点击「批量生成格位」按专柜快速扩容。</div>
          </template>

          <template v-else-if="t.name === 'canteens'">
            <div class="cabinet-summary">
              <div class="cabinet-legend">
                <span class="legend-item"><i class="legend-dot dot-empty"></i>启用窗口 {{ canteenViewStats.activeWindows }}</span>
                <span class="legend-item"><i class="legend-dot dot-disabled"></i>停用窗口 {{ canteenViewStats.disabledWindows }}</span>
              </div>
              <span class="summary-note">{{ canteenViews.length }} 个餐厅 · {{ canteenViewStats.totalWindows }} 个窗口 · 按餐厅归属，不设楼层</span>
            </div>

            <div v-if="!canteenViews.length" class="cabinet-empty">未找到匹配的餐厅或窗口</div>
            <div v-for="cv in canteenViews" :key="cv.canteen.id" class="org-section">
              <header class="org-head">
                <div class="org-head-main">
                  <div class="org-name-line">
                    <span class="org-name">{{ cv.canteen.name }}</span>
                    <span class="org-code">{{ cv.canteen.code }}</span>
                    <span :class="cv.canteen.status === 'ACTIVE' ? 'tag tag-success' : 'tag tag-muted'">
                      {{ cv.canteen.status === 'ACTIVE' ? '启用' : '停用' }}
                    </span>
                  </div>
                  <div class="org-meta">
                    <span>{{ cv.canteen.address || '未填写位置' }}</span>
                    <span>·</span>
                    <span>{{ cv.windows.length }} 个窗口</span>
                  </div>
                </div>
                <div v-if="canWriteWindows" class="org-actions">
                  <el-button link type="primary" size="small" @click="openCreate(t, { canteenId: cv.canteen.id })">+ 窗口</el-button>
                  <template v-if="canManageCanteens">
                    <el-button link type="primary" size="small" @click="openEdit(EXTRA_TABS.canteens, cv.canteen)">编辑餐厅</el-button>
                    <el-button link type="primary" size="small" @click="toggleStatus(EXTRA_TABS.canteens, cv.canteen)">
                      {{ isActive(cv.canteen, EXTRA_TABS.canteens) ? '停用餐厅' : '启用餐厅' }}
                    </el-button>
                    <el-button link type="danger" size="small" @click="remove(EXTRA_TABS.canteens, cv.canteen)">删除餐厅</el-button>
                  </template>
                </div>
              </header>
              <div class="window-cards">
                <div v-for="w in cv.windows" :key="w.id" class="org-window-card"
                     :class="{ 'is-disabled': w.status !== 'ACTIVE' }">
                  <div class="ow-head">
                    <span class="ow-code">{{ w.code }}</span>
                    <span :class="w.status === 'ACTIVE' ? 'tag tag-success' : 'tag tag-muted'">
                      {{ w.status === 'ACTIVE' ? '启用' : '停用' }}
                    </span>
                  </div>
                  <div class="ow-name">{{ w.name }}</div>
                  <div class="ow-pools">
                    <span>早 <strong>{{ poolCount(w.id, 'BREAKFAST') }}</strong></span>
                    <span>午 <strong>{{ poolCount(w.id, 'LUNCH') }}</strong></span>
                    <span>晚 <strong>{{ poolCount(w.id, 'DINNER') }}</strong></span>
                    <span class="ow-pools-label">固定可售</span>
                  </div>
                  <div v-if="canWriteWindows" class="ow-actions">
                    <el-button link type="primary" size="small" @click="openEdit(t, w)">编辑</el-button>
                    <el-button link type="primary" size="small" @click="toggleStatus(t, w)">
                      {{ isActive(w, t) ? '停用' : '启用' }}
                    </el-button>
                    <el-button link type="danger" size="small" @click="remove(t, w)">删除</el-button>
                  </div>
                </div>
                <div v-if="!cv.windows.length" class="org-empty">该餐厅暂无窗口，可点击「+ 窗口」添加</div>
              </div>
            </div>
            <div class="panel-note">窗口仅按餐厅归属，不区分楼层；已产生菜谱或留样记录的窗口仅可停用，不允许删除。卡片中的早/午/晚数字为该窗口对应餐次固定售卖菜品数。</div>
          </template>

          <el-table v-else :data="pagedRows(t)" size="small" border v-loading="loading">
            <el-table-column v-for="c in t.columns" :key="c.prop" :prop="c.prop" :label="c.label"
                             :width="c.width || undefined" :min-width="c.minWidth || undefined">
              <template #default="{ row }">
                <template v-if="c.type === 'status'">
                  <span :class="statusClass(row, t)">{{ statusText(row, t) }}</span>
                </template>
                <template v-else-if="c.type === 'custom'">
                  <span v-html="c.render(row)" />
                </template>
                <template v-else>{{ c.formatter ? c.formatter(row) : (row[c.prop] ?? '-') }}</template>
              </template>
            </el-table-column>
            <el-table-column v-if="tabWritable(t)" label="操作" width="196" fixed="right">
              <template #default="{ row }">
                <el-button link type="primary" size="small" @click="openEdit(t, row)">编辑</el-button>
                <template v-if="t.resource !== 'slots' || row.status !== 'OCCUPIED'">
                  <el-button link type="primary" size="small" @click="toggleStatus(t, row)">
                    {{ isActive(row, t) ? '停用' : '启用' }}
                  </el-button>
                  <el-button link type="danger" size="small" @click="remove(t, row)">删除</el-button>
                </template>
              </template>
            </el-table-column>
          </el-table>
          <div v-if="filteredRows(t).length > pageSize" class="table-pager">
            <el-pagination size="small" layout="total, prev, pager, next" :total="filteredRows(t).length"
                           v-model:current-page="page" :page-size="pageSize" />
          </div>
          <div v-if="t.note && t.name !== 'cabinets' && t.name !== 'canteens'" class="panel-note">{{ t.note }}</div>
        </el-tab-pane>

        <el-tab-pane label="角色权限矩阵" name="permissions">
          <div class="tab-toolbar">
            <span class="panel-note" style="margin:0">权限矩阵由后端 /api/meta/permissions 返回，并在对应服务与接口中强制校验</span>
          </div>
          <el-table :data="permissionRows" size="small" border>
            <el-table-column prop="label" label="角色" width="130" />
            <el-table-column prop="description" label="权限范围" min-width="250" />
            <el-table-column label="菜谱维护" width="92"><template #default="{ row }">{{ mark(row.RECIPE_EDIT) }}</template></el-table-column>
            <el-table-column label="档案维护" width="92"><template #default="{ row }">{{ mark(row.MASTER_EDIT) }}</template></el-table-column>
            <el-table-column label="系统配置" width="92"><template #default="{ row }">{{ mark(row.SYSTEM_ADMIN) }}</template></el-table-column>
            <el-table-column label="留样登记" width="92"><template #default="{ row }">{{ mark(row.SAMPLE_CREATE) }}</template></el-table-column>
            <el-table-column label="补录审批" width="92"><template #default="{ row }">{{ mark(row.SAMPLE_APPROVE) }}</template></el-table-column>
            <el-table-column label="双人销毁" width="92"><template #default="{ row }">{{ mark(row.SAMPLE_DESTROY) }}</template></el-table-column>
            <el-table-column label="告警处置" width="92"><template #default="{ row }">{{ mark(row.ALERT_HANDLE) }}</template></el-table-column>
            <el-table-column label="台账导出" width="92"><template #default="{ row }">{{ mark(row.REPORT_EXPORT) }}</template></el-table-column>
          </el-table>
        </el-tab-pane>
      </el-tabs>
    </section>

    <el-dialog v-model="dialogVisible" :title="dialogTitle" width="520px" :close-on-click-modal="false">
      <el-form :model="form" label-width="112px" size="small">
        <el-form-item v-for="f in currentFields" :key="f.prop" :label="f.label" :required="f.required">
          <el-select v-if="f.type === 'select'" v-model="form[f.prop]" style="width:100%" :disabled="!!f.locked" :placeholder="'请选择' + f.label">
            <el-option v-for="o in fieldOptions(f)" :key="o.value" :label="o.label" :value="o.value" />
          </el-select>
          <el-switch v-else-if="f.type === 'switch'" v-model="form[f.prop]" />
          <el-input-number v-else-if="f.type === 'number'" v-model="form[f.prop]"
                           :min="f.min ?? 0" :max="f.max ?? 99999" :precision="f.precision ?? 0" controls-position="right" style="width:100%" />
          <el-input v-else v-model="form[f.prop]" :type="f.type === 'password' ? 'password' : 'text'"
                    :show-password="f.type === 'password'"
                    :placeholder="f.placeholder || ('请输入' + f.label)" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button size="small" @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" size="small" :loading="saving" @click="submitForm">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="slotBatchVisible" title="批量生成专柜格位" width="440px" :close-on-click-modal="false">
      <el-form :model="slotForm" label-width="112px" size="small">
        <el-form-item label="所属专柜" required>
          <el-select v-model="slotForm.cabinetId" style="width:100%">
            <el-option v-for="c in cabinets" :key="c.id" :label="c.name + '（' + c.code + '）'" :value="c.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="格位前缀" required>
          <el-input v-model="slotForm.prefix" placeholder="如 A、B01-" maxlength="8" />
        </el-form-item>
        <el-form-item label="起始编号" required>
          <el-input-number v-model="slotForm.startNo" :min="1" :max="99" controls-position="right" style="width:100%" />
        </el-form-item>
        <el-form-item label="生成数量" required>
          <el-input-number v-model="slotForm.count" :min="1" :max="50" controls-position="right" style="width:100%" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button size="small" @click="slotBatchVisible = false">取消</el-button>
        <el-button type="primary" size="small" :loading="saving" @click="submitSlotBatch">生成</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="slotDetailVisible" :title="'格位 ' + (selectedSlot?.code || '') + ' · 详情与维护'" width="500px">
      <div v-if="selectedSlot" class="slot-detail">
        <div class="detail-row"><span class="detail-label">所属专柜</span><span>{{ selectedCabinet?.name }}（{{ selectedCabinet?.code }}）</span></div>
        <div class="detail-row"><span class="detail-label">格位状态</span><span :class="statusClass(selectedSlot, cabinetTab)">{{ slotStatusLabel(selectedSlot) }}</span></div>
        <template v-if="selectedSlot.sample">
          <div class="detail-row"><span class="detail-label">当前留样码</span><span class="mono">{{ selectedSlot.currentSampleCode }}</span></div>
          <div class="detail-row"><span class="detail-label">留样菜品</span><span>{{ selectedSlot.sample.dishName || '-' }} · {{ selectedSlot.sample.weightG }}g</span></div>
          <div class="detail-row"><span class="detail-label">留样日期 / 餐次</span><span>{{ selectedSlot.sample.mealDate }} · {{ mealMap[selectedSlot.sample.mealType] || selectedSlot.sample.mealType }}</span></div>
          <div class="detail-row"><span class="detail-label">留样人 / 时间</span><span>{{ selectedSlot.sample.sampleByName || '-' }} · {{ fmtTime(selectedSlot.sample.sampleAt) }}</span></div>
          <div class="detail-row"><span class="detail-label">保存至</span><span>{{ fmtTime(selectedSlot.sample.expireAt) }}</span></div>
          <div class="detail-row"><span class="detail-label">保存期状态</span>
            <span :class="sampleStatusClass(selectedSlot.sample)">{{ sampleStatusLabel(selectedSlot.sample) }}</span>
          </div>
          <div v-if="selectedSlot.sample.mealDate !== todayStr()" class="detail-tip">
            该留样属于 {{ selectedSlot.sample.mealDate }} 餐次，仍在柜内保存或已超期未销毁，计入柜位占用但不计入「当日应留清单」已留统计。
          </div>
          <div v-else-if="selectedSlot.sample.status === 'PENDING_SUPPLEMENT'" class="detail-tip">
            该留样为补录待审批状态，已计入当日应留与柜位占用，请在审批通过后核对。
          </div>
          <div v-else class="detail-tip">占用格位不可修改编号、停用或删除；请先完成到期销毁释放格位。</div>
        </template>
        <div v-else-if="selectedSlot.status === 'OCCUPIED'" class="detail-tip">
          格位标记为占用，但未匹配到在柜留样记录，请核对留样台账。
        </div>
        <div v-else class="detail-empty">当前无在柜留样，该格位可正常登记或维护。</div>
      </div>
      <template #footer>
        <el-button size="small" @click="slotDetailVisible = false">关闭</el-button>
        <template v-if="canWriteCabinet && selectedSlot && selectedSlot.status !== 'OCCUPIED'">
          <el-button size="small" @click="editSelectedSlot">编辑编号</el-button>
          <el-button size="small" @click="toggleSelectedSlot">{{ isActive(selectedSlot, cabinetTab) ? '停用' : '启用' }}</el-button>
          <el-button type="danger" size="small" @click="removeSelectedSlot">删除</el-button>
        </template>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, computed, onMounted, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import http from '../api'
import { useAuthStore } from '../stores/auth'
import { can, ROLE_MATRIX, isGlobalRole } from '../utils/permissions'

const auth = useAuthStore()
const route = useRoute()
const VALID_TABS = ['dishes', 'canteens', 'cabinets', 'suppliers', 'rules', 'users', 'permissions']
const tab = ref(VALID_TABS.includes(route.query.tab) ? route.query.tab : 'dishes')
const keyword = ref('')
const page = ref(1)
const pageSize = 20
const loading = ref(false)
const saving = ref(false)
const dialogVisible = ref(false)
const slotBatchVisible = ref(false)
const editing = ref(null)
const currentTab = ref(null)
const form = ref({})

const dishes = ref([]), canteens = ref([]), windows = ref([]), cabinets = ref([]), slots = ref([])
const suppliers = ref([]), ingredients = ref([]), rules = ref([]), users = ref([]), permissions = ref({})
const windowBindings = ref([])
const cabinetTemps = ref({}), sampleByCode = ref({})
const slotDetailVisible = ref(false), selectedSlot = ref(null), selectedCabinet = ref(null)
const permissionRows = computed(() => Object.values(permissions.value))

const canteenName = id => canteens.value.find(c => c.id === id)?.name || '-'
const cabinetName = id => cabinets.value.find(c => c.id === id)?.name || '-'
const supplierName = id => suppliers.value.find(s => s.id === id)?.name || '-'
const roleName = code => ROLE_MATRIX[code]?.label || code
const mark = v => v ? '✓' : '—'

const STATUS_OPTIONS = [{ label: '启用', value: 'ACTIVE' }, { label: '停用', value: 'DISABLED' }]
const MEAL_OPTIONS = [{ label: '早餐', value: 'BREAKFAST' }, { label: '午餐', value: 'LUNCH' }, { label: '晚餐', value: 'DINNER' }]
const canteenOptions = () => canteens.value.map(x => ({ label: x.name + '（' + x.code + '）', value: x.id }))
const cabinetOptions = () => cabinets.value.map(x => ({ label: x.name + '（' + x.code + '）', value: x.id }))
const supplierOptions = () => suppliers.value.map(x => ({ label: x.name + '（' + x.code + '）', value: x.id }))
const roleOptions = () => Object.entries(ROLE_MATRIX).map(([value, v]) => ({ label: v.label + '（' + value + '）', value }))

const TABS = [
  {
    name: 'dishes', label: '菜品库', item: '菜品', resource: 'dishes', rows: dishes, roles: ['ADMIN', 'INSPECTOR'],
    columns: [
      { prop: 'code', label: '编码', width: 110 },
      { prop: 'name', label: '菜品名称', minWidth: 160 },
      { prop: 'category', label: '类别', width: 100 },
      { prop: 'isHighRisk', label: '高风险', width: 90, type: 'custom', render: r => r.isHighRisk ? '<span class="tag tag-danger">是</span>' : '<span class="tag tag-muted">否</span>' },
      { prop: 'mustSample', label: '必留样', width: 90, formatter: r => r.mustSample ? '是' : '否' },
      { prop: 'status', label: '状态', width: 90, type: 'status' }
    ],
    fields: [
      { prop: 'code', label: '菜品编码', required: true },
      { prop: 'name', label: '菜品名称', required: true },
      { prop: 'category', label: '类别', type: 'select', required: true,
        options: [{ label: '热菜', value: '热菜' }, { label: '凉菜', value: '凉菜' }, { label: '汤品', value: '汤品' },
                  { label: '面点', value: '面点' }, { label: '主食', value: '主食' }, { label: '其他', value: '其他' }] },
      { prop: 'isHighRisk', label: '高风险菜品', type: 'switch' },
      { prop: 'mustSample', label: '必须留样', type: 'switch' },
      { prop: 'status', label: '状态', type: 'select', options: STATUS_OPTIONS }
    ],
    note: '菜品停用后不再进入新增菜谱的可选范围，但不影响历史留样记录与追溯。'
  },
  {
    name: 'canteens', label: '餐厅与窗口', item: '窗口', resource: 'windows', rows: windows, roles: ['ADMIN', 'MANAGER', 'SAFETY', 'INSPECTOR'],
    columns: [
      { prop: 'code', label: '窗口编码', width: 110 },
      { prop: 'name', label: '窗口名称', minWidth: 160 },
      { prop: 'canteenId', label: '所属餐厅', minWidth: 150, formatter: r => canteenName(r.canteenId) },
      { prop: 'status', label: '状态', width: 90, type: 'status' }
    ],
    fields: [
      { prop: 'canteenId', label: '所属餐厅', type: 'select', required: true, options: canteenOptions },
      { prop: 'code', label: '窗口编码', required: true },
      { prop: 'name', label: '窗口名称', required: true },
      { prop: 'status', label: '状态', type: 'select', options: STATUS_OPTIONS }
    ],
    extraResource: 'canteens', extraItem: '餐厅',
    note: '窗口按餐厅归属，不区分楼层；已产生菜谱或留样记录的窗口仅可停用，不允许删除。'
  },
  {
    name: 'cabinets', label: '留样柜与格位', item: '格位', resource: 'slots', rows: slots,
    columns: [
      { prop: 'cabinetId', label: '所属专柜', minWidth: 160, formatter: r => cabinetName(r.cabinetId) },
      { prop: 'code', label: '格位编号', width: 100 },
      { prop: 'status', label: '格位状态', width: 100, type: 'status' },
      { prop: 'currentSampleCode', label: '当前留样码', minWidth: 190 }
    ],
    fields: [
      { prop: 'cabinetId', label: '所属专柜', type: 'select', required: true, options: cabinetOptions },
      { prop: 'code', label: '格位编号', required: true, placeholder: '如 A09' }
    ],
    extraResource: 'cabinets', extraItem: '留样专柜',
    note: '格位占用时禁止删除或修改编号；可通过「批量生成格位」按专柜快速扩容。'
  },
  {
    name: 'suppliers', label: '供应商与食材', item: '食材', resource: 'ingredients', rows: ingredients, roles: ['ADMIN', 'INSPECTOR'],
    columns: [
      { prop: 'code', label: '食材编码', width: 110 },
      { prop: 'name', label: '食材名称', width: 150 },
      { prop: 'supplierId', label: '供应商', minWidth: 210, formatter: r => supplierName(r.supplierId) },
      { prop: 'status', label: '状态', width: 90, type: 'status' }
    ],
    fields: [
      { prop: 'code', label: '食材编码', required: true },
      { prop: 'name', label: '食材名称', required: true },
      { prop: 'supplierId', label: '供应商', type: 'select', required: true, options: supplierOptions },
      { prop: 'status', label: '状态', type: 'select', options: STATUS_OPTIONS }
    ],
    extraResource: 'suppliers', extraItem: '供应商',
    note: '食材与供应商信息直接支撑留样全链追溯；删除食材会同步清理菜谱配比关联。'
  },
  {
    name: 'rules', label: '合规规则', item: '规则', resource: 'rules', rows: rules, systemLevel: true, roles: ['ADMIN', 'INSPECTOR'],
    columns: [
      { prop: 'ruleCode', label: '规则编码', width: 200 },
      { prop: 'ruleName', label: '规则名称', width: 180 },
      { prop: 'ruleValue', label: '阈值', width: 100 },
      { prop: 'description', label: '依据说明', minWidth: 260 },
      { prop: 'enabled', label: '启用', width: 80, type: 'status' }
    ],
    fields: [
      { prop: 'ruleCode', label: '规则编码', required: true, placeholder: '如 MIN_WEIGHT_G' },
      { prop: 'ruleName', label: '规则名称', required: true },
      { prop: 'ruleValue', label: '阈值', required: true },
      { prop: 'enabled', label: '启用', type: 'switch' },
      { prop: 'description', label: '依据说明', placeholder: '填写法规或管理依据' }
    ],
    note: '仅系统管理员可维护。核心留样规则（125g / 48h / 0~8℃）的实际执行以 application.yml 配置为准。'
  },
  {
    name: 'users', label: '人员与角色', item: '人员', resource: 'users', rows: users, systemLevel: true, roles: ['ADMIN', 'INSPECTOR'],
    columns: [
      { prop: 'username', label: '账号', width: 130 },
      { prop: 'realName', label: '姓名', width: 110 },
      { prop: 'roleCode', label: '角色', width: 130, formatter: r => roleName(r.roleCode) },
      { prop: 'canteenId', label: '所属餐厅', minWidth: 140, formatter: r => canteenName(r.canteenId) },
      { prop: 'phone', label: '联系电话', width: 130 },
      { prop: 'status', label: '状态', width: 90, type: 'status' }
    ],
    fields: [
      { prop: 'username', label: '账号', required: true },
      { prop: 'realName', label: '姓名', required: true },
      { prop: 'password', label: '密码', type: 'password', required: true, placeholder: '至少 6 位，新增必填' },
      { prop: 'roleCode', label: '角色', type: 'select', required: true, options: roleOptions },
      { prop: 'canteenId', label: '所属餐厅', type: 'select', options: canteenOptions, showWhen: r => ['MANAGER', 'SAFETY', 'SAMPLER'].includes(r.roleCode) },
      { prop: 'phone', label: '联系电话' },
      { prop: 'status', label: '状态', type: 'select', options: STATUS_OPTIONS }
    ],
    note: '仅系统管理员可维护。每个餐厅固定 1 名餐厅经理、1 名食品安全员、至少 2 名留样员（支撑双人复核销毁）；管理员与监管只读为全局账号，无需绑定餐厅。已产生留样、审批或告警处置记录的人员仅可停用；系统须保留至少一名启用的管理员。'
  }
]

const cabinetTab = TABS.find(t => t.name === 'cabinets')

// 组合档案页中的附属实体（餐厅、留样专柜、供应商）使用独立的表单与接口配置
const EXTRA_TABS = {
  canteens: {
    item: '餐厅', resource: 'canteens',
    fields: [
      { prop: 'code', label: '餐厅编码', required: true, placeholder: '如 C04' },
      { prop: 'name', label: '餐厅名称', required: true, placeholder: '如 春晖餐厅' },
      { prop: 'address', label: '位置描述', placeholder: '如 校园南区' },
      { prop: 'status', label: '状态', type: 'select', options: STATUS_OPTIONS }
    ]
  },
  cabinets: {
    item: '留样专柜', resource: 'cabinets',
    fields: [
      { prop: 'canteenId', label: '所属餐厅', type: 'select', required: true, options: canteenOptions },
      { prop: 'code', label: '专柜编码', required: true, placeholder: '如 CAB-D' },
      { prop: 'name', label: '专柜名称', required: true, placeholder: '如 春晖留样专柜 D' },
      { prop: 'location', label: '所在位置', placeholder: '如 春晖餐厅留样间' },
      { prop: 'minTemp', label: '温控下限(℃)', type: 'number', precision: 1, min: -20, max: 30, default: 0 },
      { prop: 'maxTemp', label: '温控上限(℃)', type: 'number', precision: 1, min: -20, max: 30, default: 8 },
      { prop: 'status', label: '状态', type: 'select', options: STATUS_OPTIONS }
    ]
  },
  suppliers: {
    item: '供应商', resource: 'suppliers',
    fields: [
      { prop: 'code', label: '供应商编码', required: true, placeholder: '如 S007' },
      { prop: 'name', label: '供应商名称', required: true },
      { prop: 'contact', label: '联系人' },
      { prop: 'phone', label: '联系电话' },
      { prop: 'licenseNo', label: '许可证号' },
      { prop: 'status', label: '状态', type: 'select', options: STATUS_OPTIONS }
    ]
  }
}

const mealMap = { BREAKFAST: '早餐', LUNCH: '午餐', DINNER: '晚餐' }
const todayStr = () => {
  const d = new Date()
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
}
const isOverdue = sample => !!sample && (sample.status === 'EXPIRED'
  || (sample.expireAt && new Date(sample.expireAt) <= new Date()))
const sampleStatusLabel = sample => sample.status === 'PENDING_SUPPLEMENT' ? '补录待审'
  : (isOverdue(sample) ? '超期未销毁' : '在柜保存中')
const sampleStatusClass = sample => sample.status === 'PENDING_SUPPLEMENT' ? 'tag tag-warning'
  : (isOverdue(sample) ? 'tag tag-danger' : 'tag tag-success')
const slotTag = sample => {
  const day = sample.mealDate === todayStr() ? '今日' : String(sample.mealDate || '').slice(5)
  const meal = mealMap[sample.mealType] || sample.mealType || ''
  if (isOverdue(sample)) return `${day} · 超期`
  if (sample.status === 'PENDING_SUPPLEMENT') return `${day} · 待审`
  return `${day} ${meal}`
}
const slotStats = computed(() => {
  const occupied = slots.value.filter(s => s.status === 'OCCUPIED')
  const samples = occupied.map(s => sampleByCode.value[s.currentSampleCode] || null)
  return {
    occupied: occupied.length,
    empty: slots.value.filter(s => s.status === 'EMPTY').length,
    disabled: slots.value.filter(s => s.status === 'DISABLED').length,
    today: samples.filter(x => x && x.mealDate === todayStr()).length,
    prior: samples.filter(x => x && x.mealDate !== todayStr()).length,
    overdue: samples.filter(x => isOverdue(x)).length,
    pending: samples.filter(x => x && x.status === 'PENDING_SUPPLEMENT').length
  }
})
const slotStatusLabel = s => s.status === 'OCCUPIED' ? '占用' : (s.status === 'DISABLED' ? '停用' : '空闲')
const shortCode = code => code ? '#' + code.split('-').pop() : ''
const fmtTime = v => v ? String(v).replace('T', ' ').slice(0, 16) : '-'
const slotTitle = s => {
  const sample = enrichSlot(s).sample
  if (sample) {
    return `${s.code} · ${sample.dishName} ${sample.weightG}g · ${sample.mealDate} ${mealMap[sample.mealType] || ''} · ${sampleStatusLabel(sample)} · ${s.currentSampleCode}`
  }
  return `${s.code} · ${slotStatusLabel(s)}`
}
function enrichSlot(s, hit = false) {
  const raw = sampleByCode.value[s.currentSampleCode] || null
  const inCabinet = raw && raw.status !== 'DESTROYED' && raw.status !== 'REJECTED'
  return { ...s, sample: s.status === 'OCCUPIED' && inCabinet ? raw : null, hit }
}
function slotMatches(s, kw) {
  const sample = sampleByCode.value[s.currentSampleCode]
  return [s.code, s.currentSampleCode, sample?.dishName].join(' ').toLowerCase().includes(kw)
}
const cabinetViews = computed(() => cabinets.value.map(cab => {
  const list = slots.value.filter(s => s.cabinetId === cab.id)
  const temp = cabinetTemps.value[cab.id] || {}
  const temperature = temp.temperature ?? null
  const tempAlarmed = temperature !== null &&
    ((cab.minTemp !== null && temperature < cab.minTemp) || (cab.maxTemp !== null && temperature > cab.maxTemp))
  return {
    cabinet: cab,
    slots: list,
    occupied: list.filter(s => s.status === 'OCCUPIED').length,
    temperature,
    tempAlarmed
  }
}))
const filteredCabinetViews = computed(() => {
  const kw = keyword.value.trim().toLowerCase()
  return cabinetViews.value.map(cv => {
    const cabMatch = !kw || [cv.cabinet.name, cv.cabinet.code, cv.cabinet.location, canteenName(cv.cabinet.canteenId)]
      .join(' ').toLowerCase().includes(kw)
    const list = (cabMatch ? cv.slots : cv.slots.filter(s => slotMatches(s, kw)))
      .map(s => enrichSlot(s, !!kw && !cabMatch))
    // 无搜索词时保留暂无格位的专柜，便于新增专柜后立即显示并继续扩容
    if (!kw) return { ...cv, slots: list }
    return (cabMatch || list.length) ? { ...cv, slots: list } : null
  }).filter(Boolean)
})
function poolCount(windowId, mealType) {
  return windowBindings.value.filter(b => b.windowId === windowId && b.mealType === mealType).length
}
const canteenViews = computed(() => {
  const kw = keyword.value.trim().toLowerCase()
  return canteens.value.map(c => {
    const matchCanteen = !kw || [c.name, c.code, c.address].join(' ').toLowerCase().includes(kw)
    const ws = windows.value.filter(w => w.canteenId === c.id)
      .filter(w => matchCanteen || [w.name, w.code].join(' ').toLowerCase().includes(kw))
    if (!kw || matchCanteen || ws.length) return { canteen: c, windows: ws }
    return null
  }).filter(Boolean)
})
const canteenViewStats = computed(() => {
  const all = canteenViews.value.flatMap(cv => cv.windows)
  return {
    totalWindows: all.length,
    activeWindows: all.filter(w => w.status === 'ACTIVE').length,
    disabledWindows: all.filter(w => w.status !== 'ACTIVE').length
  }
})
function openSlotDetail(s, cab) {
  selectedSlot.value = enrichSlot(s)
  selectedCabinet.value = cab
  slotDetailVisible.value = true
}
async function editSelectedSlot() {
  const row = selectedSlot.value
  slotDetailVisible.value = false
  openEdit(cabinetTab, row)
}
async function toggleSelectedSlot() {
  const row = selectedSlot.value
  slotDetailVisible.value = false
  await toggleStatus(cabinetTab, row)
}
async function removeSelectedSlot() {
  const row = selectedSlot.value
  slotDetailVisible.value = false
  await remove(cabinetTab, row)
}

const roleCode = computed(() => auth.user?.roleCode)
const canMasterEdit = computed(() => can(roleCode.value, 'MASTER_EDIT'))
const canSystemAdmin = computed(() => can(roleCode.value, 'SYSTEM_ADMIN'))
const scoped = computed(() => !isGlobalRole(roleCode.value))          // 餐厅角色：仅本餐厅
const canManageCanteens = computed(() => canSystemAdmin.value)         // 餐厅档案仅管理员
const canWriteWindows = computed(() => canMasterEdit.value)            // 管理员全量 / 经理仅本餐厅
const canWriteCabinet = computed(() => canMasterEdit.value)
const visibleTabs = computed(() => TABS.filter(t => !t.roles || t.roles.includes(roleCode.value)))
const pageSubtitle = computed(() => scoped.value
  ? `仅展示所属餐厅（${auth.canteenName || '本餐厅'}）的窗口、留样专柜与格位；菜品库、合规规则、人员角色按角色权限开放`
  : '餐厅、窗口、专柜格位、菜品、供应商、合规规则与人员角色的维护与权限管控')
const permHint = computed(() => {
  const label = ROLE_MATRIX[roleCode.value]?.label || '用户'
  if (canSystemAdmin.value) return label + ' · 可维护全部档案与系统配置'
  if (canMasterEdit.value) return label + ' · 仅可维护本餐厅档案，系统配置只读'
  return label + ' · 基础档案只读'
})
const writableResources = computed(() => {
  if (canSystemAdmin.value) return ['dishes', 'windows', 'cabinets', 'slots', 'ingredients', 'suppliers', 'rules', 'users']
  if (canMasterEdit.value) return ['dishes', 'windows', 'cabinets', 'slots']
  return []
})
const tabWritable = t => writableResources.value.includes(t.resource)

function currentRows(resource) {
  return TABS.find(t => t.resource === resource)?.rows.value || []
}
function filteredRows(t) {
  const kw = keyword.value.trim().toLowerCase()
  const list = t.rows.value || []
  if (!kw) return list
  return list.filter(row => {
    const values = t.columns.map(c => (c.formatter ? c.formatter(row) : row[c.prop]) ?? '')
    return values.join(' ').toLowerCase().includes(kw) || JSON.stringify(row).toLowerCase().includes(kw)
  })
}
function pagedRows(t) {
  const list = filteredRows(t)
  const start = (page.value - 1) * pageSize
  return list.slice(start, start + pageSize)
}
function isActive(row, t) {
  if (t.resource === 'rules') return !!row.enabled
  if (t.resource === 'slots') return row.status !== 'DISABLED'
  return row.status === 'ACTIVE'
}
function statusText(row, t) {
  if (t.resource === 'rules') return row.enabled ? '启用' : '停用'
  if (t.resource === 'slots') {
    if (row.status === 'DISABLED') return '停用'
    return row.status === 'OCCUPIED' ? '占用' : '空闲'
  }
  return row.status === 'ACTIVE' ? '启用' : '停用'
}
function statusClass(row, t) {
  if (t.resource === 'slots') return row.status === 'OCCUPIED' ? 'tag tag-info' : (row.status === 'DISABLED' ? 'tag tag-muted' : 'tag tag-success')
  return isActive(row, t) ? 'tag tag-success' : 'tag tag-muted'
}
function fieldOptions(f) {
  return typeof f.options === 'function' ? f.options() : (f.options || [])
}
function forResource(resource) {
  return TABS.find(t => t.resource === resource)
}

async function loadAll() {
  loading.value = true
  try {
    const global = isGlobalRole(roleCode.value)
    const empty = { data: [] }
    // 非全局角色不拉取全量共享档案（供应商/食材/规则/人员）与菜品库，避免无谓的越权请求
    const [a, b, c, d, e, f, g, h, i, j, k, l, m] = await Promise.all([
      global ? http.get('/api/meta/dishes') : Promise.resolve(empty),
      http.get('/api/meta/canteens').catch(() => empty),
      http.get('/api/meta/windows').catch(() => empty),
      http.get('/api/meta/cabinets').catch(() => empty),
      http.get('/api/meta/slots').catch(() => empty),
      global ? http.get('/api/meta/suppliers') : Promise.resolve(empty),
      global ? http.get('/api/meta/ingredients') : Promise.resolve(empty),
      http.get('/api/meta/rules').catch(() => empty),
      global ? http.get('/api/meta/users') : Promise.resolve(empty),
      http.get('/api/meta/permissions'),
      http.get('/api/dashboard/summary').catch(() => ({ data: {} })),
      http.get('/api/samples').catch(() => ({ data: [] })),
      http.get('/api/window-dishes').catch(() => ({ data: [] }))
    ])
    dishes.value = a.data; canteens.value = b.data; windows.value = c.data; cabinets.value = d.data
    slots.value = e.data; suppliers.value = f.data; ingredients.value = g.data; rules.value = h.data
    users.value = i.data; permissions.value = j.data
    cabinetTemps.value = Object.fromEntries((k.data?.cabinetTemps || []).map(x => [x.cabinetId, x]))
    sampleByCode.value = Object.fromEntries((l.data || []).filter(x => x.sampleCode).map(x => [x.sampleCode, x]))
    windowBindings.value = m.data || []
  } finally { loading.value = false }
}
watch(tab, () => { keyword.value = ''; page.value = 1 })
watch(keyword, () => { page.value = 1 })

const dialogTitle = computed(() => {
  const t = currentTab.value
  if (!t) return ''
  return editing.value ? '编辑' + t.item : '新增' + t.item
})
const currentFields = computed(() => {
  const fields = currentTab.value?.fields || []
  if (currentTab.value?.resource === 'users') {
    return fields
      .filter(f => !f.showWhen || f.showWhen(form.value))
      .map(f => (editing.value && f.prop === 'password')
        ? { ...f, required: false, placeholder: '留空表示不修改密码' } : f)
  }
  // 餐厅角色只能维护本餐厅：所属餐厅字段锁定为当前登录餐厅
  return fields.map(f => (scoped.value && f.prop === 'canteenId') ? { ...f, locked: true, fixedValue: auth.user?.canteenId } : f)
})

function openCreate(t, preset = {}) {
  currentTab.value = t
  editing.value = null
  form.value = {}
  const scopedCanteen = scoped.value ? canteens.value[0]?.id : undefined
  for (const f of t.fields) {
    if (f.type === 'switch') form.value[f.prop] = f.prop === 'mustSample' || f.prop === 'enabled'
    else if (f.type === 'select' && f.prop === 'status') form.value[f.prop] = 'ACTIVE'
    else if (f.type === 'number') form.value[f.prop] = f.default ?? 0
    // 餐厅角色新建窗口/专柜/格位时自动归属本餐厅
    else if (scoped.value && f.prop === 'canteenId') form.value[f.prop] = scopedCanteen
    else form.value[f.prop] = undefined
  }
  Object.assign(form.value, preset)
  dialogVisible.value = true
}
function openEdit(t, row) {
  currentTab.value = t
  editing.value = row
  form.value = {}
  for (const f of t.fields) {
    let v = row[f.prop]
    if (f.type === 'switch') v = !!v
    if (f.type === 'number' && v !== null && v !== undefined && v !== '') v = Number(v)
    if (f.type === 'select' && f.prop === 'status') v = v || 'ACTIVE'
    form.value[f.prop] = v
  }
  dialogVisible.value = true
}
async function submitForm() {
  const t = currentTab.value
  const body = { ...form.value }
  if (t.resource === 'users') {
    if (!body.password) delete body.password
    if (body.canteenId === '') body.canteenId = null
    // 管理员与监管只读为全局账号，不绑定餐厅
    if (['ADMIN', 'INSPECTOR'].includes(body.roleCode)) body.canteenId = null
  }
  // 餐厅角色无权维护其他餐厅：写入时始终以登录账号所属餐厅为准
  if (scoped.value && ['windows', 'cabinets'].includes(t.resource)) {
    body.canteenId = auth.user?.canteenId
  }
  if (t.resource === 'rules' && body.enabled === undefined) body.enabled = true
  saving.value = true
  try {
    if (editing.value) await http.put(`/api/meta/${t.resource}/${editing.value.id}`, body)
    else await http.post(`/api/meta/${t.resource}`, body)
    ElMessage.success(editing.value ? '已保存修改' : '新增成功')
    dialogVisible.value = false
    await loadAll()
  } catch { /* 错误提示由 http 拦截器统一展示，保留弹窗便于修改 */ }
  finally { saving.value = false }
}
async function toggleStatus(t, row) {
  const active = isActive(row, t)
  const next = active ? 'DISABLED' : 'ACTIVE'
  try {
    await ElMessageBox.confirm(
      `确认${active ? '停用' : '启用'}「${row.name || row.ruleName || row.realName || row.code}」？停用后不影响历史留样与追溯数据。`,
      active ? '停用确认' : '启用确认', { type: 'warning', confirmButtonText: '确认', cancelButtonText: '取消' }
    )
    await http.patch(`/api/meta/${t.resource}/${row.id}/status`, { status: next })
    ElMessage.success(active ? '已停用' : '已启用')
    await loadAll()
  } catch { /* 取消或业务拦截，错误提示由拦截器展示 */ }
}
async function remove(t, row) {
  const name = row.name || row.ruleName || row.realName || row.code
  try {
    await ElMessageBox.confirm(
      `确认删除「${name}」？已被菜谱、留样或业务记录引用的档案将被系统拦截，此类档案请改用「停用」。`,
      '删除确认', { type: 'error', confirmButtonText: '确认删除', cancelButtonText: '取消' }
    )
    await http.delete(`/api/meta/${t.resource}/${row.id}`)
    ElMessage.success('已删除')
    await loadAll()
  } catch { /* 取消或引用完整性拦截，错误提示由拦截器展示 */ }
}

const slotForm = ref({ cabinetId: null, prefix: 'A', startNo: 9, count: 8 })
function openSlotBatch() {
  const cab = cabinets.value[0]
  slotForm.value = { cabinetId: cab?.id ?? null, prefix: cab?.code?.replace('CAB-', '') || 'A', startNo: 1, count: 8 }
  slotBatchVisible.value = true
}
watch(() => slotForm.value.cabinetId, id => {
  const cab = cabinets.value.find(c => c.id === id)
  if (cab) slotForm.value.prefix = cab.code.replace('CAB-', '')
})
async function submitSlotBatch() {
  saving.value = true
  try {
    const res = await http.post('/api/meta/slots/generate', slotForm.value)
    ElMessage.success(`已生成 ${res.data.length} 个空闲格位`)
    slotBatchVisible.value = false
    await loadAll()
  } catch { /* 错误提示由 http 拦截器统一展示 */ }
  finally { saving.value = false }
}

onMounted(loadAll)
</script>

<style scoped>
.perm-hint { font-size: 12px; color: var(--text-secondary); border: 1px solid var(--border); background: var(--bg-surface); padding: 5px 10px; border-radius: var(--radius); }
.tab-toolbar { display: flex; flex-wrap: wrap; gap: 12px; align-items: center; margin-bottom: 14px; }
.search-input { width: 300px; max-width: 100%; }
.read-only-tag { font-size: 12px; color: var(--text-muted); border: 1px solid var(--border); padding: 4px 10px; border-radius: var(--radius); }
.panel-note { font-size: 12px; color: var(--text-muted); margin-top: 12px; }
.table-pager { display: flex; justify-content: flex-end; margin-top: 12px; }

.cabinet-summary { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 12px;
  padding: 10px 12px; border: 1px solid var(--border); background: var(--bg-subtle); border-radius: var(--radius); margin-bottom: 14px; }
.cabinet-legend { display: flex; flex-wrap: wrap; gap: 16px; font-size: 12px; color: var(--text-secondary); }
.legend-item { display: inline-flex; align-items: center; gap: 6px; }
.legend-dot { width: 8px; height: 8px; border-radius: 2px; display: inline-block; }
.dot-occupied { background: var(--brand); }
.dot-empty { background: var(--success); }
.dot-disabled { background: var(--text-muted); }
.summary-note { font-size: 12px; color: var(--text-muted); }

.cabinet-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 14px; }
@media (max-width: 1100px) { .cabinet-grid { grid-template-columns: 1fr; } }
.cabinet-unit { border: 1px solid var(--border-strong); border-top: 3px solid var(--brand);
  border-radius: var(--radius); background: var(--bg-surface); overflow: hidden; }
.cabinet-unit.is-disabled { border-top-color: var(--text-muted); }
.cabinet-head { display: flex; justify-content: space-between; align-items: flex-start; gap: 12px;
  padding: 12px 14px; border-bottom: 1px solid var(--border); }
.cabinet-head-main { min-width: 0; }
.cabinet-name-line { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.cabinet-name { font-size: 15px; font-weight: 600; }
.cabinet-code { font-size: 12px; color: var(--text-secondary); font-family: ui-monospace, SFMono-Regular, Consolas, monospace; }
.cabinet-meta { font-size: 12px; color: var(--text-secondary); margin-top: 5px; display: flex; flex-wrap: wrap; gap: 6px; }
.cabinet-meta .sep { color: var(--border-strong); }
.cabinet-head-side { text-align: right; flex-shrink: 0; }
.cabinet-temp { display: flex; align-items: baseline; justify-content: flex-end; gap: 6px; }
.temp-value { font-size: 18px; font-weight: 600; font-variant-numeric: tabular-nums; color: var(--brand); }
.temp-label { font-size: 11px; color: var(--text-muted); }
.temp-alarm .temp-value, .temp-alarm .temp-label { color: var(--danger); }
.cabinet-count { font-size: 12px; color: var(--text-secondary); margin-top: 2px; font-variant-numeric: tabular-nums; }
.cabinet-head-actions { display: flex; align-items: center; gap: 4px; padding: 4px 10px;
  border-bottom: 1px solid var(--border); background: var(--bg-subtle); }
.add-slot-btn { margin-left: auto; }
.cabinet-body { padding: 12px; background: var(--bg-subtle); }
.slot-grid { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 8px; }
@media (max-width: 700px) { .slot-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); } }
.slot-cell { appearance: none; font-family: inherit; text-align: left; cursor: pointer;
  background: var(--bg-surface); border: 1px solid var(--border); border-left: 3px solid var(--border-strong);
  border-radius: var(--radius); padding: 8px 9px; min-height: 74px; }
.slot-cell:hover { border-color: var(--brand); }
.slot-top { display: flex; align-items: center; justify-content: space-between; gap: 4px; }
.slot-code { font-size: 13px; font-weight: 600; font-variant-numeric: tabular-nums; }
.slot-badge { font-size: 11px; padding: 1px 5px; border-radius: 2px; white-space: nowrap; }
.slot-occupied { background: var(--brand-tint); border-color: #C7D9EA; border-left-color: var(--brand); }
.slot-occupied .slot-badge { color: var(--brand); background: #DCE8F4; }
.slot-empty .slot-badge { color: var(--success); background: var(--success-bg); }
.slot-disabled { background: var(--bg-page); border-style: dashed; color: var(--text-muted); }
.slot-disabled .slot-badge { color: var(--text-secondary); }
.slot-hit { outline: 2px solid var(--brand); outline-offset: -2px; }
.slot-dish { font-size: 12px; color: var(--text-primary); margin-top: 6px;
  overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.slot-code-sub { font-size: 11px; color: var(--text-secondary);
  font-family: ui-monospace, SFMono-Regular, Consolas, monospace; margin-top: 1px; }
.slot-day { font-size: 11px; color: var(--text-secondary); margin-top: 4px; }
.slot-day.day-overdue { color: var(--danger); font-weight: 500; }
.slot-day.day-pending { color: var(--warning); }
.slot-overdue { background: var(--danger-bg); border-color: #F0C4BE; border-left-color: var(--danger); }
.slot-overdue:hover { border-color: var(--danger); }
.slot-idle { font-size: 12px; color: var(--text-muted); margin-top: 8px; }
.org-section { margin-top: 16px; border: 1px solid var(--border); border-radius: var(--radius); overflow: hidden; }
.org-head { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 10px;
  padding: 12px 14px; border-bottom: 1px solid var(--border); background: var(--bg-surface); }
.org-name-line { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.org-name { font-size: 15px; font-weight: 600; }
.org-code { font-size: 12px; color: var(--text-secondary); font-family: ui-monospace, SFMono-Regular, Consolas, monospace; }
.org-meta { display: flex; gap: 6px; font-size: 12px; color: var(--text-secondary); margin-top: 4px; }
.org-actions { display: flex; flex-wrap: wrap; align-items: center; gap: 4px; }
.window-cards { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 10px;
  padding: 12px; background: var(--bg-subtle); }
.org-window-card { background: var(--bg-surface); border: 1px solid var(--border); border-left: 3px solid var(--brand);
  border-radius: var(--radius); padding: 10px 12px; }
.org-window-card.is-disabled { border-left-color: var(--border-strong); color: var(--text-muted); }
.ow-head { display: flex; align-items: center; justify-content: space-between; gap: 8px; }
.ow-code { font-size: 11px; color: var(--text-secondary); font-family: ui-monospace, SFMono-Regular, Consolas, monospace; }
.ow-name { font-size: 14px; font-weight: 600; margin-top: 6px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.org-window-card.is-disabled .ow-name { color: var(--text-secondary); }
.ow-pools { display: flex; flex-wrap: wrap; align-items: center; gap: 10px; margin-top: 8px; padding-top: 8px;
  border-top: 1px solid var(--border); font-size: 12px; color: var(--text-secondary); font-variant-numeric: tabular-nums; }
.ow-pools strong { color: var(--text-primary); font-weight: 600; }
.ow-pools-label { margin-left: auto; font-size: 11px; color: var(--text-muted); }
.ow-actions { display: flex; align-items: center; gap: 6px; margin-top: 6px; }
.org-empty { grid-column: 1 / -1; padding: 20px; text-align: center; color: var(--text-muted); font-size: 13px; }
@media (max-width: 1100px) { .window-cards { grid-template-columns: repeat(2, minmax(0, 1fr)); } }
@media (max-width: 700px) { .window-cards { grid-template-columns: 1fr; } }

.cabinet-empty, .empty-state { padding: 24px; text-align: center; color: var(--text-muted); font-size: 13px; }
.slot-detail .detail-row { display: flex; gap: 12px; padding: 8px 0; border-bottom: 1px solid var(--border); font-size: 13px; }
.detail-label { width: 110px; flex-shrink: 0; color: var(--text-secondary); }
.mono { font-family: ui-monospace, SFMono-Regular, Consolas, monospace; }
.detail-tip { margin-top: 12px; padding: 8px 10px; background: var(--warning-bg); color: var(--warning);
  border: 1px solid #F2D9A8; border-radius: var(--radius); font-size: 12px; }
.detail-empty { margin-top: 12px; padding: 10px; background: var(--bg-subtle); color: var(--text-secondary);
  border: 1px solid var(--border); border-radius: var(--radius); font-size: 12px; }
</style>
