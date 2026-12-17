import { getToken } from '@/utils/auth'
import { AI_SSE_EVENT } from '@/constants/ai'
import type { ThinkingDepth } from '@/types/api'

/**
 * SSE 流式请求工具（fetch 实现，支持 POST + Authorization 头，EventSource 无法满足）
 *
 * 后端事件协议（data 均为 JSON 字符串）：
 *   content  {"text": "..."}               正文增量
 *   thinking {"text": "..."}               思考过程增量
 *   done     {"messageId": .., "totalTokens": ..}   完成帧
 *   error    {"msg": "..."}                失败帧
 */

interface AiStreamHandlers {
  onContent?: (text: string) => void
  onThinking?: (text: string) => void
  onDone?: (data: { messageId?: number; totalTokens?: number }) => void
  onError?: (msg: string) => void
}

export interface AiStreamSession {
  /** 中断生成（停止按钮），已生成的部分内容后端仍会落库 */
  abort: () => void
}

export function streamAiChat(
  sessionId: number,
  content: string,
  thinkingDepth: ThinkingDepth,
  handlers: AiStreamHandlers,
): AiStreamSession {
  const controller = new AbortController()

  void (async () => {
    try {
      const baseURL = import.meta.env.VITE_APP_BASE_API
      const res = await fetch(`${baseURL}/ai/chat/stream`, {
        method: 'POST',
        signal: controller.signal,
        headers: {
          'Content-Type': 'application/json',
          Authorization: `Bearer ${getToken()}`,
        },
        body: JSON.stringify({ sessionId, content, thinkingDepth }),
      })

      // 鉴权/权限等非流式响应：后端返回 AjaxResult JSON
      const contentType = res.headers.get('content-type') ?? ''
      if (!res.ok || !contentType.includes('text/event-stream')) {
        let msg = `请求失败（${res.status}）`
        try {
          const body = (await res.json()) as { msg?: string }
          if (body?.msg) msg = body.msg
        } catch {
          // 保留默认错误文案
        }
        handlers.onError?.(msg)
        return
      }

      const reader = res.body?.getReader()
      if (!reader) {
        handlers.onError?.('当前浏览器不支持流式读取')
        return
      }
      await readStream(reader, handlers)
    } catch (err) {
      if ((err as Error)?.name === 'AbortError') {
        // 用户主动停止：后端会保存已生成部分，无需报错
        return
      }
      handlers.onError?.('连接中断，请稍后重试')
    }
  })()

  return { abort: () => controller.abort() }
}

async function readStream(reader: ReadableStreamDefaultReader<Uint8Array>, handlers: AiStreamHandlers) {
  const decoder = new TextDecoder('utf-8')
  let buffer = ''

  for (;;) {
    const { done, value } = await reader.read()
    if (done) break
    buffer += decoder.decode(value, { stream: true })

    // SSE 帧以空行分隔
    let sep = buffer.indexOf('\n\n')
    while (sep !== -1) {
      dispatchFrame(buffer.slice(0, sep), handlers)
      buffer = buffer.slice(sep + 2)
      sep = buffer.indexOf('\n\n')
    }
  }
  if (buffer.trim()) {
    dispatchFrame(buffer, handlers)
  }
}

function dispatchFrame(frame: string, handlers: AiStreamHandlers) {
  let event = 'message'
  const dataLines: string[] = []
  for (const line of frame.split('\n')) {
    if (line.startsWith('event:')) {
      event = line.slice(6).trim()
    } else if (line.startsWith('data:')) {
      dataLines.push(line.slice(5).trimStart())
    }
  }
  if (!dataLines.length) return

  let payload: Record<string, unknown>
  try {
    payload = JSON.parse(dataLines.join('\n')) as Record<string, unknown>
  } catch {
    return
  }

  const text = typeof payload.text === 'string' ? payload.text : ''
  switch (event) {
    case AI_SSE_EVENT.CONTENT:
      handlers.onContent?.(text)
      break
    case AI_SSE_EVENT.THINKING:
      handlers.onThinking?.(text)
      break
    case AI_SSE_EVENT.DONE:
      handlers.onDone?.({
        messageId: typeof payload.messageId === 'number' ? payload.messageId : undefined,
        totalTokens: typeof payload.totalTokens === 'number' ? payload.totalTokens : undefined,
      })
      break
    case AI_SSE_EVENT.ERROR:
      handlers.onError?.(typeof payload.msg === 'string' ? payload.msg : '生成失败')
      break
    default:
      break
  }
}
