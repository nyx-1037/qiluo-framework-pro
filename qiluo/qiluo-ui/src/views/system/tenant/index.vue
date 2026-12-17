<script setup lang="ts">
// 租户管理（=公司组织，ADR-02；超管专用页，02 契约 §5.1）
// 页面结构对齐既有 system 管理页：筛选区 + n-data-table + 弹窗表单 + v-hasPermi + 字典下拉
import type { VNode } from 'vue'
import { SearchOutline, AddOutline, TrashOutline } from '@vicons/ionicons5'
import { NSpace, NSwitch } from 'naive-ui'
import type { DataTableColumns, DataTableRowKey, FormInst, FormRules } from 'naive-ui'
import {
  listTenant,
  getTenant,
  addTenant,
  updateTenant,
  changeTenantStatus,
  delTenant,
  tenantAdminCandidates,
  assignTenantAdmin,
  switchTenantView,
} from '@/api/system'
import type { TenantInfo, UserOption } from '@/types/api'
import { useUserStore } from '@/stores/user'
import { useDict } from '@/stores/dict'
import { formatTime } from '@/utils/format'
import { STATUS } from '@/constants/common'

defineOptions({ name: 'Tenant' })

const userStore = useUserStore()
const { sys_normal_disable } = useDict('sys_normal_disable')

// 渲染函数内权限判断（v-hasPermi 指令仅可用于模板）
function hasPerm(...perms: string[]) {
  const permissions = userStore.permissions
  return permissions.includes('*:*:*') || perms.some((p) => permissions.includes(p))
}

// ============ 列表 ============
const loading = ref(false)
const data = ref<TenantInfo[]>([])
const checkedRowKeys = ref<DataTableRowKey[]>([])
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
const queryParams = reactive({ tenantName: '', tenantCode: '', status: null as string | null })

async function getList() {
  loading.value = true
  try {
    const res = await listTenant({
      pageNum: pagination.page,
      pageSize: pagination.pageSize,
      tenantName: queryParams.tenantName || undefined,
      tenantCode: queryParams.tenantCode || undefined,
      status: queryParams.status ?? undefined,
    })
    data.value = res.rows ?? []
    pagination.itemCount = res.total ?? 0
    checkedRowKeys.value = []
  } finally {
    loading.value = false
  }
}

function handleReset() {
  queryParams.tenantName = ''
  queryParams.tenantCode = ''
  queryParams.status = null
  pagination.page = 1
  getList()
}

const columns = computed<DataTableColumns<TenantInfo>>(() => [
  { type: 'selection' },
  { title: '编号', key: 'tenantId', width: 70 },
  { title: '公司名称', key: 'tenantName', minWidth: 150, ellipsis: { tooltip: true } },
  { title: '租户编码', key: 'tenantCode', width: 130, className: 'mono' },
  { title: '联系人', key: 'contactUserName', width: 100, render: (row) => row.contactUserName || '-' },
  { title: '联系电话', key: 'contactPhone', width: 120, render: (row) => row.contactPhone || '-' },
  { title: '用户数', key: 'userCount', width: 80, render: (row) => String(row.userCount ?? 0) },
  {
    title: '状态',
    key: 'status',
    width: 80,
    render(row) {
      // 平台默认租户（tenantId==1）禁停用（US-03 边界）：开关直接禁用
      return h(NSwitch, {
        value: row.status === STATUS.NORMAL,
        size: 'small',
        disabled: !hasPerm('system:tenant:changeStatus') || row.tenantId === 1,
        'onUpdate:value': (val: boolean) => handleStatusChange(row, val),
      })
    },
  },
  {
    title: '创建时间',
    key: 'createTime',
    width: 170,
    render: (row) => formatTime(row.createTime),
  },
  {
    title: '操作',
    key: 'action',
    width: 300,
    render(row) {
      const btns: VNode[] = []
      if (hasPerm('system:tenant:edit')) {
        btns.push(
          h(
            NButton,
            { size: 'small', quaternary: true, type: 'primary', onClick: () => openForm(row) },
            { default: () => '编辑' },
          ),
        )
      }
      if (hasPerm('system:tenant:assignAdmin')) {
        btns.push(
          h(
            NButton,
            { size: 'small', quaternary: true, type: 'primary', onClick: () => openAssignAdmin(row) },
            { default: () => '分配管理员' },
          ),
        )
      }
      if (hasPerm('system:tenant:switch')) {
        btns.push(
          h(
            NButton,
            {
              size: 'small',
              quaternary: true,
              type: 'warning',
              disabled: row.status !== STATUS.NORMAL,
              title: row.status !== STATUS.NORMAL ? '停用租户禁止进入视角' : undefined,
              onClick: () => handleSwitchView(row),
            },
            { default: () => '进入视角' },
          ),
        )
      }
      if (hasPerm('system:tenant:remove')) {
        btns.push(
          h(
            NButton,
            { size: 'small', quaternary: true, type: 'error', onClick: () => handleDelete([row.tenantId], row) },
            { default: () => '删除' },
          ),
        )
      }
      return h(NSpace, { size: 2, wrap: false }, { default: () => btns })
    },
  },
])

