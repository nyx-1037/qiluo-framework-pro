<script setup lang="ts">
import { marked } from 'marked'
import DOMPurify from 'dompurify'
import { AddOutline, CreateOutline, TrashOutline, SendSharp, StopCircleOutline } from '@vicons/ionicons5'
import { listAiSessions, addAiSession, renameAiSession, delAiSessions, listAiMessages, listAiModelOptions } from '@/api/ai'
import { streamAiChat } from '@/utils/sse'
import type { AiStreamSession } from '@/utils/sse'
import { FLAG } from '@/constants/common'
import { THINKING_DEPTHS, DEFAULT_THINKING_DEPTH } from '@/constants/ai'
import type { AiChatSession, AiModelConfig, ThinkingDepth } from '@/types/api'

defineOptions({ name: 'AiChat' })

marked.use({ gfm: true, breaks: true })

// AI 回复 Markdown 渲染（先 marked 再 DOMPurify 消毒，防提示注入的 HTML/XSS）
function renderMarkdown(content: string): string {
  const html = marked.parse(content) as string
  return DOMPurify.sanitize(html)
}

// ============ 会话列表 ============
const sessions = ref<AiChatSession[]>([])
const currentSessionId = ref<number | null>(null)
const editingId = ref<number | null>(null)
const editingTitle = ref('')

async function loadSessions() {
  const res = await listAiSessions()
  sessions.value = res.data ?? []
}

function selectSession(id: number) {
  if (streaming.value) {
    window.$message?.warning('正在生成回复，请先停止')
    return
  }
  currentSessionId.value = id
  editingId.value = null
  messages.value = []
  currentDepth.value = DEFAULT_THINKING_DEPTH
  loadMessages()
}

function startRename(session: AiChatSession) {
  editingId.value = session.sessionId!
  editingTitle.value = session.title ?? ''
}

async function confirmRename() {
  const id = editingId.value
  const title = editingTitle.value.trim()
  editingId.value = null
  if (!id || !title) return
  await renameAiSession(id, title)
  await loadSessions()
}

function handleDeleteSession(session: AiChatSession) {
  window.$dialog?.warning({
    title: '删除确认',
    content: `是否删除会话「${session.title}」及其全部消息？`,
    positiveText: '删除',
    negativeText: '取消',
    onPositiveClick: async () => {
      await delAiSessions([session.sessionId!])
      if (currentSessionId.value === session.sessionId) {
        currentSessionId.value = null
        messages.value = []
      }
      await loadSessions()
      window.$message?.success('删除成功')
    },
  })
}

// ============ 新建会话 ============
const modelOptions = ref<AiModelConfig[]>([])
const newModelId = ref<number | null>(null)

const newModelSelectOptions = computed(() => [
  { label: '默认模型', value: 0 },
  ...modelOptions.value.map((m) => ({ label: `${m.modelName || m.configKey}（${m.model}）`, value: m.modelId! })),
])

async function handleCreateSession() {
  if (streaming.value) {
    window.$message?.warning('正在生成回复，请先停止')
    return
  }
  const res = await addAiSession({ modelId: newModelId.value ?? undefined })
  await loadSessions()
  currentSessionId.value = res.data?.sessionId ?? null
  messages.value = []
  currentDepth.value = DEFAULT_THINKING_DEPTH
}

// ============ 消息与流式 ============
interface ChatMsg {
  id?: number
  role: 'user' | 'assistant'
  content: string
  thinking?: string
  streaming?: boolean
  error?: string
}

const messages = ref<ChatMsg[]>([])
const input = ref('')
const streaming = ref(false)
const currentDepth = ref<ThinkingDepth>(DEFAULT_THINKING_DEPTH)
let activeStream: AiStreamSession | null = null

const currentSession = computed(() => sessions.value.find((s) => s.sessionId === currentSessionId.value) ?? null)
const currentModel = computed(() => modelOptions.value.find((m) => m.modelId === currentSession.value?.modelId) ?? null)
const thinkingEnabled = computed(() => currentModel.value?.supportsThinking === FLAG.YES)

const depthOptions = THINKING_DEPTHS

async function loadMessages() {
  if (!currentSessionId.value) return
  const res = await listAiMessages(currentSessionId.value)
  messages.value = (res.data ?? []).map((m) => ({
    id: m.messageId,
    role: (m.role as 'user' | 'assistant') ?? 'user',
    content: m.content ?? '',
    thinking: m.thinking ?? '',
  }))
  scrollToBottom(false)
}

