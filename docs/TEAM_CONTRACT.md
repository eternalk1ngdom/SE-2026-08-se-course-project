# 第 8 组全员研发与协作契约（Team Contract）

> **适用范围**：2026-2027-1《软件工程学》第 8 组全体成员（组长：王骏曦；组员：李彝杰、陈敬涛、雷洪、张明辉、蔡继辉）  
> **生效仓库**：`https://github.com/eternalk1ngdom/SE-2026-08-se-course-project`  
> **核心原则**：本项目是《软件工程学》课程大作业，严格按“企业级规范留痕 + 个人成果独立可核验”执行。凡违反以下铁律的 PR，组长可直接打回整改。

---

## 一、Git 与 GitHub 分支铁律

1. **三层分支规范**：
   - `main`：主分支，仅存放最终验收通过的可运行版本。**绝对禁止任何人直接 `git push origin main`。**
   - `dev`：日常开发集成分支（默认分支）。**禁止直接 `git push origin dev`。**
   - `feature/<模块名>`：各人开发分支，必须从最新 `dev` 拉取。
2. **禁止破坏历史**：严禁在公共分支执行 `git push --force` 或强行改写他人提交历史。
3. **个人身份绑定**：首次提交前务必确认本地 Git 邮箱与 GitHub 账号绑定邮箱一致：
   ```bash
   git config --global user.name "你的名字或GitHub用户名"
   git config --global user.email "你注册GitHub时的邮箱"
   ```

---

## 二、中文 Commit 信息规范（强对齐评分标准）

所有 Commit **必须使用规范中文**，严格遵循作业格式：

```text
[模块] 功能描述/修复内容
```

- **合法的 `[模块]` 白名单（共 11 个，禁止自造）**：
  `[架构]`、`[智能体]`、`[预约]`、`[日程]`、`[出行]`、`[家属]`、`[权限]`、`[前端]`、`[数据库]`、`[测试]`、`[文档]`
- **正确示范**：
  - `[智能体] 实现复诊缺失信息单步追问状态机`
  - `[预约] 新增医院科室口语别名模糊匹配与材料清单查询`
  - `[前端] 优化老年端二次确认弹窗大字号与高对比度样式`
  - `[测试] 补充无号源推荐与日程冲突异常测试用例及截图`
- **禁止出现（见即打回）**：
  - ❌ `update` / `fix` / `111` / `提交代码` / `改了点东西`
  - ❌ 英文提交信息或缺少 `[模块]` 前缀

---

## 三、Pull Request (PR) 与 Code Review 铁律

1. **全部通过 PR 合入**：`feature/xxx` 开发完成自测后，在 GitHub 提交中文 PR 合并到 `dev`，**按 PR 模板如实填写变更内容、关联的 `FR/NFR/TC` 编号与自测勾选**。
2. **禁止自审自合**：每个 PR 至少由 1 名其他团队成员（组长或跨模块队友）完成 Code Review 后才可合并。
3. **拒绝走过场式评审**：评审人必须留下至少 1 条有实质内容的中文意见（例如边界条件、异常兜底、命名或文档编号一致性）；作者针对意见修改后再推一次 Commit，保留完整的“评审 → 修改 → 合并”证据链。
4. **全员底线留痕指标**：结课交付前，**6 名成员每人至少完成 3 次有效 PR 合并 + 2 次有效评审他人 PR**。

---

## 四、技术栈与目录隔离契约（防冲突、防跑不通）

### 4.1 统一环境版本
- **后端**：`JDK 17+`（推荐 17 / 21 LTS，Maven 编译目标锁定 `17`）、`Maven 3.9+`、`Spring Boot 3.3.5`、`MyBatis-Plus 3.5.7`、`MySQL 8.0.x`、`JJWT 0.12.6`、`Knife4j 4.5.0`。
- **前端**：`Node.js 20+ LTS`、`npm 10+`（**全员统一用 `npm`，严禁混用 yarn/pnpm**）、`Vue 3.5`、`TypeScript 5.6`、`Vite 5.4`、`Element Plus 2.8`、`Pinia 2.2`、`Axios 1.7`。