async function handleStatusChange(row: TenantInfo, val: boolean) {
  const status = val ? STATUS.NORMAL : STATUS.DISABLE
  const disableTip =
    '确认停用该公司？停用后该公司全部在线用户将被强制下线，且无法登录（数据保留）。'
  window.$dialog?.warning({
    title: val ? '启用确认' : '停用确认',
    content: val ? `确认启用「${row.tenantName}」？启用后用户可重新登录。` : disableTip,
    positiveText: val ? '启用' : '停用',
    negativeText: '取消',
    onPositiveClick: async () => {
      try {
        await changeTenantStatus(row.tenantId, status)
        row.status = status
        window.$message?.success('状态修改成功')
      } catch {
        getList()
      }
    },
  })
}

function handleDelete(ids: Array<number | string>, row?: TenantInfo) {
  // 删除守卫预判：有用户（含停用用户）的租户服务端必拒，前端先行拦截给明确提示（US-05 AC1）
  const count = row?.userCount ?? 0
  if (count > 0) {
    window.$dialog?.error({
      title: '无法删除',
      content: `该租户下存在 ${count} 个用户，请先处理后再删除。`,
      positiveText: '知道了',
    })
    return
  }
  const tip = ids.length > 1 ? `是否删除选中的 ${ids.length} 个租户？` : `是否删除「${row?.tenantName ?? ''}」？删除后不可恢复。`
  window.$dialog?.warning({
    title: '删除确认',
    content: tip,
    positiveText: '删除',
    negativeText: '取消',
    onPositiveClick: async () => {
      await delTenant(ids)
      window.$message?.success('删除成功')
      getList()
    },
  })
}

// ============ 进入租户视角（US-26：切换后重拉 getInfo + getRouters） ============
function handleSwitchView(row: TenantInfo) {
  window.$dialog?.warning({
    title: '进入租户视角',
    content: `进入后菜单与数据将限定于「${row.tenantName}」，顶部会显示视角横幅，可随时退出。是否继续？`,
    positiveText: '进入',
    negativeText: '取消',
    onPositiveClick: async () => {
      await switchTenantView(row.tenantId)
      window.$message?.success(`已进入「${row.tenantName}」视角`)
      // 整页刷新走路由守卫：自动重拉 getInfo + getRouters（视角菜单/数据全量切换，避免残留旧路由）
      window.location.href = '/dashboard'
    },
  })
}

// ============ 新增 / 编辑弹窗 ============
const showForm = ref(false)
const isEdit = ref(false)
const formRef = ref<FormInst | null>(null)
const form = reactive<Partial<TenantInfo>>({
  tenantId: undefined,
  tenantCode: '',
  tenantName: '',
  contactUserName: '',
  contactPhone: '',
  status: STATUS.NORMAL,
  remark: '',
})
const formRules: FormRules = {
  tenantCode: [
    { required: true, message: '请输入租户编码', trigger: 'blur' },
    { pattern: /^[a-zA-Z][a-zA-Z0-9_]*$/, message: '以字母开头，仅限字母/数字/下划线', trigger: 'blur' },
    { max: 64, message: '长度不能超过 64 个字符', trigger: 'blur' },
  ],
  tenantName: [
    { required: true, message: '请输入公司名称', trigger: 'blur' },
    { max: 50, message: '长度不能超过 50 个字符', trigger: 'blur' },
  ],
  contactUserName: { max: 50, message: '长度不能超过 50 个字符', trigger: 'blur' },
  contactPhone: { pattern: /^1[3-9]\d{9}$/, message: '请输入正确的手机号码', trigger: 'blur' },
}

