<script setup lang="ts">
// 岗位管理（租户内平铺分页，02 契约 §5.3；密度对齐既有管理页）
// 交互红线：超管归属公司一律 n-select 选择，禁止手填 ID
import type { VNode } from 'vue'
import { SearchOutline, AddOutline, TrashOutline } from '@vicons/ionicons5'
import { NSpace, NSwitch } from 'naive-ui'
import type { DataTableColumns, DataTableRowKey, FormInst, FormRules } from 'naive-ui'
import {
  listPost,
  getPost,
  addPost,
  updatePost,
  changePostStatus,
  delPost,
  postOptionselect,
  tenantOptionselect,
} from '@/api/system'
import type { OptionSelectItem, PostItem } from '@/types/api'
import { useUserStore } from '@/stores/user'
import { useDict } from '@/stores/dict'
import { STATUS } from '@/constants/common'

defineOptions({ name: 'Post' })

const userStore = useUserStore()
const { sys_normal_disable } = useDict('sys_normal_disable')

function hasPerm(...perms: string[]) {
  const permissions = userStore.permissions
  return permissions.includes('*:*:*') || perms.some((p) => permissions.includes(p))
}

// ============ 超管租户筛选与"所属公司"列（客户端按 tenantId 映射名称，不造服务端字段） ============
const tenantOptions = ref<OptionSelectItem[]>([])
const tenantNameMap = computed(() => {
  const map = new Map<number, string>()
  for (const t of tenantOptions.value) map.set(t.value, t.label)
  return map
})

async function loadTenantOptions() {
  const res = await tenantOptionselect()
  tenantOptions.value = res.data ?? []
}

// ============ 列表 ============
const loading = ref(false)
const data = ref<PostItem[]>([])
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
const queryParams = reactive({
  postName: '',
  postCode: '',
  status: null as string | null,
  tenantId: null as number | null,
})

async function getList() {
  loading.value = true
  try {
    const res = await listPost({
      pageNum: pagination.page,
      pageSize: pagination.pageSize,
      postName: queryParams.postName || undefined,
      postCode: queryParams.postCode || undefined,
      status: queryParams.status ?? undefined,
      tenantId: userStore.isSuperAdmin ? (queryParams.tenantId ?? undefined) : undefined,
    })
    data.value = res.rows ?? []
    pagination.itemCount = res.total ?? 0
    checkedRowKeys.value = []
  } finally {
    loading.value = false
  }
}

function handleReset() {
  queryParams.postName = ''
  queryParams.postCode = ''
  queryParams.status = null
  queryParams.tenantId = null
  pagination.page = 1
  getList()
}

const columns = computed<DataTableColumns<PostItem>>(() => {
  const cols: DataTableColumns<PostItem> = [{ type: 'selection' }, { title: '编号', key: 'postId', width: 70 }]
  if (userStore.isSuperAdmin) {
    cols.push({
      title: '所属公司',
      key: 'tenantId',
      width: 140,
      render: (row) => tenantNameMap.value.get(row.tenantId) ?? String(row.tenantId),
    })
  }
  cols.push(
    { title: '岗位名称', key: 'postName', minWidth: 140, ellipsis: { tooltip: true } },
    { title: '岗位编码', key: 'postCode', width: 140, className: 'mono' },
    { title: '排序', key: 'orderNum', width: 70 },
    {
      title: '状态',
      key: 'status',
      width: 80,
      render(row) {
        return h(NSwitch, {
          value: row.status === STATUS.NORMAL,
          size: 'small',
          disabled: !hasPerm('system:post:changeStatus'),
          'onUpdate:value': (val: boolean) => handleStatusChange(row, val),
        })
      },
    },
    {
      title: '操作',
      key: 'action',
      width: 150,
      render(row) {
        const btns: VNode[] = []
        if (hasPerm('system:post:edit')) {
          btns.push(
            h(
              NButton,
              { size: 'small', quaternary: true, type: 'primary', onClick: () => openForm(row) },
              { default: () => '编辑' },
            ),
          )
        }
        if (hasPerm('system:post:remove')) {
          btns.push(
            h(
              NButton,
              { size: 'small', quaternary: true, type: 'error', onClick: () => handleDelete([row.postId], row) },
              { default: () => '删除' },
            ),
          )
        }
        return h(NSpace, { size: 2, wrap: false }, { default: () => btns })
      },
    },
  )
  return cols
})

async function handleStatusChange(row: PostItem, val: boolean) {
  const status = val ? STATUS.NORMAL : STATUS.DISABLE
  try {
    await changePostStatus(row.postId, status)
    row.status = status
    window.$message?.success('状态修改成功')
  } catch {
    getList()
  }
}

function handleDelete(ids: Array<number | string>, row?: PostItem) {
  const tip = ids.length > 1 ? `是否删除选中的 ${ids.length} 个岗位？` : `是否删除岗位「${row?.postName ?? ''}」？已分配用户的岗位将无法删除。`
  window.$dialog?.warning({
    title: '删除确认',
    content: tip,
    positiveText: '删除',
    negativeText: '取消',
    onPositiveClick: async () => {
      await delPost(ids)
      window.$message?.success('删除成功')
      getList()
    },
  })
}

