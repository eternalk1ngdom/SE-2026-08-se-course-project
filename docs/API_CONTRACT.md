# 前后端统一 REST API 接口契约（v1.0 冻结版）

> **目的**：供王骏曦、李彝杰、雷洪、陈敬涛、张明辉、蔡继辉 6 人并行开发对齐字段使用。  
> **在线调试文档**：后端启动后访问 `http://localhost:8080/doc.html`（Knife4j）

---

## 一、统一返回格式与错误码

所有接口均返回以下 JSON 包装结构：

```json
{
  "code": 200,
  "message": "操作成功",
  "data": {},
  "timestamp": "2026-12-30T20:15:00"
}
```

| 错误码 `code` | 含义 | 典型触发场景 |
| :--- | :--- | :--- |
| `200` | 成功 | 正常处理 |
| `400` | 参数错误 | 缺少必填字段或日期格式非法 |
| `401` | 未登录 / Token 无效 | 未携带有效 JWT |
| `403` | 越权禁止访问 | **未获老人授权的家属尝试查看复诊事项** |
| `404` | 资源不存在 | 会话 ID、任务 ID 或医院科室不存在 |
| `409` | 业务冲突 | 指定日期号源已满、或与老人已有日程冲突 |
| `503` | 模拟工具调用失败 | 预约/出行/通知模拟工具触发故障开关（用于异常处理测试） |

---

## 二、智能体核心接口（负责人：王骏曦，已实现）

### 1. 发送对话消息（支持自然语言/语音转写文本）
- **路径**：`POST /api/v1/agent/chat`
- **请求体**：
  ```json
  {
    "sessionId": "可选，首次对话留空由后端生成",
    "elderId": 1,
    "message": "最近医生让我再去一院看心脏，后天有空，帮我安排一下",
    "simulateToolFailure": false
  }
  ```
- **响应体 `data`（`ChatResponse`）**：
  ```json
  {
    "sessionId": "sess-xxxx",
    "stage": "CONFIRMING_ENTITY | COLLECTING_INFO | PLAN_GENERATED | PENDING_CONFIRMATION | COMPLETED | CANCELLED | EMERGENCY_STOPPED",
    "replyText": "请问您是要去【市第一人民医院 心血管内科】复诊吗？",
    "quickOptions": ["是的，就去这里", "不是，重新说医院"],
    "emergencyAlert": false,
    "medicalBoundaryRefused": false,
    "taskPlan": null,
    "confirmCard": null,
    "summaryCard": null
  }
  ```

### 2. 明确确认关键操作（5 类敏感操作硬闸门）
- **路径**：`POST /api/v1/agent/confirm`
- **请求体**：
  ```json
  {
    "sessionId": "sess-xxxx",
    "actionType": "SUBMIT_APPOINTMENT | MODIFY_OR_CANCEL_APPOINTMENT | CREATE_REMINDER | NOTIFY_FAMILY | MODIFY_CONFIRMED_PLAN",
    "confirmed": true
  }
  ```
- **说明**：仅当 `confirmed = true` 时，后端才真正调用工具执行锁号、建提醒与发送家属通知，并返回含 5 项必显要素的 `summaryCard`（预约时间、医院科室、所需材料、建议出发时间、家属通知状态）。

### 3. 修改或重新安排任务计划
- **路径**：`POST /api/v1/agent/plan/modify`
- **请求体**：
  ```json
  {
    "sessionId": "sess-xxxx",
    "hospitalName": "可选，新医院",
    "deptName": "可选，新科室",
    "expectedDate": "可选，YYYY-MM-DD",
    "needAccompany": true,
    "needTravelRemind": true,
    "needNotifyFamily": true
  }
  ```

### 4. 取消当前整个复诊办理任务
- **路径**：`POST /api/v1/agent/cancel`
- **请求体**：`{ "sessionId": "sess-xxxx", "reason": "临时有事" }`

### 5. 查询当前会话状态（用于前端刷新恢复）
- **路径**：`GET /api/v1/agent/session/{sessionId}`

---

## 三、预约与日程接口（负责人：李彝杰，已预留骨架）

- `GET /api/v1/appointments/match?keyword=一院` — 口语医院/科室模糊匹配
- `GET /api/v1/appointments/slots?hospitalName=...&deptName=...&date=YYYY-MM-DD` — 查询可用号源与备选时段
- `GET /api/v1/schedules/elder/{elderId}` — 查询老人已有日程与系统创建的复诊/出发提醒
- `POST /api/v1/appointments/fault-switch?enabled=true` — 模拟工具故障开关（便于测试工具失败异常处理）

---

## 四、认证、授权、出行与家属端接口（负责人：雷洪，已预留骨架）

- `POST /api/v1/auth/login` — 老人/家属登录，返回 JWT Token 与角色信息
- `GET /api/v1/family/elder/{elderId}/tasks` — **家属查看已授权老人的待办复诊事项**（未授权返回 `403`）
- `POST /api/v1/family/auth` — 老人授权或撤销指定家属权限
- `GET /api/v1/family/notifications/{familyId}` — 查询模拟家属收到的通知列表
- `GET /api/v1/travel/plan?elderId=1&hospitalName=...&visitTime=09:00&transport=打车` — 模拟出行规划建议出发时间
