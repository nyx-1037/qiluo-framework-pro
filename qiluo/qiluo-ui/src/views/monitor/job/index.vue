<script setup lang="ts">
// 定时任务管理（并发调度引擎）：任务定义 CRUD / 启停 / 手动执行 / 执行日志
// 触发、并发（SERIAL/PARALLEL）、执行域（CLUSTER/INSTANCE）均由调度引擎即时生效，
// 无需重启；执行日志（含跳过原因）可由数据清理策略按保留天数自动清理
import { NTag, NSpace, NSwitch } from 'naive-ui'
import type { DataTableColumns } from 'naive-ui'
import type { FormInst, FormRules } from 'naive-ui'
import type { VNode } from 'vue'
import {
  AddOutline,
  TrashOutline,
  DocumentTextOutline,
  SearchOutline,
} from '@vicons/ionicons5'
import {
  listJobs,
  getJob,
  getJobHandlers,
  addJob,
  updateJob,
  deleteJobs,
  changeJobStatus,
  runJob,
  listJobLogs,
  cleanJobLogs,
} from '@/api/monitor'
import type { ScheduledTask, ScheduledTaskLog, TaskRunRecord } from '@/api/monitor'
import {
  JOB_TRIGGER_TYPE,
  JOB_CONCURRENCY,
  JOB_SCOPE,
  JOB_OUTCOME,
  JOB_SKIP_CODE,
  JOB_TRIGGER_SOURCE,
  STATUS,
} from '@/constants/common'
import { formatTime } from '@/utils/format'
import { useUserStore } from '@/stores/user'

defineOptions({ name: 'Job' })

const userStore = useUserStore()

function hasPerm(...perms: string[]) {
  const permissions = userStore.permissions
  return permissions.includes('*:*:*') || perms.some((p) => permissions.includes(p))
}

const triggerTypeOptions = [
  { label: 'Cron 表达式', value: JOB_TRIGGER_TYPE.CRON },
  { label: '固定频率（秒）', value: JOB_TRIGGER_TYPE.FIXED_RATE },
  { label: '固定延迟（秒）', value: JOB_TRIGGER_TYPE.FIXED_DELAY },
]

const concurrencyOptions = [
  { label: '串行（上次未结束则跳过）', value: JOB_CONCURRENCY.SERIAL },
  { label: '并行（允许多次并发）', value: JOB_CONCURRENCY.PARALLEL },
]

const scopeOptions = [
  { label: '集群单实例（分布式锁互斥）', value: JOB_SCOPE.CLUSTER },
  { label: '每节点都执行', value: JOB_SCOPE.INSTANCE },
]

const OUTCOME_META: Record<string, { label: string; tag: 'success' | 'error' | 'warning' | 'default' }> = {
  [JOB_OUTCOME.SUCCESS]: { label: '成功', tag: 'success' },
  [JOB_OUTCOME.FAILED]: { label: '失败', tag: 'error' },
  [JOB_OUTCOME.TIMEOUT]: { label: '超时', tag: 'warning' },
  [JOB_OUTCOME.SKIPPED]: { label: '跳过', tag: 'default' },
}

const SKIP_CODE_META: Record<string, string> = {
  [JOB_SKIP_CODE.RUNNING]: '节点内上次未结束',
  [JOB_SKIP_CODE.CLUSTER_BUSY]: '其他节点执行中',
  [JOB_SKIP_CODE.LOCK_FAIL]: '集群锁不可用',
  [JOB_SKIP_CODE.DISABLED]: '任务已停用',
  [JOB_SKIP_CODE.NO_HANDLER]: '执行器缺失',
}

const TRIGGER_SOURCE_META: Record<string, string> = {
  [JOB_TRIGGER_SOURCE.SCHEDULE]: '定时触发',
  [JOB_TRIGGER_SOURCE.MANUAL]: '手动执行',
  [JOB_TRIGGER_SOURCE.STARTUP]: '启动触发',
}

// ============ 任务列表 ============
const loading = ref(false)
const list = ref<ScheduledTask[]>([])
const query = reactive({
  taskKey: '',
  taskName: '',
  enabled: null as string | null,
})
const pagination = reactive({
  page: 1,
  pageSize: 10,
  showSizePicker: true,
  pageSizes: [10, 20, 50],
  itemCount: 0,
  prefix: (info: { itemCount: number | undefined }) => `共 ${info.itemCount ?? 0} 条`,
  onChange: (page: number) => {
    pagination.page = page
    getList()
  },
  onUpdatePageSize: (size: number) => {
    pagination.pageSize = size
    pagination.page = 1
    getList()
  },
})