### 4.2 6 人专属目录与分支归属

| 成员 | 专属分支 | 专属负责目录（主改区） | 核心模块 |
| :--- | :--- | :--- | :--- |
| **王骏曦（组长）** | `feature/init-scaffold` / `feature/followup-dialogue` | `backend/.../agent/`、`backend/.../common/`、`README.md` | 架构底座、复诊对话状态机、大模型接入、医疗与急诊安全红线 |
| **李彝杰** | `feature/appointment-schedule` | `backend/.../appointment/`、`backend/.../schedule/` | 口语模糊匹配、材料清单、预约查询/办理、日程冲突与提醒、故障开关 |
| **雷洪** | `feature/family-travel-auth` | `backend/.../auth/`、`backend/.../travel/`、`backend/.../family/` | JWT 鉴权拦截、老人授权家属、家属查看接口、出行规划、家属通知 |
| **陈敬涛** | `feature/ui-elder-chat` | `frontend/src/views/chat/`、`frontend/src/styles/`、`frontend/src/api/` | 适老化大字主题、老人主对话页、语音/模拟语音输入、急诊预警、返回/人工帮助 |
| **张明辉** | `feature/ui-confirm-card` | `frontend/src/views/plan/`、`frontend/src/views/family/`、`frontend/src/components/` | 5 类二次确认弹窗、计划修改/取消面板、办结事项卡片、授权管理与家属页 |
| **蔡继辉** | `feature/docs-qa` | `sql/`、`tests/`、`docs/` | 标准化测试库 `init.sql`、接口自动化验收脚本、第 1 章需求/附录 A 追溯/终审 |

- **公共文件修改规则**：修改 `pom.xml`、`package.json`、`sql/init.sql`、`docs/API_CONTRACT.md` 前必须在群里报备，由负责人合入 `dev` 后全员立即 `git pull origin dev`。

---

## 五、安全、编码与文档一致性红线

1. **零密钥泄露红线（公开仓库生死线）**：**绝对禁止**提交真实大模型 API Key、数据库密码、`.env`、`application-local.yml`。所有私密配置放本地 `.env` 或环境变量中。
2. **后端统一协议**：所有接口遵循 `/api/v1/...` 与统一返回体 `Result<T>`（详细契约见 `docs/API_CONTRACT.md`），业务异常通过 `BusinessException` 抛出，绝不向老年界面暴露堆栈报错。
3. **前端适老化红线**：正文字号 ≥ `18px`，主按钮高度 ≥ `48px`、字号 ≥ `20px`，单次只问 1 个核心问题，关键操作前必须弹出含 5 项要素的明确确认框，不得诱导确认。
4. **全局编号与图文一致**：`FR-xx` / `NFR-xx` / `UC-xx` / `TC-xx` / `NFT-xx` 编号由蔡继辉统一分配锁定。改代码影响需求/接口/表字段时必须同步改文档与附录 A。
5. **真实测试与 AI 记录**：每条测试必须真实执行、留存截图至 `docs/images/tests/` 并填真实执行人与日期；顺手在群里记录 AI 辅助成功与翻车纠偏的真实例子，供附录 B 汇总。

---

## 六、队友日常 Git 极简操作小抄

```bash
# 1. 每天写代码前，先同步最新 dev 到自己的分支
git checkout dev
git pull origin dev
git checkout feature/你的分支名
git merge dev

# 2. 写完一个小功能点后，按中文规范提交
git status
git add .
git commit -m "[你的模块] 用一句大白话写清干了啥"
git push -u origin feature/你的分支名

# 3. 打开 GitHub 网页，点击 "Compare & pull request"
#    确认 base: dev  <--  compare: feature/你的分支名
#    按模板填完中文说明，找组长或队友 Review 评论通过后合并！
```
