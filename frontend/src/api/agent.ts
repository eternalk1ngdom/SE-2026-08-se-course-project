import { http } from './http'
import type { ApiResult, ChatRequest, ChatResponse, ConfirmActionRequest } from '../types/agent'

export async function sendChatMessage(payload: ChatRequest): Promise<ApiResult<ChatResponse>> {
  const { data } = await http.post<ApiResult<ChatResponse>>('/agent/chat', payload)
  return data
}

export async function confirmSensitiveAction(payload: ConfirmActionRequest): Promise<ApiResult<ChatResponse>> {
  const { data } = await http.post<ApiResult<ChatResponse>>('/agent/confirm', payload)
  return data
}

export async function cancelCurrentTask(sessionId: string, reason = '用户主动取消'): Promise<ApiResult<ChatResponse>> {
  const { data } = await http.post<ApiResult<ChatResponse>>('/agent/cancel', { sessionId, reason })
  return data
}