async function getList() {
  loading.value = true
  try {
    const res = await listJobs({
      pageNum: pagination.page,
      pageSize: pagination.pageSize,
      taskKey: query.taskKey || undefined,
      taskName: query.taskName || undefined,
      enabled: query.enabled ?? undefined,
    })
    list.value = res.rows ?? []
    pagination.itemCount = res.total ?? 0
  } finally {
    loading.value = false
  }
}

function resetQuery() {
  query.taskKey = ''
  query.taskName = ''
  query.enabled = null
  pagination.page = 1
  getList()
}

function triggerText(row: ScheduledTask) {
  if (row.triggerType === JOB_TRIGGER_TYPE.CRON) return row.cronExpr || '-'
  const label = row.triggerType === JOB_TRIGGER_TYPE.FIXED_RATE ? '固定频率' : '固定延迟'
  return `${label} ${row.fixedSeconds ?? 0} 秒`
}

function durationText(ms?: number | null) {
  if (ms === null || ms === undefined) return '-'
  return ms >= 1000 ? `${(ms / 1000).toFixed(2)} s` : `${ms} ms`
}

const columns = computed<DataTableColumns<ScheduledTask>>(() => [
  { title: '编号', key: 'taskId', width: 80 },
  {
    title: '任务键',
    key: 'taskKey',
    minWidth: 130,
    render: (r) => h('span', { class: 'mono' }, r.taskKey ?? '-'),
  },
  { title: '任务名称', key: 'taskName', minWidth: 110, render: (r) => r.taskName || '-' },
  {
    title: '执行器',
    key: 'handlerBean',
    minWidth: 170,
    render: (r) => h('span', { class: 'mono' }, r.handlerBean ?? '-'),
  },
  { title: '触发规则', key: 'triggerType', minWidth: 150, render: (r) => triggerText(r) },
  {
    title: '并发',
    key: 'concurrency',
    width: 90,
    render: (r) => (r.concurrency === JOB_CONCURRENCY.SERIAL ? '串行' : '并行'),
  },
  {
    title: '执行域',
    key: 'scope',
    width: 100,
    render: (r) => (r.scope === JOB_SCOPE.CLUSTER ? '集群单实例' : '每节点'),
  },
  {
    title: '状态',
    key: 'enabled',
    width: 90,
    render: (r) => {
      const enabled = r.enabled === STATUS.NORMAL
      if (!hasPerm('monitor:job:changeStatus')) {
        return h(
          NTag,
          { size: 'small', type: enabled ? 'success' : 'default', bordered: false },
          { default: () => (enabled ? '启用' : '停用') },
        )
      }
      return h(NSwitch, {
        value: enabled,
        size: 'small',
        onUpdateValue: (v: boolean) => handleChangeStatus(r, v),
      })
    },
  },
  {
    title: '最近结果',
    key: 'lastResult',
    width: 100,
    render: (r) => {
      const meta = OUTCOME_META[r.lastResult ?? '']
      return meta
        ? h(NTag, { size: 'small', type: meta.tag, bordered: false }, { default: () => meta.label })
        : h('span', {}, '-')
    },
  },
  { title: '累计执行', key: 'runCount', width: 90 },
  {
    title: '最近执行时间',
    key: 'lastRunTime',
    width: 165,
    render: (r) => (r.lastRunTime ? formatTime(r.lastRunTime) : '-'),
  },
  {
    title: '操作',
    key: 'action',
    width: 210,
    fixed: 'right',
    render: (r) => {
      const btns: VNode[] = []
      if (hasPerm('monitor:job:queryLog')) {
        btns.push(h('button', { class: 'ql-inline-btn', type: 'button', onClick: () => openLogs(r.taskKey) }, '日志'))
      }
      if (hasPerm('monitor:job:run')) {
        btns.push(h('button', { class: 'ql-inline-btn', type: 'button', onClick: () => handleRun(r) }, '执行'))
      }
      if (hasPerm('monitor:job:edit')) {
        btns.push(h('button', { class: 'ql-inline-btn', type: 'button', onClick: () => openEdit(r) }, '编辑'))
      }
      if (hasPerm('monitor:job:remove')) {
        btns.push(h('button', { class: 'ql-inline-btn', type: 'button', onClick: () => handleRemove(r) }, '删除'))
      }
      return h(NSpace, { size: 6, wrap: false }, { default: () => btns })
    },
  },
])

