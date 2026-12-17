<script setup lang="ts">
import type { VNode } from 'vue'
import { SearchOutline, AddOutline, TrashOutline } from '@vicons/ionicons5'
import { NSpace, NTag } from 'naive-ui'
import type { DataTableColumns, DataTableRowKey, FormInst, FormRules } from 'naive-ui'
import {
  listAiModel,
  getAiModel,
  addAiModel,
  updateAiModel,
  delAiModel,
  setAiModelDefault,
} from '@/api/ai'
import type { AiModelConfig } from '@/types/api'
import { FLAG, STATUS } from '@/constants/common'
import { useUserStore } from '@/stores/user'

defineOptions({ name: 'AiModel' })

const userStore = useUserStore()

function hasPerm(...perms: string[]) {
  const permissions = userStore.permissions
  return permissions.includes('*:*:*') || perms.some((p) => permissions.includes(p))
}

// ============ 列表 ============
const loading = ref(false)
const data = ref<AiModelConfig[]>([])
const checkedRowKeys = ref<DataTableRowKey[]>([])
const pagination = reactive({
  page: 1,
  pageSize: 10,
  itemCount: 0,
  prefix: (info: { itemCount: number | undefined }) => `共 ${info.itemCount ?? 0} 条`,
  onChange: (page: number) => {
    pagination.page = page
    getList()
  },
})
const queryParams = reactive({ configKey: '', status: '' })

async function getList() {
  loading.value = true
  try {
    const res = await listAiModel({
      pageNum: pagination.page,
      pageSize: pagination.pageSize,
      configKey: queryParams.configKey || undefined,
      status: queryParams.status || undefined,
    })
    data.value = res.rows ?? []
    pagination.itemCount = res.total ?? 0
    checkedRowKeys.value = []
  } finally {
    loading.value = false
  }
}

const columns = computed<DataTableColumns<AiModelConfig>>(() => [
  { type: 'selection' },
  { title: '编号', key: 'modelId', width: 70 },
  {
    title: '配置键',
    key: 'configKey',
    width: 130,
    render: (r) => h('span', { class: 'mono' }, r.configKey ?? '-'),
  },
  { title: '名称', key: 'modelName', width: 140, render: (r) => r.modelName ?? '-' },
  { title: 'Base URL', key: 'baseUrl', minWidth: 200, render: (r) => h('span', { class: 'mono' }, r.baseUrl ?? '-') },
  { title: '模型', key: 'model', width: 150, render: (r) => h('span', { class: 'mono' }, r.model ?? '-') },
  {
    title: '思考',
    key: 'supportsThinking',
    width: 70,
    render: (r) => (r.supportsThinking === FLAG.YES ? '支持' : '不支持'),
  },
  {
    title: '默认',
    key: 'isDefault',
    width: 70,
    render: (r) => (r.isDefault === FLAG.YES ? h(NTag, { size: 'small', type: 'info', bordered: false }, { default: () => '默认' }) : '-'),
  },
  {
    title: '状态',
    key: 'status',
    width: 80,
    render: (row) =>
      h(
        NTag,
        { size: 'small', type: row.status === STATUS.NORMAL ? 'success' : 'error', bordered: false },
        { default: () => (row.status === STATUS.NORMAL ? '正常' : '停用') },
      ),
  },
  {
    title: '操作',
    key: 'action',
    width: 210,
    render(row) {
      const btns: VNode[] = []
      if (hasPerm('ai:model:edit')) {
        btns.push(
          h(
            NButton,
            { size: 'small', quaternary: true, type: 'primary', onClick: () => openForm(row) },
            { default: () => '编辑' },
          ),
          h(
            NButton,
            {
              size: 'small',
              quaternary: true,
              type: 'primary',
              disabled: row.isDefault === FLAG.YES,
              onClick: () => handleSetDefault(row),
            },
            { default: () => '设为默认' },
          ),
        )
      }
      if (hasPerm('ai:model:remove')) {
        btns.push(
          h(
            NButton,
            { size: 'small', quaternary: true, type: 'error', onClick: () => handleDelete([row.modelId!]) },
            { default: () => '删除' },
          ),
        )
      }
      return h(NSpace, { size: 2, wrap: false }, { default: () => btns })
    },
  },
])

