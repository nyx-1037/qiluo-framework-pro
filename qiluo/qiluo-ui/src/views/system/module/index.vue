<script setup lang="ts">
// 服务模块管理页：RAM 风格服务开通制的模块注册台
// 模块权限 = 绑定菜单及其全部子孙菜单的 perms 并集；基础模块（is_base=1）不可删除/停用/改标志
import type { VNode } from 'vue'
import { AddOutline, SearchOutline, TrashOutline } from '@vicons/ionicons5'
import { NSpace, NSwitch, NTag, NTree } from 'naive-ui'
import type { DataTableColumns, DataTableRowKey, FormInst, FormRules, TreeOption } from 'naive-ui'
import {
  addModule,
  changeModuleStatus,
  delModule,
  getModule,
  listModule,
  menuTreeselect,
  updateModule,
} from '@/api/system'
import type { ServiceModule, TreeSelect } from '@/types/api'
import { useUserStore } from '@/stores/user'
import { useDict } from '@/stores/dict'
import { formatTime } from '@/utils/format'
import { STATUS } from '@/constants/common'

defineOptions({ name: 'ServiceModule' })

const userStore = useUserStore()
const { sys_normal_disable } = useDict('sys_normal_disable')

function hasPerm(...perms: string[]) {
  const permissions = userStore.permissions
  return permissions.includes('*:*:*') || perms.some((p) => permissions.includes(p))
}

// ============ 列表 ============
const loading = ref(false)
const data = ref<ServiceModule[]>([])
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
const queryParams = reactive({ moduleName: '', moduleKey: '', status: null as string | null })