function handleSend() {
  const content = input.value.trim()
  if (!currentSessionId.value || !content || streaming.value) return
  input.value = ''
  messages.value.push({ role: 'user', content })
  // 取响应式代理后再增量修改，保证视图更新
  messages.value.push({ role: 'assistant', content: '', thinking: '', streaming: true })
  const reply = messages.value[messages.value.length - 1]!
  streaming.value = true
  scrollToBottom()

  activeStream = streamAiChat(currentSessionId.value, content, currentDepth.value, {
    onContent: (text) => {
      reply.content += text
      scrollToBottom()
    },
    onThinking: (text) => {
      reply.thinking = (reply.thinking ?? '') + text
      scrollToBottom()
    },
    onDone: (data) => {
      reply.streaming = false
      if (data.messageId) reply.id = data.messageId
      finishStream()
      loadSessions()
    },
    onError: (msg) => {
      reply.streaming = false
      if (reply.content) {
        window.$message?.error(msg)
      } else {
        reply.error = msg
      }
      finishStream()
    },
  })
}

function handleStop() {
  activeStream?.abort()
  activeStream = null
  streaming.value = false
  const last = messages.value[messages.value.length - 1]
  if (last?.streaming) last.streaming = false
  loadSessions()
}

function finishStream() {
  activeStream = null
  streaming.value = false
}

function handleKeydown(e: KeyboardEvent) {
  if (e.key === 'Enter' && !e.shiftKey) {
    e.preventDefault()
    handleSend()
  }
}

// ============ 滚动 ============
const messageListRef = ref<HTMLElement | null>(null)
function scrollToBottom(smooth = true) {
  nextTick(() => {
    const el = messageListRef.value
    if (!el) return
    el.scrollTo({ top: el.scrollHeight, behavior: smooth ? 'smooth' : 'auto' })
  })
}

onMounted(async () => {
  await Promise.all([loadSessions(), listAiModelOptions().then((res) => (modelOptions.value = res.data ?? []))])
})
</script>

<template>
  <div class="chat-page">
    <!-- 左侧：会话列表 -->
    <div class="chat-side ql-card">
      <div class="side-top">
        <n-select v-model:value="newModelId" :options="newModelSelectOptions" size="small" placeholder="新会话模型" />
        <n-button type="primary" size="small" block @click="handleCreateSession">
          <template #icon><n-icon :component="AddOutline" :size="16" /></template>
          新建会话
        </n-button>
      </div>
      <n-scrollbar class="session-list">
        <div
          v-for="s in sessions"
          :key="s.sessionId"
          class="session-item"
          :class="{ active: s.sessionId === currentSessionId }"
          @click="selectSession(s.sessionId!)"
        >
          <template v-if="editingId === s.sessionId">
            <n-input
              v-model:value="editingTitle"
              size="tiny"
              autofocus
              @keyup.enter="confirmRename"
              @blur="confirmRename"
              @click.stop
            />
          </template>
          <template v-else>
            <span class="session-title">{{ s.title || '新对话' }}</span>
            <span class="session-actions" @click.stop>
              <n-icon :component="CreateOutline" :size="15" title="重命名" @click="startRename(s)" />
              <n-icon :component="TrashOutline" :size="15" title="删除" @click="handleDeleteSession(s)" />
            </span>
          </template>
        </div>
        <div v-if="!sessions.length" class="empty-tip">暂无会话，点击上方按钮新建</div>
      </n-scrollbar>
    </div>

    <!-- 右侧：对话区 -->
    <div class="chat-main ql-card">
      <div class="chat-header">
        <span class="chat-title">{{ currentSession?.title || 'AI 对话' }}</span>
        <span v-if="currentModel" class="chat-model mono">{{ currentModel.modelName || currentModel.model }}</span>
        <n-select
          v-if="thinkingEnabled"
          v-model:value="currentDepth"
          :options="depthOptions"
          size="small"
          style="width: 150px; margin-left: auto"
        />
      </div>

      <div ref="messageListRef" class="msg-list">
        <template v-if="messages.length">
          <div v-for="(msg, idx) in messages" :key="msg.id ?? `local-${idx}`" class="msg-row" :class="msg.role">
            <div class="bubble" :class="msg.role">
              <n-collapse v-if="msg.role === 'assistant' && msg.thinking" class="thinking-box">
                <n-collapse-item title="思考过程" name="thinking">
                  <div class="thinking-body">{{ msg.thinking }}</div>
                </n-collapse-item>
              </n-collapse>
              <div v-if="msg.role === 'assistant'" class="md-body" v-html="renderMarkdown(msg.content)" />
              <div v-else class="plain-body">{{ msg.content }}</div>
              <div v-if="msg.error" class="error-body">{{ msg.error }}</div>
            </div>
          </div>
        </template>
        <div v-else class="welcome">
          <h3>AI 对话</h3>
          <p>在左侧新建会话后即可开始对话。模型可在「模型配置」中管理，支持任意 OpenAI 兼容端点。</p>
        </div>
      </div>

      <div class="input-area">
        <n-input
          v-model:value="input"
          type="textarea"
          :rows="3"
          :disabled="!currentSessionId"
          :placeholder="currentSessionId ? '输入消息，Enter 发送，Shift+Enter 换行' : '请先在左侧新建会话'"
          @keydown="handleKeydown"
        />
        <n-space justify="end" class="input-actions">
          <n-button v-if="streaming" type="warning" size="small" @click="handleStop">
            <template #icon><n-icon :component="StopCircleOutline" :size="16" /></template>
            停止
          </n-button>
          <n-button v-else type="primary" size="small" :disabled="!currentSessionId || !input.trim()" @click="handleSend">
            <template #icon><n-icon :component="SendSharp" :size="16" /></template>
            发送
          </n-button>
        </n-space>
      </div>
    </div>
  </div>
