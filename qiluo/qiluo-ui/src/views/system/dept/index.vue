<script setup lang="ts">
// 部门管理（租户内树，02 契约 §5.2；页面模式对齐 menu/index.vue：前端组树 + tree 列 + n-tree-select）
// 交互红线：上级部门 n-tree-select、负责人远程搜索 n-select，禁止手填 ID
import type { VNode } from 'vue'
import { SearchOutline, AddOutline } from '@vicons/ionicons5'
import { NSpace, NSwitch } from 'naive-ui'
import type { DataTableColumns, FormInst, FormRules, TreeSelectOption } from 'naive-ui'
import {
  listDept,
  getDept,
  listDeptExcludeDeptId,
  addDept,
  updateDept,
  changeDeptStatus,
  delDept,
  deptTreeselect,
  userOptionselect,
  tenantOptionselect,
} from '@/api/system'
import type { DeptItem, DeptTreeNode, OptionSelectItem } from '@/types/api'
import { useUserStore } from '@/stores/user'
import { useDict } from '@/stores/dict'
import { STATUS } from '@/constants/common'

defineOptions({ name: 'Dept' })

const userStore = useUserStore()
const { sys_normal_disable } = useDict('sys_normal_disable')

function hasPerm(...perms: string[]) {
  const permissions = userStore.permissions
  return permissions.includes('*:*:*') || perms.some((p) => permissions.includes(p))
}

// ============ 超管租户筛选与"所属公司"列（公司下拉数据源 tenantOptionselect） ============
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

// ============ 数据：平铺 → 组树（menu/index.vue 同款） ============
const loading = ref(false)
const treeData = ref<DeptItem[]>([])
const queryParams = reactive({ deptName: '', status: null as string | null, tenantId: null as number | null })

function buildTree(list: DeptItem[]): DeptItem[] {
  const map = new Map<number, DeptItem>()
  const roots: DeptItem[] = []
  for (const d of list) map.set(d.deptId, { ...d })
  for (const d of map.values()) {
    const parent = d.parentId ? map.get(d.parentId) : undefined
    if (parent) {
      ;(parent.children ??= []).push(d)
    } else {
      roots.push(d)
    }
  }
  const sortRec = (nodes: DeptItem[]) => {
    nodes.sort((a, b) => (a.orderNum ?? 0) - (b.orderNum ?? 0))
    for (const n of nodes) if (n.children?.length) sortRec(n.children)
  }
  sortRec(roots)
  return roots
}

async function getList() {
  loading.value = true
  try {
    const res = await listDept({
      deptName: queryParams.deptName || undefined,
      status: queryParams.status ?? undefined,
      tenantId: userStore.isSuperAdmin ? (queryParams.tenantId ?? undefined) : undefined,
    })
    treeData.value = buildTree(res.data ?? [])
  } finally {
    loading.value = false
  }
}

function handleReset() {
  queryParams.deptName = ''
  queryParams.status = null
  queryParams.tenantId = null
  getList()
}

