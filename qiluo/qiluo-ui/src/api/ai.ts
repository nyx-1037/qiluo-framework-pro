import request from '@/utils/request'
import type { AiChatMessage, AiChatSession, AiModelConfig, ApiResponse, PageQuery } from '@/types/api'

// ============ AI 模型配置 ============

export function listAiModel(params: PageQuery) {
  return request.list<AiModelConfig>('/ai/model/list', { params })
}

export function getAiModel(modelId: number) {
  return request.get<ApiResponse<AiModelConfig>>(`/ai/model/${modelId}`)
}

export function addAiModel(data: AiModelConfig) {
  return request.post<ApiResponse<null>>('/ai/model', data)
}

// 编辑（apiKey 回显为 ****** 掩码，原样回传后端识别掩码跳过更新）
export function updateAiModel(data: AiModelConfig) {
  return request.put<ApiResponse<null>>('/ai/model', data)
}

export function delAiModel(modelIds: Array<number | string>) {
  return request.delete<ApiResponse<null>>(`/ai/model/${modelIds.join(',')}`)
}

// 设为默认模型
export function setAiModelDefault(modelId: number) {
  return request.put<ApiResponse<null>>(`/ai/model/default/${modelId}`)
}

// ============ AI 对话 ============

export function listAiSessions() {
  return request.get<ApiResponse<AiChatSession[]>>('/ai/chat/sessions')
}

export function addAiSession(data: { title?: string; modelId?: number }) {
  return request.post<ApiResponse<AiChatSession>>('/ai/chat/sessions', data)
}

export function renameAiSession(sessionId: number, title: string) {
  return request.put<ApiResponse<null>>(`/ai/chat/sessions/${sessionId}`, { title })
}

export function delAiSessions(sessionIds: Array<number | string>) {
  return request.delete<ApiResponse<null>>(`/ai/chat/sessions/${sessionIds.join(',')}`)
}

export function listAiMessages(sessionId: number) {
  return request.get<ApiResponse<AiChatMessage[]>>(`/ai/chat/sessions/${sessionId}/messages`)
}

// 已启用模型选项（对话页下拉，不含密钥）
export function listAiModelOptions() {
  return request.get<ApiResponse<AiModelConfig[]>>('/ai/chat/model/options')
}