async function getList() {
  loading.value = true
  try {
    const res = await listModule({
      pageNum: pagination.page,
      pageSize: pagination.pageSize,
      moduleName: queryParams.moduleName || undefined,
      moduleKey: queryParams.moduleKey || undefined,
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
  queryParams.moduleName = ''
  queryParams.moduleKey = ''
  queryParams.status = null
  pagination.page = 1
  getList()
}

function renderFlag(val: string | undefined, yesText: string, noText: string) {
  return h(NTag, { size: 'small', bordered: false, type: val === '1' ? 'primary' : 'default' }, { default: () => (val === '1' ? yesText : noText) })
}

const columns = computed<DataTableColumns<ServiceModule>>(() => [
  { type: 'selection', disabled: (row) => row.isBase === '1' },
  { title: '模块名称', key: 'moduleName', width: 130 },
  { title: '模块键', key: 'moduleKey', width: 130 },
  {
    title: '类型',
    key: 'isBase',
    width: 90,
    render: (row) => renderFlag(row.isBase, '基础模块', '服务模块'),
  },
  {
    title: '自助开通',
    key: 'selfOpen',
    width: 90,
    render: (row) => renderFlag(row.selfOpen, '允许', '仅管理员'),
  },
  { title: 'API 前缀', key: 'apiPrefix', ellipsis: { tooltip: true } },
  {
    title: '状态',
    key: 'status',
    width: 80,
    render(row) {
      return h(NSwitch, {
        value: row.status === STATUS.NORMAL,
        size: 'small',
        disabled: row.isBase === '1' || !hasPerm('system:module:edit'),
        'onUpdate:value': (val: boolean) => handleStatusChange(row, val),
      })
    },
  },
  { title: '排序', key: 'sort', width: 70 },
  {
    title: '创建时间',
    key: 'createTime',
    width: 170,
    render: (row) => formatTime(row.createTime),
  },
  {
    title: '操作',
    key: 'action',
    width: 140,
    render(row) {
      const btns: VNode[] = []
      if (hasPerm('system:module:edit')) {
        btns.push(
          h(
            NButton,
            { size: 'small', quaternary: true, type: 'primary', onClick: () => openForm(row) },
            { default: () => '编辑' },
          ),
        )
      }
      if (hasPerm('system:module:remove') && row.isBase !== '1') {
        btns.push(
          h(
            NButton,
            { size: 'small', quaternary: true, type: 'error', onClick: () => handleDelete([row.moduleId!]) },
            { default: () => '删除' },
          ),
        )
      }
      return h(NSpace, { size: 2, wrap: false }, { default: () => btns })
    },
  },
])

async function handleStatusChange(row: ServiceModule, val: boolean) {
  const status = val ? STATUS.NORMAL : STATUS.DISABLE
  try {
    await changeModuleStatus(row.moduleId!, status)
    row.status = status
    window.$message?.success('状态修改成功')
  } catch {
    getList()
  }
}

function handleDelete(ids: Array<number | string>) {
  window.$dialog?.warning({
    title: '删除确认',
    content:
      ids.length > 1
        ? `是否删除选中的 ${ids.length} 个服务模块？其菜单绑定与用户开通记录将一并清理。`
        : '是否删除该服务模块？其菜单绑定与用户开通记录将一并清理。',
    positiveText: '删除',
    negativeText: '取消',
    onPositiveClick: async () => {
      await delModule(ids)
      window.$message?.success('删除成功')
      getList()
    },
  })
}

// ============ 新增 / 编辑弹窗（基本信息 + 菜单绑定一体） ============
const showForm = ref(false)
const isEdit = ref(false)
const formRef = ref<FormInst | null>(null)
const menuTreeRef = ref<InstanceType<typeof NTree> | null>(null)
const menuTreeData = ref<TreeSelect[]>([])
const echoMenuIds = ref<number[]>([])
const form = reactive<ServiceModule>({
  moduleId: undefined,
  moduleKey: '',
  moduleName: '',
  description: '',
  icon: '#',
  isBase: '0',
  selfOpen: '1',
  apiPrefix: '',
  status: STATUS.NORMAL,
  sort: 0,
  menuIds: [],
  remark: '',
})
const rules: FormRules = {
  moduleName: { required: true, message: '请输入模块名称', trigger: 'blur' },
  moduleKey: {
    required: true,
    message: '请输入模块键（英文/数字/下划线）',
    trigger: 'blur',
    validator: (_rule: unknown, value: string) => /^[a-zA-Z][a-zA-Z0-9_]{1,49}$/.test(value ?? ''),
  },
}

// 收集所有非叶子节点 id（级联模式下回显只给叶子，父节点状态由树推导）
function collectNonLeafIds(nodes: TreeSelect[], nonLeaf: Set<number>) {
  for (const n of nodes) {
    if (n.children?.length) {
      if (n.id !== undefined) nonLeaf.add(n.id)
      collectNonLeafIds(n.children, nonLeaf)
    }
  }
}

async function openForm(row?: ServiceModule) {
  isEdit.value = !!row
  Object.assign(form, {
    moduleId: undefined,
    moduleKey: '',
    moduleName: '',
    description: '',
    icon: '#',
    isBase: '0',
    selfOpen: '1',
    apiPrefix: '',
    status: STATUS.NORMAL,
    sort: 0,
    menuIds: [],
    remark: '',
  })
  echoMenuIds.value = []
  // 菜单树数据与详情并行就绪后再开弹窗（default-checked-keys 挂载时生效）
  const treePromise = menuTreeselect().then((res) => res.data ?? [])
  if (row?.moduleId) {
    const [detail, menus] = await Promise.all([getModule(row.moduleId), treePromise])
    Object.assign(form, detail.data ?? {})
    echoMenuIds.value = (detail.data?.menuIds as number[] | undefined) ?? []
    menuTreeData.value = menus
  } else {
    menuTreeData.value = await treePromise
  }
  showForm.value = true
}

async function submitForm() {
  const valid = await new Promise<boolean>((resolve) => {
    formRef.value?.validate((errors) => resolve(!errors))
  })
  if (!valid) return
  // 级联树：全选 + 半选合并提交（半选父节点须带上，子树权限归集依赖完整绑定链）
  const tree = menuTreeRef.value
  const checked = (tree?.getCheckedData().keys ?? []) as number[]
  const indeterminate = (tree?.getIndeterminateData().keys ?? []) as number[]
  const menuIds = [...checked, ...indeterminate]
  if (isEdit.value) {
    await updateModule({ ...form, menuIds })
    window.$message?.success('修改成功')
  } else {
    await addModule({ ...form, menuIds })
    window.$message?.success('新增成功')
  }
  showForm.value = false
  getList()
}

const treeData = computed<TreeOption[]>(() => menuTreeData.value as unknown as TreeOption[])

// 级联回显：只回显叶子 key，父节点由树推导半选/全选
const echoCheckedKeys = computed<number[]>(() => {
  const nonLeaf = new Set<number>()
  collectNonLeafIds(menuTreeData.value, nonLeaf)
  return echoMenuIds.value.filter((id) => !nonLeaf.has(id))
})

onMounted(getList)
</script>

<template>
  <div class="page">
    <n-card class="ql-card">
      <n-form label-placement="left" :label-width="70" inline>
        <n-form-item label="模块名称">
          <n-input v-model:value="queryParams.moduleName" placeholder="请输入模块名称" clearable @keyup.enter="getList" />
        </n-form-item>
        <n-form-item label="模块键">
          <n-input v-model:value="queryParams.moduleKey" placeholder="请输入模块键" clearable @keyup.enter="getList" />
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
        <n-button v-hasPermi="['system:module:add']" type="primary" @click="openForm()">
          <template #icon><n-icon :component="AddOutline" :size="16" /></template>
          新增模块
        </n-button>
        <n-button
          v-hasPermi="['system:module:remove']"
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
        :row-key="(row: ServiceModule) => row.moduleId!"
        :scroll-x="1100"
      />
    </n-card>

    <!-- 新增/编辑模块 -->
    <n-modal v-model:show="showForm" preset="card" :title="isEdit ? '编辑服务模块' : '新增服务模块'" style="width: 620px">
      <n-form ref="formRef" :model="form" :rules="rules" label-placement="left" :label-width="100">
        <n-form-item label="模块名称" path="moduleName">
          <n-input v-model:value="form.moduleName" placeholder="如：AI 智能对话" :disabled="form.isBase === '1' && isEdit" />
        </n-form-item>
        <n-form-item label="模块键" path="moduleKey">
          <n-input v-model:value="form.moduleKey" placeholder="如 ai_chat（唯一标识，保存后建议不再修改）" />
        </n-form-item>
        <n-form-item label="模块描述" path="description">
          <n-input v-model:value="form.description" type="textarea" placeholder="展示在个人中心「服务授权」卡片上" />
        </n-form-item>
        <n-form-item label="API 前缀" path="apiPrefix">
          <n-input v-model:value="form.apiPrefix" placeholder="模块级限流路由用，分号分隔，如 /ai/chat;/common" />
        </n-form-item>
        <n-form-item label="允许自助开通" path="selfOpen">
          <n-switch v-model:value="form.selfOpen" checked-value="1" unchecked-value="0">
            <template #checked>用户可在个人中心自助开通/取消</template>
            <template #unchecked>仅管理员可在用户管理页授权</template>
          </n-switch>
        </n-form-item>
        <n-form-item label="排序" path="sort">
          <n-input-number v-model:value="form.sort" :min="0" style="width: 100%" />
        </n-form-item>
        <n-form-item label="状态" path="status">
          <n-radio-group v-model:value="form.status" :disabled="form.isBase === '1'">
            <n-radio v-for="d in sys_normal_disable" :key="d.dictValue" :value="d.dictValue">
              {{ d.dictLabel }}
            </n-radio>
          </n-radio-group>
        </n-form-item>
        <n-form-item label="绑定菜单" path="menuIds">
          <div class="tree-box">
            <n-tree
              ref="menuTreeRef"
              block-line
              checkable
              cascade
              :data="treeData"
              key-field="id"
              label-field="label"
              children-field="children"
              default-expand-all
              :default-checked-keys="echoCheckedKeys"
              style="max-height: 300px; overflow: auto"
            />
          </div>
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

.tree-box {
  width: 100%;
  border: 1px solid var(--ql-border, #ebebeb);
  border-radius: var(--ql-radius, 8px);
  padding: 8px;
}
</style>