function openForm(row?: TenantInfo) {
  isEdit.value = !!row
  Object.assign(form, {
    tenantId: undefined,
    tenantCode: '',
    tenantName: '',
    contactUserName: '',
    contactPhone: '',
    status: STATUS.NORMAL,
    remark: '',
  })
  showForm.value = true
  if (row?.tenantId) {
    getTenant(row.tenantId).then((res) => {
      Object.assign(form, res.data ?? {})
    })
  }
}

function submitForm() {
  formRef.value?.validate(async (errors) => {
    if (errors) return
    if (isEdit.value) {
      await updateTenant(form)
      window.$message?.success('修改成功')
    } else {
      await addTenant(form)
      window.$message?.success('新增成功')
    }
    showForm.value = false
    getList()
  })
}

// ============ 分配管理员弹窗（US-04：远程搜索，全量替换语义） ============
const showAssign = ref(false)
const assignSubmitting = ref(false)
const assignModel = reactive<{ tenantId: number; tenantName: string; userId: number | null }>({
  tenantId: 0,
  tenantName: '',
  userId: null,
})
// 远程搜索选项（回显用 current 项 + 搜索结果合并，保证已选名称可见而非裸 ID）
const adminOptions = ref<Array<{ value: number; label: string }>>([])
const adminSearching = ref(false)

async function searchAdmins(keyword: string) {
  if (!assignModel.tenantId) return
  adminSearching.value = true
  try {
    const res = await tenantAdminCandidates(assignModel.tenantId, {
      userName: keyword || undefined,
      pageNum: 1,
      pageSize: 20,
    })
    const options = (res.rows ?? []).map((u: UserOption) => ({
      value: u.userId,
      label: `${u.nickName}（${u.userName}）`,
    }))
    // 保留已选项（避免搜索后当前值只剩 ID）
    const selected = adminOptions.value.find((o) => o.value === assignModel.userId)
    if (selected && !options.some((o) => o.value === selected.value)) options.unshift(selected)
    adminOptions.value = options
  } finally {
    adminSearching.value = false
  }
}

function openAssignAdmin(row: TenantInfo) {
  assignModel.tenantId = row.tenantId
  assignModel.tenantName = row.tenantName ?? ''
  assignModel.userId = null
  adminOptions.value = []
  showAssign.value = true
  getTenant(row.tenantId).then((res) => {
    const current = (res.admins ?? [])[0]
    if (current) {
      adminOptions.value = [{ value: current.userId, label: `${current.nickName}（${current.userName}）` }]
      assignModel.userId = current.userId
    }
  })
}

async function submitAssign() {
  if (!assignModel.userId) {
    window.$message?.warning('请选择管理员')
    return
  }
  assignSubmitting.value = true
  try {
    await assignTenantAdmin(assignModel.tenantId, assignModel.userId)
    window.$message?.success('分配管理员成功（该用户权限即时生效）')
    showAssign.value = false
    getList()
  } finally {
    assignSubmitting.value = false
  }
}

onMounted(getList)
</script>