// ============ 新增 / 编辑 ============
const modalShow = ref(false)
const modalSaving = ref(false)
const modalTitle = ref('新增任务')
const formRef = ref<FormInst | null>(null)
const handlers = ref<string[]>([])
const isEdit = ref(false)

// 任务表单模型（字段宽类型，避免 as const 常量收窄为字面量）
interface JobForm {
  taskId: number | undefined
  taskKey: string
  taskName: string
  handlerBean: string | null
  triggerType: string
  cronExpr: string
  fixedSeconds: number | null
  concurrency: string
  scope: string
  timeoutMs: number | null
  enabled: string
  remark: string
}

const emptyForm = (): JobForm => ({
  taskId: undefined,
  taskKey: '',
  taskName: '',
  handlerBean: null,
  triggerType: JOB_TRIGGER_TYPE.CRON,
  cronExpr: '',
  fixedSeconds: null,
  concurrency: JOB_CONCURRENCY.SERIAL,
  scope: JOB_SCOPE.CLUSTER,
  timeoutMs: null,
  enabled: STATUS.NORMAL,
  remark: '',
})
const form = ref<JobForm>(emptyForm())

const rules: FormRules = {
  taskKey: [
    { required: true, message: '请输入任务键', trigger: 'blur' },
    { pattern: /^[A-Za-z][A-Za-z0-9_]*$/, message: '字母开头，仅含字母/数字/下划线', trigger: 'blur' },
  ],
  taskName: [{ required: true, message: '请输入任务名称', trigger: 'blur' }],
  handlerBean: [{ required: true, type: 'string', message: '请选择任务执行器', trigger: 'change' }],
}

async function loadHandlers() {
  const res = await getJobHandlers()
  handlers.value = res.data ?? []
}

async function openAdd() {
  isEdit.value = false
  modalTitle.value = '新增任务'
  form.value = emptyForm()
  modalShow.value = true
  await loadHandlers()
}

async function openEdit(row: ScheduledTask) {
  isEdit.value = true
  modalTitle.value = '编辑任务'
  await loadHandlers()
  const res = await getJob(row.taskKey ?? '')
  const detail = res.data ?? row
  form.value = {
    taskId: detail.taskId,
    taskKey: detail.taskKey ?? '',
    taskName: detail.taskName ?? '',
    handlerBean: detail.handlerBean ?? null,
    triggerType: detail.triggerType ?? JOB_TRIGGER_TYPE.CRON,
    cronExpr: detail.cronExpr ?? '',
    fixedSeconds: detail.fixedSeconds ?? null,
    concurrency: detail.concurrency ?? JOB_CONCURRENCY.SERIAL,
    scope: detail.scope ?? JOB_SCOPE.CLUSTER,
    timeoutMs: detail.timeoutMs ?? null,
    enabled: detail.enabled ?? STATUS.NORMAL,
    remark: detail.remark ?? '',
  }
  modalShow.value = true
}

async function submit() {
  await formRef.value?.validate()
  if (
    form.value.triggerType !== JOB_TRIGGER_TYPE.CRON &&
    (form.value.fixedSeconds === null || form.value.fixedSeconds <= 0)
  ) {
    window.$message?.warning('固定周期任务必须填写大于 0 的周期秒数')
    return
  }
  if (form.value.triggerType === JOB_TRIGGER_TYPE.CRON && !form.value.cronExpr) {
    window.$message?.warning('Cron 任务必须填写 Cron 表达式')
    return
  }
  modalSaving.value = true
  try {
    if (isEdit.value) {
      await updateJob(form.value)
      window.$message?.success('任务已更新，触发器已重建')
    } else {
      await addJob(form.value)
      window.$message?.success('任务已创建并注册调度')
    }
    modalShow.value = false
    getList()
  } finally {
    modalSaving.value = false
  }
}

// ============ 启停 / 手动执行 / 删除 ============
async function handleChangeStatus(row: ScheduledTask, value: boolean) {
  await changeJobStatus(row.taskId!, value ? STATUS.NORMAL : STATUS.DISABLE)
  window.$message?.success(value ? '任务已启用' : '任务已停用')
  getList()
}

