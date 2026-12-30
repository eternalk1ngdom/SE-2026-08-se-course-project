<template>
  <section class="chat-panel">
    <div class="chat-header">
      <h2>复诊事项语音/对话办理</h2>
      <div class="help-bar">
        <el-button class="elder-big-btn" @click="handleQuickSend('取消整个办理任务')">取消办理</el-button>
        <el-button type="warning" class="elder-big-btn" @click="handleQuickSend('我需要人工帮助')">人工帮助</el-button>
      </div>
    </div>

    <!-- 急诊红色警示条 -->
    <div v-if="latestResponse?.emergencyAlert" class="emergency-banner">
      ⚠️ 紧急健康提醒：检测到疑似紧急症状，系统已中止普通复诊预约，请立即拨打 120 或联系身边家属前往最近急诊！
    </div>

    <!-- 对话消息流 -->
    <div class="messages-box">
      <div v-for="(item, idx) in messages" :key="idx" :class="['msg-row', item.sender]">
        <div class="msg-bubble">{{ item.text }}</div>
      </div>
    </div>

    <!-- 最多3个快捷大按钮（避免连续出现大量选项） -->
    <div v-if="latestResponse?.quickOptions?.length" class="quick-options">
      <el-button
        v-for="opt in latestResponse.quickOptions.slice(0, 3)"
        :key="opt"
        type="primary"
        plain
        class="elder-big-btn"
        @click="handleQuickSend(opt)"
      >
        {{ opt }}
      </el-button>
    </div>

    <!-- 关键操作明确二次确认卡片（供张明辉在 feature/ui-confirm-card 中进一步增强） -->
    <div v-if="latestResponse?.confirmCard" class="confirm-card">
      <h3>请您核对以下复诊办理信息并明确确认</h3>
      <ul>
        <li><strong>即将执行的操作：</strong>{{ latestResponse.confirmCard.actionLabel }}</li>
        <li><strong>医院和科室：</strong>{{ latestResponse.confirmCard.hospitalAndDept }}</li>
        <li><strong>日期及时间：</strong>{{ latestResponse.confirmCard.dateAndTime }}</li>
        <li><strong>将通知的对象：</strong>{{ latestResponse.confirmCard.notifyTarget }}</li>
        <li><strong>可能产生的影响：</strong>{{ latestResponse.confirmCard.possibleImpact }}</li>
      </ul>
      <div class="confirm-actions">
        <el-button type="success" class="elder-big-btn" @click="handleConfirm(true)">我已核对，确认办理</el-button>
        <el-button type="danger" plain class="elder-big-btn" @click="handleConfirm(false)">暂不办理，返回修改</el-button>
      </div>
    </div>

    <!-- 办结复诊事项卡片（含5项必显要素） -->
    <div v-if="latestResponse?.summaryCard" class="summary-card">
      <h3>✅ 您的复诊事项已办妥</h3>
      <p><strong>预约时间：</strong>{{ latestResponse.summaryCard.visitDateTime }}</p>
      <p><strong>医院科室：</strong>{{ latestResponse.summaryCard.hospitalAndDept }}</p>
      <p><strong>所需材料：</strong>{{ latestResponse.summaryCard.requiredMaterials.join('、') }}</p>
      <p><strong>建议出发时间：</strong>{{ latestResponse.summaryCard.suggestedDepartTime }}</p>
      <p><strong>家属通知状态：</strong>{{ latestResponse.summaryCard.familyNotifyStatus }}</p>
    </div>

    <!-- 输入栏（文字 + 模拟语音兜底，陈敬涛可在 feature/ui-elder-chat 中接入 Web Speech API） -->
    <div class="input-bar">
      <el-input
        v-model="inputText"
        size="large"
        placeholder="请直接说出或输入您的复诊需求，例如：我后天想去一院看心脏"
        @keyup.enter="handleSend"
      />
      <el-button type="primary" class="elder-big-btn" :loading="loading" @click="handleSend">发送</el-button>
    </div>
  </section>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { sendChatMessage, confirmSensitiveAction } from '../../api/agent'