// ============ 新增 / 编辑弹窗 ============
const showForm = ref(false)
const isEdit = ref(false)
const formRef = ref<FormInst | null>(null)
const form = reactive<Partial<PostItem>>({
  postId: undefined,
  tenantId: undefined,
  postName: '',
  postCode: '',
  orderNum: 0,
  status: STATUS.NORMAL,
})
const formRules = computed<FormRules>(() => {
  const rules: FormRules = {
    postName: [
      { required: true, message: '请输入岗位名称', trigger: 'blur' },
      { max: 50, message: '长度不能超过 50 个字符', trigger: 'blur' },
    ],
    postCode: [
      { required: true, message: '请输入岗位编码', trigger: 'blur' },
      { pattern: /^[a-zA-Z][a-zA-Z0-9_]*$/, message: '以字母开头，仅限字母/数字/下划线', trigger: 'blur' },
      { max: 64, message: '长度不能超过 64 个字符', trigger: 'blur' },
    ],
  }
  // 仅超管需要显式选择归属公司（公司管理员由服务端强制会话租户，表单隐藏该字段）
  if (userStore.isSuperAdmin) {
    rules.tenantId = { required: true, type: 'number', message: '请选择归属公司', trigger: 'change' }
  }
  return rules
})

function openForm(row?: PostItem) {
  isEdit.value = !!row
  Object.assign(form, {
    postId: undefined,
    tenantId: userStore.isSuperAdmin ? (queryParams.tenantId ?? undefined) : undefined,
    postName: '',
    postCode: '',
    orderNum: 0,
    status: STATUS.NORMAL,
  })
  showForm.value = true
  if (row?.postId) {
    getPost(row.postId).then((res) => {
      Object.assign(form, res.data ?? {})
    })
  }
}

function submitForm() {
  formRef.value?.validate(async (errors) => {
    if (errors) return
    if (isEdit.value) {
      await updatePost(form)
      window.$message?.success('修改成功')
    } else {
      await addPost(form)
      window.$message?.success('新增成功')
    }
    showForm.value = false
    getList()
  })
}

onMounted(() => {
  getList()
  if (userStore.isSuperAdmin) loadTenantOptions()
})
</script>

<template>
  <div class="page">
    <n-card class="ql-card">
      <n-form label-placement="left" :label-width="70" inline>
        <n-form-item v-if="userStore.isSuperAdmin" label="归属公司">
          <n-select
            v-model:value="queryParams.tenantId"
            :options="tenantOptions"
            placeholder="全部公司"
            clearable
            filterable
            style="width: 200px"
            label-field="label"
            value-field="value"
            @update:value="getList"
          />
        </n-form-item>
        <n-form-item label="岗位名称">
          <n-input
            v-model:value="queryParams.postName"
            placeholder="请输入岗位名称"
            clearable
            @keyup.enter="getList"
          />
        </n-form-item>
        <n-form-item label="岗位编码">
          <n-input
            v-model:value="queryParams.postCode"
            placeholder="请输入岗位编码"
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
        <n-button v-hasPermi="['system:post:add']" type="primary" @click="openForm()">
          <template #icon><n-icon :component="AddOutline" :size="16" /></template>
          新增
        </n-button>
        <n-button
          v-hasPermi="['system:post:remove']"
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
        :row-key="(row: PostItem) => row.postId"
        :scroll-x="980"
      />
    </n-card>

    <!-- 新增/编辑岗位 -->
    <n-modal v-model:show="showForm" preset="card" :title="isEdit ? '编辑岗位' : '新增岗位'" style="width: 520px">
      <n-form ref="formRef" :model="form" :rules="formRules" label-placement="left" :label-width="90">
        <n-form-item v-if="userStore.isSuperAdmin" label="归属公司" path="tenantId">
          <n-select
            v-model:value="form.tenantId"
            :options="tenantOptions"
            :disabled="isEdit"
            filterable
            label-field="label"
            value-field="value"
            placeholder="请选择归属公司"
          />
        </n-form-item>
        <n-form-item label="岗位名称" path="postName">
          <n-input v-model:value="form.postName" :maxlength="50" show-count placeholder="请输入岗位名称" />
        </n-form-item>
        <n-form-item label="岗位编码" path="postCode">
          <n-input v-model:value="form.postCode" :maxlength="64" placeholder="以字母开头，仅字母/数字/下划线" />
        </n-form-item>
        <n-form-item label="显示排序" path="orderNum">
          <n-input-number v-model:value="form.orderNum" :min="0" style="width: 100%" />
        </n-form-item>
        <n-form-item label="状态" path="status">
          <n-radio-group v-model:value="form.status">
            <n-radio v-for="d in sys_normal_disable" :key="d.dictValue" :value="d.dictValue">
              {{ d.dictLabel }}
            </n-radio>
          </n-radio-group>
        </n-form-item>
      </n-form>
      <template #footer>
        <n-space justify="end">
          <n-button @click="showForm = false">取消</n-button>
          <n-button type="primary" @click="submitForm">确定</n-button>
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