function handleRun(row: ScheduledTask) {
  window.$dialog?.warning({
    title: '手动执行',
    content: `确定立即执行任务「${row.taskName}」吗？将与定时触发走同一套并发/集群准入控制。`,
    positiveText: '执行',
    negativeText: '取消',
    onPositiveClick: async () => {
      const res = await runJob(row.taskKey ?? '')
      const record: TaskRunRecord = res.data ?? {}
      const duration = record.durationMs ? `（耗时 ${durationText(record.durationMs)}）` : ''
      if (record.outcome === JOB_OUTCOME.SUCCESS) window.$message?.success(`执行成功${duration}`)
      else if (record.outcome === JOB_OUTCOME.SKIPPED)
        window.$message?.warning(`已跳过：${SKIP_CODE_META[record.skipCode ?? ''] ?? record.message ?? ''}`)
      else if (record.outcome === JOB_OUTCOME.TIMEOUT) window.$message?.warning(`执行超时${duration}`)
      else window.$message?.error(`执行失败：${record.message ?? '未知原因'}`)
      getList()
    },
  })
}

function handleRemove(row: ScheduledTask) {
  window.$dialog?.warning({
    title: '删除确认',
    content: `确定删除任务「${row.taskName}」吗？删除后立即注销调度，执行日志保留。`,
    positiveText: '删除',
    negativeText: '取消',
    onPositiveClick: async () => {
      await deleteJobs([row.taskId!])
      window.$message?.success('删除成功')
      getList()
    },
  })
}

// ============ 执行日志抽屉 ============
const logDrawerShow = ref(false)
const logLoading = ref(false)
const logs = ref<ScheduledTaskLog[]>([])
const logQuery = reactive({
  taskKey: null as string | null,
  outcome: null as string | null,
  triggerSource: null as string | null,
})
const logPagination = reactive({
  page: 1,
  pageSize: 10,
  showSizePicker: true,
  pageSizes: [10, 20, 50],
  itemCount: 0,
  prefix: (info: { itemCount: number | undefined }) => `共 ${info.itemCount ?? 0} 条`,
  onChange: (page: number) => {
    logPagination.page = page
    getLogs()
  },
  onUpdatePageSize: (size: number) => {
    logPagination.pageSize = size
    logPagination.page = 1
    getLogs()
  },
})

async function getLogs() {
  logLoading.value = true
  try {
    const res = await listJobLogs({
      pageNum: logPagination.page,
      pageSize: logPagination.pageSize,
      taskKey: logQuery.taskKey ?? undefined,
      outcome: logQuery.outcome ?? undefined,
      triggerSource: logQuery.triggerSource ?? undefined,
    })
    logs.value = res.rows ?? []
    logPagination.itemCount = res.total ?? 0
  } finally {
    logLoading.value = false
  }
}

function openLogs(taskKey?: string) {
  logQuery.taskKey = taskKey ?? null
  logQuery.outcome = null
  logQuery.triggerSource = null
  logPagination.page = 1
  logDrawerShow.value = true
  getLogs()
}

function resetLogQuery() {
  logQuery.taskKey = null
  logQuery.outcome = null
  logQuery.triggerSource = null
  logPagination.page = 1
  getLogs()
}

function handleCleanLogs() {
  window.$dialog?.warning({
    title: '清空确认',
    content: '是否清空所有任务执行日志？此操作不可恢复。',
    positiveText: '清空',
    negativeText: '取消',
    onPositiveClick: async () => {
      await cleanJobLogs()
      window.$message?.success('清空成功')
      getLogs()
    },
  })
}

const logColumns = computed<DataTableColumns<ScheduledTaskLog>>(() => [
  { title: '编号', key: 'logId', width: 80 },
  {
    title: '任务',
    key: 'taskName',
    minWidth: 120,
    render: (r) => h('span', {}, r.taskName || r.taskKey || '-'),
  },
  {
    title: '结果',
    key: 'outcome',
    width: 90,
    render: (r) => {
      const meta = OUTCOME_META[r.outcome ?? '']
      return meta
        ? h(NTag, { size: 'small', type: meta.tag, bordered: false }, { default: () => meta.label })
        : h('span', {}, r.outcome ?? '-')
    },
  },
  {
    title: '跳过原因',
    key: 'skipCode',
    width: 140,
    render: (r) => (r.skipCode ? SKIP_CODE_META[r.skipCode] ?? r.skipCode : '-'),
  },
  {
    title: '触发来源',
    key: 'triggerSource',
    width: 100,
    render: (r) => TRIGGER_SOURCE_META[r.triggerSource ?? ''] ?? r.triggerSource ?? '-',
  },
  { title: '执行节点', key: 'nodeId', minWidth: 160, render: (r) => h('span', { class: 'mono' }, r.nodeId || '-') },
  { title: 'RunID', key: 'runId', minWidth: 150, render: (r) => h('span', { class: 'mono' }, r.runId || '-') },
  { title: '耗时', key: 'durationMs', width: 100, render: (r) => durationText(r.durationMs) },
  { title: '触发时刻', key: 'fireTime', width: 165, render: (r) => (r.fireTime ? formatTime(r.fireTime) : '-') },
  { title: '执行信息', key: 'msg', minWidth: 200, render: (r) => r.msg || '-' },
])