import { useUserStore } from '../../stores/user'
import type { ChatResponse } from '../../types/agent'

const userStore = useUserStore()
const sessionId = ref<string>('')
const inputText = ref<string>('')
const loading = ref<boolean>(false)
const latestResponse = ref<ChatResponse | null>(null)
const messages = ref<Array<{ sender: 'elder' | 'bot'; text: string }>>([
  { sender: 'bot', text: '您好！我是银龄复诊助手。您只需要用平时说话的方式告诉我您想去哪家医院、看什么科、大概哪天去，我一步一步帮您安排。' }
])

async function handleSend() {
  const text = inputText.value.trim()
  if (!text || loading.value) return
  inputText.value = ''
  await dispatchMessage(text)
}

async function handleQuickSend(text: string) {
  if (loading.value) return
  await dispatchMessage(text)
}

async function dispatchMessage(text: string) {
  messages.value.push({ sender: 'elder', text })
  loading.value = true
  try {
    const res = await sendChatMessage({
      sessionId: sessionId.value || undefined,
      elderId: userStore.userId,
      message: text
    })
    if (res.code === 200 && res.data) {
      sessionId.value = res.data.sessionId
      latestResponse.value = res.data
      messages.value.push({ sender: 'bot', text: res.data.replyText })
    } else {
      messages.value.push({ sender: 'bot', text: res.message || '请求暂时未成功，请稍后重试。' })
    }
  } catch {
    messages.value.push({ sender: 'bot', text: '当前未能连接到后端服务，请确认后端 8080 端口已启动。' })
  } finally {
    loading.value = false
  }
}

async function handleConfirm(confirmed: boolean) {
  if (!sessionId.value || !latestResponse.value?.confirmCard) return
  loading.value = true
  try {
    const res = await confirmSensitiveAction({
      sessionId: sessionId.value,
      actionType: latestResponse.value.confirmCard.actionType,
      confirmed
    })
    if (res.code === 200 && res.data) {
      latestResponse.value = res.data
      messages.value.push({ sender: 'bot', text: res.data.replyText })
    }
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.chat-panel {
  background: var(--elder-card-bg);
  border: 2px solid var(--elder-border);
  border-radius: 14px;
  padding: 24px;
}
.chat-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  flex-wrap: wrap;
  gap: 12px;
  margin-bottom: 16px;
}
.help-bar {
  display: flex;
  gap: 12px;
}
.emergency-banner {
  background: #fee2e2;
  color: var(--elder-danger);
  border: 3px solid var(--elder-danger);
  border-radius: 10px;
  padding: 16px;
  font-size: 22px;
  font-weight: 800;
  margin-bottom: 16px;
}
.messages-box {
  min-height: 260px;
  max-height: 420px;
  overflow-y: auto;
  padding: 12px;
  background: #f8fafc;
  border-radius: 10px;
  margin-bottom: 16px;
}
.msg-row {
  display: flex;
  margin-bottom: 14px;
}
.msg-row.elder {
  justify-content: flex-end;
}
.msg-bubble {
  max-width: 82%;
  padding: 14px 18px;
  border-radius: 12px;
  font-size: 20px;
  white-space: pre-line;
}
.msg-row.bot .msg-bubble {
  background: #e0f2fe;
  color: #0c4a6e;
}
.msg-row.elder .msg-bubble {
  background: var(--elder-primary);
  color: #ffffff;
}
.quick-options {
  display: flex;
  gap: 12px;
  flex-wrap: wrap;
  margin-bottom: 16px;
}
.confirm-card,
.summary-card {
  border: 3px solid var(--elder-primary);
  border-radius: 12px;
  padding: 20px;
  margin-bottom: 16px;
  background: #fffbeb;
}
.summary-card {
  border-color: var(--elder-success);
  background: #f0fdf4;
}
.confirm-actions {
  display: flex;
  gap: 16px;
  margin-top: 16px;
  flex-wrap: wrap;
}
.input-bar {
  display: flex;
  gap: 12px;
}
</style>