<template>
  <div class="page">
    <n-card class="ql-card" title="公司组织（租户管理）">
      <n-form label-placement="left" :label-width="70" inline>
        <n-form-item label="公司名称">
          <n-input
            v-model:value="queryParams.tenantName"
            placeholder="请输入公司名称"
            clearable
            @keyup.enter="getList"
          />
        </n-form-item>
        <n-form-item label="租户编码">
          <n-input
            v-model:value="queryParams.tenantCode"
            placeholder="请输入租户编码"
            clearable
            @keyup.enter="getList"
          />
        </n-form-item>
        <n-form-item label="状态">
          <n-select
            v-model:value="queryParams.status"
            :options="sys_normal_disable"
            placeholder="状态"
            clearable
            style="width: 140px"
            label-field="dictLabel"
            value-field="dictValue"
          />
        </n-form-item>
        <n-form-item>
          <n-space>
            <n-button type="primary" @click="getList">
              <template #icon><n-icon :component="SearchOutline" :size="16" /></template>
              搜索
            </n-button>
            <n-button @click="handleReset">重置</n-button>
          </n-space>
        </n-form-item>
      </n-form>

      <n-space class="toolbar">
        <n-button v-hasPermi="['system:tenant:add']" type="primary" @click="openForm()">
          <template #icon><n-icon :component="AddOutline" :size="16" /></template>
          新增
        </n-button>
        <n-button
          v-hasPermi="['system:tenant:remove']"
          type="error"
          ghost
          :disabled="!checkedRowKeys.length"
          @click="handleDelete(checkedRowKeys as number[])"
        >
          <template #icon><n-icon :component="TrashOutline" :size="16" /></template>
          批量删除
        </n-button>
      </n-space>

      <n-data-table
        v-model:checked-row-keys="checkedRowKeys"
        remote
        :columns="columns"
        :data="data"
        :loading="loading"
        :pagination="pagination"
        :row-key="(row: TenantInfo) => row.tenantId"
        :scroll-x="1280"
      />
    </n-card>

    <!-- 新增/编辑租户 -->
    <n-modal v-model:show="showForm" preset="card" :title="isEdit ? '编辑租户' : '新增租户'" style="width: 560px">
      <n-form ref="formRef" :model="form" :rules="formRules" label-placement="left" :label-width="90">
        <n-form-item label="公司名称" path="tenantName">
          <n-input v-model:value="form.tenantName" :maxlength="50" show-count placeholder="请输入公司名称" />
        </n-form-item>
        <n-form-item label="租户编码" path="tenantCode">
          <n-input v-model:value="form.tenantCode" :maxlength="64" placeholder="以字母开头，仅字母/数字/下划线" />
        </n-form-item>
        <n-form-item label="联系人" path="contactUserName">
          <n-input v-model:value="form.contactUserName" :maxlength="50" placeholder="请输入联系人（选填）" />
        </n-form-item>
        <n-form-item label="联系电话" path="contactPhone">
          <n-input v-model:value="form.contactPhone" :maxlength="11" placeholder="请输入联系电话（选填）" />
        </n-form-item>
        <n-form-item label="状态" path="status">
          <n-radio-group v-model:value="form.status">
            <n-radio v-for="d in sys_normal_disable" :key="d.dictValue" :value="d.dictValue">
              {{ d.dictLabel }}
            </n-radio>
          </n-radio-group>
        </n-form-item>
        <n-form-item label="备注" path="remark">
          <n-input v-model:value="form.remark" type="textarea" placeholder="请输入备注" />
        </n-form-item>
      </n-form>
      <template #footer>
        <n-space justify="end">
          <n-button @click="showForm = false">取消</n-button>
          <n-button type="primary" @click="submitForm">确定</n-button>
        </n-space>
      </template>
    </n-modal>

    <!-- 分配管理员 -->
    <n-modal v-model:show="showAssign" preset="card" title="分配管理员" style="width: 480px">
      <n-form label-placement="left" :label-width="90">
        <n-form-item label="公司">
          <n-input :value="assignModel.tenantName" disabled />
        </n-form-item>
        <n-form-item label="管理员">
          <n-select
            v-model:value="assignModel.userId"
            :options="adminOptions"
            :loading="adminSearching"
            filterable
            remote
            clearable
            placeholder="输入账号搜索该公司启用中的用户"
            @search="searchAdmins"
          />
        </n-form-item>
        <n-alert type="info" :bordered="false" :show-icon="false">
          全量替换语义：保存后该公司管理员将变更为所选用户，双方权限即时生效。
        </n-alert>
      </n-form>
      <template #footer>
        <n-space justify="end">
          <n-button @click="showAssign = false">取消</n-button>
          <n-button type="primary" :loading="assignSubmitting" @click="submitAssign">确定</n-button>
        </n-space>
      </template>
    </n-modal>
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

:deep(.mono) {
  font-family: var(--ql-font-mono, 'JetBrains Mono', monospace);
  font-size: 12px;
}
</style>