onMounted(() => {
  getList()
})
</script>

<template>
  <div class="page">
    <n-card class="ql-card">
      <n-form label-placement="left" :label-width="70" inline>
        <n-form-item label="任务键">
          <n-input v-model:value="query.taskKey" placeholder="请输入任务键" clearable @keyup.enter="pagination.page = 1; getList()" />
        </n-form-item>
        <n-form-item label="任务名称">
          <n-input v-model:value="query.taskName" placeholder="请输入任务名称" clearable @keyup.enter="pagination.page = 1; getList()" />
        </n-form-item>
        <n-form-item label="状态">
          <n-select
            v-model:value="query.enabled"
            :options="[
              { label: '启用', value: STATUS.NORMAL },
              { label: '停用', value: STATUS.DISABLE },
            ]"
            placeholder="全部"
            clearable
            style="width: 120px"
          />
        </n-form-item>
        <n-form-item>
          <n-space>
            <n-button type="primary" @click="pagination.page = 1; getList()">
              <template #icon><n-icon :component="SearchOutline" :size="16" /></template>
              搜索
            </n-button>
            <n-button @click="resetQuery">重置</n-button>
          </n-space>
        </n-form-item>
      </n-form>

      <n-space class="toolbar">
        <n-button v-hasPermi="['monitor:job:add']" type="primary" @click="openAdd">
          <template #icon><n-icon :component="AddOutline" :size="16" /></template>
          新增
        </n-button>
        <n-button v-hasPermi="['monitor:job:queryLog']" @click="openLogs()">
          <template #icon><n-icon :component="DocumentTextOutline" :size="16" /></template>
          执行日志
        </n-button>
      </n-space>

      <n-data-table
        remote
        :columns="columns"
        :data="list"
        :loading="loading"
        :pagination="pagination"
        :row-key="(row: ScheduledTask) => row.taskId!"
        :scroll-x="1600"
        size="small"
      />
      <p class="table-tip">
        引擎参数（线程池/锁降级策略）在 <span class="mono">application.yml: qiluo.scheduling.*</span>；
        CLUSTER 任务凭分布式锁竞争执行权，宕机节点 30 秒后自动移交；CRON 错过的触发点不补跑（防爆发）。
      </p>
    </n-card>

    <!-- ======== 新增 / 编辑 ======== -->
    <n-modal
      v-model:show="modalShow"
      :title="modalTitle"
      preset="card"
      style="width: 560px"
      :bordered="false"
      size="medium"
    >
      <n-form
        ref="formRef"
        :model="form"
        :rules="rules"
        label-placement="left"
        label-width="100"
        :show-feedback="false"
      >
        <n-form-item path="taskKey" label="任务键">
          <n-input v-model:value="form.taskKey" placeholder="字母开头，仅含字母/数字/下划线" :disabled="isEdit" />
        </n-form-item>
        <n-form-item path="taskName" label="任务名称">
          <n-input v-model:value="form.taskName" placeholder="请输入任务名称" />
        </n-form-item>
        <n-form-item path="handlerBean" label="执行器">
          <n-select
            v-model:value="form.handlerBean"
            :options="handlers.map((h) => ({ label: h, value: h }))"
            placeholder="选择 ScheduledTaskHandler Bean"
            filterable
          />
        </n-form-item>
        <n-form-item label="触发类型">
          <n-select v-model:value="form.triggerType" :options="triggerTypeOptions" />
        </n-form-item>
        <n-form-item v-if="form.triggerType === JOB_TRIGGER_TYPE.CRON" label="Cron 表达式">
          <n-input v-model:value="form.cronExpr" placeholder="6 位：秒 分 时 日 月 周，如 0 0 4 * * ?" />
        </n-form-item>
        <n-form-item v-else label="周期（秒）">
          <n-input-number v-model:value="form.fixedSeconds" :min="1" style="width: 100%" placeholder="大于 0 的秒数" />
        </n-form-item>
        <n-form-item label="并发策略">
          <n-select v-model:value="form.concurrency" :options="concurrencyOptions" />
        </n-form-item>
        <n-form-item label="执行域">
          <n-select v-model:value="form.scope" :options="scopeOptions" />
        </n-form-item>
        <n-form-item label="超时（毫秒）">
          <n-input-number v-model:value="form.timeoutMs" :min="0" style="width: 100%" placeholder="0 = 不限（仅观察标记）" />
        </n-form-item>
        <n-form-item label="状态">
          <n-switch
            :value="form.enabled === STATUS.NORMAL"
            @update:value="(v: boolean) => (form.enabled = v ? STATUS.NORMAL : STATUS.DISABLE)"
          />
        </n-form-item>
        <n-form-item label="备注">
          <n-input v-model:value="form.remark" type="textarea" :autosize="{ minRows: 2, maxRows: 4 }" placeholder="任务用途说明" />
        </n-form-item>
      </n-form>
      <template #footer>
        <n-space justify="end">
          <n-button @click="modalShow = false">取消</n-button>
          <n-button type="primary" :loading="modalSaving" @click="submit">保存</n-button>
        </n-space>
      </template>
    </n-modal>

    <!-- ======== 执行日志 ======== -->
    <n-drawer v-model:show="logDrawerShow" :width="960" placement="right">
      <n-drawer-content title="任务执行日志" closable>
        <n-form label-placement="left" :label-width="50" inline>
          <n-form-item label="任务">
            <n-select
              v-model:value="logQuery.taskKey"
              :options="list.map((t) => ({ label: t.taskName ?? t.taskKey ?? '', value: t.taskKey ?? '' }))"
              placeholder="全部任务"
              clearable
              filterable
              style="width: 180px"
            />
          </n-form-item>
          <n-form-item label="结果">
            <n-select
              v-model:value="logQuery.outcome"
              :options="Object.entries(OUTCOME_META).map(([value, meta]) => ({ label: meta.label, value }))"
              placeholder="全部"
              clearable
              style="width: 120px"
            />
          </n-form-item>
          <n-form-item label="来源">
            <n-select
              v-model:value="logQuery.triggerSource"
              :options="Object.entries(TRIGGER_SOURCE_META).map(([value, label]) => ({ label, value }))"
              placeholder="全部"
              clearable
              style="width: 120px"
            />
          </n-form-item>
          <n-form-item>
            <n-space>
              <n-button type="primary" @click="logPagination.page = 1; getLogs()">搜索</n-button>
              <n-button @click="resetLogQuery">重置</n-button>
              <n-button v-hasPermi="['monitor:job:removeLog']" type="error" ghost @click="handleCleanLogs">清空</n-button>
            </n-space>
          </n-form-item>
        </n-form>

        <n-data-table
          remote
          :columns="logColumns"
          :data="logs"
          :loading="logLoading"
          :pagination="logPagination"
          :row-key="(row: ScheduledTaskLog) => row.logId!"
          :scroll-x="1500"
          size="small"
        />
        <p class="table-tip">
          每次触发（含跳过）一条记录；runId 贯穿链路、nodeId 标记执行节点，便于多节点排查「这次谁跑的」。
          保留天数在「系统监控-数据清理」（jobLog 目标）配置。
        </p>
      </n-drawer-content>
    </n-drawer>
  </div>
</template>

<style lang="scss" scoped>
.ql-card {
  border: 1px solid var(--ql-border, #ebebeb);
  border-radius: var(--ql-radius);
}

.toolbar {
  margin-bottom: 12px;
}

.table-tip {
  margin: 10px 0 0;
  font-size: 12px;
  color: var(--ql-text-muted, #999);
  line-height: 1.5;
}

.mono {
  font-family: 'JetBrains Mono', monospace;
}

// 行内操作按钮（render 函数内不可用指令组件，用轻量按钮样式）
:global(.ql-inline-btn) {
  padding: 2px 8px;
  font-size: 12px;
  color: var(--ql-primary, #4285f4);
  background: transparent;
  border: 1px solid var(--ql-border, #ebebeb);
  border-radius: 4px;
  cursor: pointer;

  &:hover {
    border-color: var(--ql-primary, #4285f4);
  }
}
</style>