const columns = computed<DataTableColumns<DeptItem>>(() => {
  const cols: DataTableColumns<DeptItem> = []
  if (userStore.isSuperAdmin) {
    cols.push({
      title: '所属公司',
      key: 'tenantId',
      width: 130,
      render: (row) => tenantNameMap.value.get(row.tenantId) ?? String(row.tenantId),
    })
  }
  cols.push(
    { title: '部门名称', key: 'deptName', minWidth: 200, tree: true, ellipsis: { tooltip: true } },
    { title: '负责人', key: 'leaderName', width: 100, render: (row) => row.leaderName || '-' },
    { title: '联系电话', key: 'phone', width: 120, render: (row) => row.phone || '-' },
    { title: '排序', key: 'orderNum', width: 70 },
    {
      title: '状态',
      key: 'status',
      width: 80,
      render(row) {
        return h(NSwitch, {
          value: row.status === STATUS.NORMAL,
          size: 'small',
          disabled: !hasPerm('system:dept:changeStatus'),
          'onUpdate:value': (val: boolean) => handleStatusChange(row, val),
        })
      },
    },
    {
      title: '操作',
      key: 'action',
      width: 220,
      render(row) {
        const btns: VNode[] = []
        if (hasPerm('system:dept:add')) {
          btns.push(
            h(
              NButton,
              {
                size: 'small',
                quaternary: true,
                type: 'primary',
                onClick: () => openForm({ parentId: row.deptId, parentName: row.deptName }),
              },
              { default: () => '新增子部门' },
            ),
          )
        }
        if (hasPerm('system:dept:edit')) {
          btns.push(
            h(
              NButton,
              { size: 'small', quaternary: true, type: 'primary', onClick: () => openForm(undefined, row) },
              { default: () => '编辑' },
            ),
          )
        }
        if (hasPerm('system:dept:remove')) {
          btns.push(
            h(
              NButton,
              { size: 'small', quaternary: true, type: 'error', onClick: () => handleDelete(row) },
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

async function handleStatusChange(row: DeptItem, val: boolean) {
  const status = val ? STATUS.NORMAL : STATUS.DISABLE
  try {
    await changeDeptStatus(row.deptId, status)
    row.status = status
    window.$message?.success('状态修改成功')
  } catch {
    getList()
  }
}

function handleDelete(row: DeptItem) {
  window.$dialog?.warning({
    title: '删除确认',
    content: `是否删除部门「${row.deptName}」？若存在子部门或部门下有用户将无法删除。`,
    positiveText: '删除',
    negativeText: '取消',
    onPositiveClick: async () => {
      await delDept(row.deptId)
      window.$message?.success('删除成功')
      getList()
    },
  })
}

// ============ 新增 / 编辑弹窗 ============
const showForm = ref(false)
const isEdit = ref(false)
const formRef = ref<FormInst | null>(null)
const form = reactive<Partial<DeptItem>>({
  deptId: undefined,
  tenantId: undefined,
  parentId: 0,
  deptName: '',
  leaderUserId: undefined,
  phone: '',
  orderNum: 0,
  status: STATUS.NORMAL,
})
const formRules = computed<FormRules>(() => {
  const rules: FormRules = {
    parentId: { required: true, type: 'number', message: '请选择上级部门', trigger: 'change' },
    deptName: [
      { required: true, message: '请输入部门名称', trigger: 'blur' },
      { max: 50, message: '长度不能超过 50 个字符', trigger: 'blur' },
    ],
    phone: { pattern: /^1[3-9]\d{9}$/, message: '请输入正确的手机号码', trigger: 'blur' },
  }
  // 仅超管需要显式选择归属公司（公司管理员由服务端强制会话租户，表单隐藏该字段）
  if (userStore.isSuperAdmin) {
    rules.tenantId = { required: true, type: 'number', message: '请选择归属公司', trigger: 'change' }
  }
  return rules
})

// 上级部门下拉树（编辑走 exclude 接口排除自身及子孙，防环；客户端按归属公司过滤）
const parentTreeOptions = ref<TreeSelectOption[]>([])
// 树实体（树表行）→ 选项
function deptTreeToOptions(nodes: DeptItem[]): TreeSelectOption[] {
  return nodes.map((n) => ({
    key: n.deptId,
    label: n.deptName,
    children: n.children?.length ? deptTreeToOptions(n.children) : undefined,
  }))
}
// 树选择 VO（treeselect 接口）→ 选项
function treeNodeToOptions(nodes: DeptTreeNode[]): TreeSelectOption[] {
  return nodes.map((n) => ({
    key: n.id,
    label: n.label,
    children: n.children?.length ? treeNodeToOptions(n.children) : undefined,
  }))
}

async function loadParentTree() {
  if (isEdit.value && form.deptId) {
    const res = await listDeptExcludeDeptId(form.deptId)
    const scoped = (res.data ?? []).filter((d) => !form.tenantId || d.tenantId === form.tenantId)
    const options = deptTreeToOptions(buildTree(scoped))
    parentTreeOptions.value = [{ key: 0, label: '一级部门（无上级）' }, ...options]
  } else {
    const res = await deptTreeselect({ tenantId: userStore.isSuperAdmin ? form.tenantId : undefined })
    parentTreeOptions.value = [{ key: 0, label: '一级部门（无上级）' }, ...treeNodeToOptions(res.data ?? [])]
  }
}

// 负责人远程搜索（本租户启用用户候选；US-07 AC4）
const leaderOptions = ref<Array<{ value: number; label: string }>>([])
const leaderSearching = ref(false)

function effectiveTenantId(): number | undefined {
  return userStore.isSuperAdmin ? form.tenantId : undefined
}

async function searchLeaders(keyword: string) {
  leaderSearching.value = true
  try {
    const res = await userOptionselect({
      tenantId: effectiveTenantId(),
      keyword: keyword || undefined,
      pageNum: 1,
      pageSize: 20,
    })
    const options = (res.rows ?? []).map((u) => ({ value: u.userId, label: `${u.nickName}（${u.userName}）` }))
    const selected = leaderOptions.value.find((o) => o.value === form.leaderUserId)
    if (selected && !options.some((o) => o.value === selected.value)) options.unshift(selected)
    leaderOptions.value = options
  } finally {
    leaderSearching.value = false
  }
}

async function loadLeaderEcho() {
  // 编辑回显：负责人选项补当前值，保证显示名称而非裸 ID
  if (form.leaderUserId && !leaderOptions.value.some((o) => o.value === form.leaderUserId)) {
    const detail = form.leaderName
      ? [{ value: form.leaderUserId, label: form.leaderName }]
      : []
    const res = await userOptionselect({
      tenantId: effectiveTenantId(),
      keyword: undefined,
      pageNum: 1,
      pageSize: 50,
    })
    const options = (res.rows ?? []).map((u) => ({ value: u.userId, label: `${u.nickName}（${u.userName}）` }))
    leaderOptions.value = [...detail, ...options.filter((o) => o.value !== form.leaderUserId)]
  }
}

// 超管切换归属公司：重载上级部门树 + 清空负责人候选与已选
function handleFormTenantChange() {
  form.parentId = 0
  form.leaderUserId = undefined
  leaderOptions.value = []
  parentTreeOptions.value = []
  loadParentTree()
}

function openForm(childInit?: Partial<DeptItem> & { parentName?: string }, row?: DeptItem) {
  isEdit.value = !!row
  Object.assign(form, {
    deptId: undefined,
    tenantId: userStore.isSuperAdmin ? (queryParams.tenantId ?? undefined) : undefined,
    parentId: 0,
    deptName: '',
    leaderUserId: undefined,
    phone: '',
    orderNum: 0,
    status: STATUS.NORMAL,
  })
  if (childInit) Object.assign(form, childInit)
  leaderOptions.value = []
  showForm.value = true
  if (row?.deptId) {
    getDept(row.deptId).then((res) => {
      Object.assign(form, res.data ?? {})
      // 回显上级与负责人名称（父节点名称来自列表行；负责人由 loadLeaderEcho 补）
      loadLeaderEcho()
      loadParentTree()
    })
  } else {
    loadParentTree()
  }
}

function submitForm() {
  formRef.value?.validate(async (errors) => {
    if (errors) return
    if (isEdit.value) {
      await updateDept(form)
      window.$message?.success('修改成功')
    } else {
      await addDept(form)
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
        <n-form-item label="部门名称">
          <n-input
            v-model:value="queryParams.deptName"
            placeholder="请输入部门名称"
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

      <n-space class="toolbar" align="center">
        <n-button v-hasPermi="['system:dept:add']" type="primary" @click="openForm()">
          <template #icon><n-icon :component="AddOutline" :size="16" /></template>
          新增
        </n-button>
        <span v-if="userStore.isSuperAdmin && !queryParams.tenantId" class="toolbar-tip">
          提示：未选择归属公司时展示全部公司部门，新增前请先在表单中选择归属公司
        </span>
      </n-space>

      <n-data-table
        :columns="columns"
        :data="treeData"
        :loading="loading"
        :row-key="(row: DeptItem) => row.deptId"
        default-expand-all
        :scroll-x="960"
      />
    </n-card>

    <!-- 新增/编辑部门 -->
    <n-modal v-model:show="showForm" preset="card" :title="isEdit ? '编辑部门' : '新增部门'" style="width: 560px">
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
            @update:value="handleFormTenantChange"
          />
        </n-form-item>
        <n-form-item label="上级部门" path="parentId">
          <n-tree-select
            v-model:value="form.parentId"
            :options="parentTreeOptions"
            :disabled="userStore.isSuperAdmin && !form.tenantId"
            :placeholder="userStore.isSuperAdmin && !form.tenantId ? '请先选择归属公司' : '请选择上级部门'"
            default-expand-all
          />
        </n-form-item>
        <n-form-item label="部门名称" path="deptName">
          <n-input v-model:value="form.deptName" :maxlength="50" show-count placeholder="请输入部门名称" />
        </n-form-item>
        <n-form-item label="负责人" path="leaderUserId">
          <n-select
            v-model:value="form.leaderUserId"
            :options="leaderOptions"
            :loading="leaderSearching"
            :disabled="userStore.isSuperAdmin && !form.tenantId"
            :placeholder="userStore.isSuperAdmin && !form.tenantId ? '请先选择归属公司' : '输入账号搜索负责人（选填）'"
            filterable
            remote
            clearable
            @search="searchLeaders"
          />
        </n-form-item>
        <n-form-item label="联系电话" path="phone">
          <n-input v-model:value="form.phone" :maxlength="11" placeholder="请输入联系电话（选填）" />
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

.toolbar-tip {
  font-size: 12px;
  color: var(--ql-text-muted);
}
</style>
