/** 前后端统一接口类型定义（与 docs/API_CONTRACT.md 严格一致） */

export interface ApiResult<T> {
  code: number
  message: string
  data: T
  timestamp: string
}

export type AgentStage =
  | 'IDLE'
  | 'CONFIRMING_ENTITY'
  | 'COLLECTING_INFO'
  | 'PLAN_GENERATED'
  | 'PENDING_CONFIRMATION'
  | 'COMPLETED'
  | 'CANCELLED'
  | 'EMERGENCY_STOPPED'

export type SensitiveActionType =
  | 'SUBMIT_APPOINTMENT'
  | 'MODIFY_OR_CANCEL_APPOINTMENT'
  | 'CREATE_REMINDER'
  | 'NOTIFY_FAMILY'
  | 'MODIFY_CONFIRMED_PLAN'

export interface TaskPlanStep {
  stepNo: number
  title: string
  detail: string
  status: string
}

export interface ConfirmCard {
  actionType: SensitiveActionType
  actionLabel: string
  hospitalAndDept: string
  dateAndTime: string
  notifyTarget: string
  possibleImpact: string
}

export interface SummaryCard {
  bookingNo: string
  visitDateTime: string
  hospitalAndDept: string
  requiredMaterials: string[]
  suggestedDepartTime: string
  familyNotifyStatus: string
  reminderStatus: string
}

export interface ChatRequest {
  sessionId?: string
  elderId: number
  message: string
  simulateToolFailure?: boolean
}

export interface ChatResponse {
  sessionId: string
  stage: AgentStage
  replyText: string
  quickOptions: string[]
  emergencyAlert: boolean
  medicalBoundaryRefused: boolean
  taskPlan?: TaskPlanStep[]
  confirmCard?: ConfirmCard
  summaryCard?: SummaryCard
}

export interface ConfirmActionRequest {
  sessionId: string
  actionType: SensitiveActionType
  confirmed: boolean
}
