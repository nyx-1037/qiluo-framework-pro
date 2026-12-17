import type { ThinkingDepth } from '@/types/api'

/**
 * AI 模块常量（与后端 qiluo-ai 的 AiConstants / SSE 事件协议对应）
 */

/** SSE 事件名（data 均为 JSON 字符串，协议详见 utils/sse.ts 头注释） */
export const AI_SSE_EVENT = {
  CONTENT: 'content',
  THINKING: 'thinking',
  DONE: 'done',
  ERROR: 'error',
} as const

/** 思考深度选项（唯一来源；映射 OpenAI 兼容 reasoning_effort） */
export const THINKING_DEPTHS: { label: string; value: ThinkingDepth }[] = [
  { label: '思考深度：关闭', value: 'none' },
  { label: '思考深度：低', value: 'low' },
  { label: '思考深度：中', value: 'medium' },
  { label: '思考深度：高', value: 'high' },
]

/** 默认思考深度 */
export const DEFAULT_THINKING_DEPTH: ThinkingDepth = 'none'