function handleSetDefault(row: AiModelConfig) {
  window.$dialog?.info({
    title: '设为默认',
    content: `确定将「${row.modelName || row.configKey}」设为默认模型吗？新会话将默认使用该模型。`,
    positiveText: '确定',
    negativeText: '取消',
    onPositiveClick: async () => {
      await setAiModelDefault(row.modelId!)
      window.$message?.success('设置成功')
      getList()
    },
  })
}

function handleDelete(ids: Array<number | string>) {
  window.$dialog?.warning({
    title: '删除确认',
    content: ids.length > 1 ? `是否删除选中的 ${ids.length} 个模型配置？` : '是否删除该模型配置？',
    positiveText: '删除',
    negativeText: '取消',
    onPositiveClick: async () => {
      await delAiModel(ids)
      window.$message?.success('删除成功')
      getList()
    },
  })
}

// ============ 新增 / 编辑弹窗 ============
const showForm = ref(false)
const isEdit = ref(false)
const formRef = ref<FormInst | null>(null)
const form = reactive<AiModelConfig>({
  modelId: undefined,
  configKey: '',
  modelName: '',
  provider: 'openai',
  baseUrl: '',
  apiKey: '',
  model: '',
  systemPrompt: '',
  temperature: 0.7,
  maxTokens: undefined,
  maxMessages: 20,
  timeoutSeconds: 120,
  supportsThinking: FLAG.YES,
  isDefault: FLAG.NO,
  status: STATUS.DISABLE,
  remark: '',
})
const rules: FormRules = {
  configKey: { required: true, message: '请输入配置键', trigger: 'blur' },
  baseUrl: { required: true, message: '请输入 API 基础地址', trigger: 'blur' },
  model: { required: true, message: '请输入模型标识', trigger: 'blur' },
}

function openForm(row?: AiModelConfig) {
  isEdit.value = !!row
  Object.assign(form, {
    modelId: undefined,
    configKey: '',
    modelName: '',
    provider: 'openai',
    baseUrl: '',
    apiKey: '',
    model: '',
    systemPrompt: '',
    temperature: 0.7,
    maxTokens: undefined,
    maxMessages: 20,
    timeoutSeconds: 120,
    supportsThinking: FLAG.YES,
    isDefault: FLAG.NO,
    status: STATUS.DISABLE,
    remark: '',
  })
  if (row) {
    // apiKey 回显为掩码 "******"，原样回填提交，后端识别掩码跳过更新
    getAiModel(row.modelId!).then((res) => {
      Object.assign(form, res.data ?? {})
    })
  }
  showForm.value = true
}

function submitForm() {
  formRef.value?.validate(async (errors) => {
    if (errors) return
    if (isEdit.value) {
      await updateAiModel(form)
      window.$message?.success('修改成功')
    } else {
      await addAiModel(form)
      window.$message?.success('新增成功')
    }
    showForm.value = false
    getList()
  })
}

onMounted(getList)
</script>