</template>

<style lang="scss" scoped>
.chat-page {
  display: flex;
  gap: 12px;
  height: calc(100vh - 150px);
  min-height: 480px;
}

.ql-card {
  border: 1px solid var(--ql-border, #ebebeb);
  border-radius: var(--ql-radius);
}

.chat-side {
  width: 250px;
  flex-shrink: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.side-top {
  padding: 12px;
  display: flex;
  flex-direction: column;
  gap: 8px;
  border-bottom: 1px solid var(--ql-border, #ebebeb);
}

.session-list {
  flex: 1;
}

.session-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 10px 12px;
  cursor: pointer;
  border-bottom: 1px solid var(--ql-border, #f0f0f0);

  &:hover {
    background: rgba(128, 128, 128, 0.08);

    .session-actions {
      visibility: visible;
    }
  }

  &.active {
    background: rgba(0, 122, 255, 0.1);
  }

  .session-title {
    flex: 1;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
    font-size: 13px;
  }

  .session-actions {
    visibility: hidden;
    display: flex;
    gap: 6px;
    color: var(--ql-text-muted, #999);

    svg:hover {
      color: var(--ql-primary, #18a058);
    }
  }
}

.empty-tip {
  padding: 20px 12px;
  font-size: 12px;
  color: var(--ql-text-muted, #999);
  text-align: center;
}

.chat-main {
  flex: 1;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.chat-header {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 12px 16px;
  border-bottom: 1px solid var(--ql-border, #ebebeb);

  .chat-title {
    font-weight: 600;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  .chat-model {
    font-size: 12px;
    color: var(--ql-text-muted, #999);
  }
}

.msg-list {
  flex: 1;
  overflow-y: auto;
  padding: 16px;
}

.welcome {
  height: 100%;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  color: var(--ql-text-muted, #999);

  p {
    max-width: 420px;
    font-size: 13px;
    line-height: 1.6;
  }
}

.msg-row {
  display: flex;
  margin-bottom: 14px;

  &.user {
    justify-content: flex-end;
  }

  &.assistant {
    justify-content: flex-start;
  }
}

.bubble {
  max-width: 82%;
  padding: 10px 14px;
  border-radius: 10px;
  font-size: 14px;
  line-height: 1.7;

  &.user {
    background: var(--ql-primary, #18a058);
    color: #fff;
  }

  &.assistant {
    background: rgba(128, 128, 128, 0.08);
    border: 1px solid var(--ql-border, #ebebeb);
  }
}

.thinking-box {
  margin-bottom: 6px;

  :deep(.n-collapse-item__header) {
    font-size: 12px;
    color: var(--ql-text-muted, #999);
  }
}

.thinking-body {
  font-size: 12px;
  color: var(--ql-text-muted, #999);
  white-space: pre-wrap;
  word-break: break-word;
  max-height: 240px;
  overflow-y: auto;
}

.error-body {
  color: #d03050;
  font-size: 13px;
}

.plain-body {
  white-space: pre-wrap;
  word-break: break-word;
}

.md-body {
  word-break: break-word;

  :deep(p) {
    margin: 0 0 8px;

    &:last-child {
      margin-bottom: 0;
    }
  }

  :deep(pre) {
    background: rgba(128, 128, 128, 0.15);
    border-radius: 6px;
    padding: 10px 12px;
    overflow-x: auto;
    margin: 8px 0;

    code {
      background: transparent;
      padding: 0;
      font-family: 'JetBrains Mono', monospace;
      font-size: 13px;
    }
  }

  :deep(code) {
    background: rgba(128, 128, 128, 0.15);
    border-radius: 4px;
    padding: 1px 5px;
    font-family: 'JetBrains Mono', monospace;
    font-size: 13px;
  }

  :deep(ul),
  :deep(ol) {
    margin: 8px 0;
    padding-left: 20px;
  }

  :deep(table) {
    border-collapse: collapse;
    margin: 8px 0;

    th,
    td {
      border: 1px solid var(--ql-border, #ddd);
      padding: 4px 10px;
      font-size: 13px;
    }
  }

  :deep(blockquote) {
    margin: 8px 0;
    padding: 2px 10px;
    border-left: 3px solid var(--ql-border, #ccc);
    color: var(--ql-text-muted, #999);
  }

  :deep(a) {
    color: var(--ql-primary, #18a058);
  }
}

.input-area {
  border-top: 1px solid var(--ql-border, #ebebeb);
  padding: 12px 16px;
}

.input-actions {
  margin-top: 8px;
}

.mono {
  font-family: 'JetBrains Mono', monospace;
}
</style>