<template>
  <div class="page">
    <n-card class="ql-card">
      <n-form label-placement="left" :label-width="70" inline>
        <n-form-item label="配置键">
          <n-input v-model:value="queryParams.configKey" placeholder="如 deepseek" clearable @keyup.enter="getList" />
        </n-form-item>
        <n-form-item label="状态">
          <n-select
            v-model:value="queryParams.status"
            :options="[
              { label: '正常', value: STATUS.NORMAL },
              { label: '停用', value: STATUS.DISABLE },
            ]"
            placeholder="全部"
            clearable
            style="width: 120px"
          />
        </n-form-item>
        <n-form-item>
          <n-space>
            <n-button type="primary" @click="getList">
              <template #icon><n-icon :component="SearchOutline" :size="16" /></template>
              搜索
            </n-button>
          </n-space>
        </n-form-item>
      </n-form>

      <n-space class="toolbar">
        <n-button v-hasPermi="['ai:model:add']" type="primary" @click="openForm()">
          <template #icon><n-icon :component="AddOutline" :size="16" /></template>
          新增
        </n-button>
        <n-button
          v-hasPermi="['ai:model:remove']"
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
        :row-key="(row: AiModelConfig) => row.modelId!"
        :scroll-x="1200"
      />
    </n-card>

    <!-- 新增/编辑模型配置 -->
    <n-modal v-model:show="showForm" preset="card" :title="isEdit ? '编辑模型配置' : '新增模型配置'" style="width: 620px">
      <n-form ref="formRef" :model="form" :rules="rules" label-placement="left" :label-width="110">
        <n-form-item label="配置键" path="configKey">
          <n-input v-model:value="form.configKey" :disabled="isEdit" placeholder="唯一标识，如 deepseek-chat" />
        </n-form-item>
        <n-form-item label="显示名称" path="modelName">
          <n-input v-model:value="form.modelName" placeholder="如 DeepSeek 对话模型" />
        </n-form-item>
        <n-form-item label="API 基础地址" path="baseUrl">
          <n-input v-model:value="form.baseUrl" placeholder="如 https://api.deepseek.com/v1（OpenAI 兼容端点）" />
        </n-form-item>
        <n-form-item label="API Key" path="apiKey">
          <n-input
            v-model:value="form.apiKey"
            type="password"
            show-password-on="click"
            placeholder="修改时才填写新密钥"
          />
          <div class="form-tip">编辑时保持掩码 ****** 表示不修改密钥；仅修改密钥时填写新值</div>
        </n-form-item>
        <n-form-item label="模型标识" path="model">
          <n-input v-model:value="form.model" placeholder="如 deepseek-chat / qwen-plus / gpt-4o-mini" />
        </n-form-item>
        <n-form-item label="系统提示词" path="systemPrompt">
          <n-input v-model:value="form.systemPrompt" type="textarea" :rows="2" placeholder="可空；每次对话前置的系统提示词" />
        </n-form-item>
        <n-form-item label="温度" path="temperature">
          <n-input-number v-model:value="form.temperature" :min="0" :max="2" :step="0.1" style="width: 160px" />
        </n-form-item>
        <n-form-item label="输出上限" path="maxTokens">
          <n-input-number v-model:value="form.maxTokens" :min="1" :step="256" placeholder="留空跟随服务端默认" style="width: 160px" />
          <div class="form-tip">单次回复最大输出 token 数</div>
        </n-form-item>
        <n-form-item label="上下文窗口" path="maxMessages">
          <n-input-number v-model:value="form.maxMessages" :min="1" :max="200" :step="1" style="width: 160px" />
          <div class="form-tip">每次请求携带的历史消息条数</div>
        </n-form-item>
        <n-form-item label="超时（秒）" path="timeoutSeconds">
          <n-input-number v-model:value="form.timeoutSeconds" :min="10" :max="600" :step="10" style="width: 160px" />
        </n-form-item>
        <n-form-item label="深度思考" path="supportsThinking">
          <n-radio-group v-model:value="form.supportsThinking">
            <n-radio :value="FLAG.YES">支持（对话页显示思考深度选择）</n-radio>
            <n-radio :value="FLAG.NO">不支持</n-radio>
          </n-radio-group>
        </n-form-item>
        <n-form-item label="状态" path="status">
          <n-radio-group v-model:value="form.status">
            <n-radio :value="STATUS.NORMAL">正常</n-radio>
            <n-radio :value="STATUS.DISABLE">停用</n-radio>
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

.form-tip {
  width: 100%;
  margin-top: 4px;
  font-size: 12px;
  color: var(--ql-text-muted, #999);
  line-height: 1.4;
}

.mono {
  font-family: 'JetBrains Mono', monospace;
}
</style>
