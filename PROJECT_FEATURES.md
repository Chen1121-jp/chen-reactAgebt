# chen-reactagent 项目技术全景文档

> 用于简历撰写的完整功能清单 — 最后更新：2026-06-20

---

## 一、项目概述

**项目名称：** chen-reactagent — 基于 ReAct 范式的多工具智能旅行规划 Agent 系统

**一句话描述：** 从零自研了一套具备自主思考与工具调用能力的 AI Agent 框架，集成 RAG 检索增强、多工具编排、流式 SSE 推送和结构化输出，面向旅行规划场景实现了端到端的智能对话系统。

**技术栈：** Java 21 / Spring Boot 3.5 / Spring AI 1.1 / 阿里云 DashScope / PostgreSQL + PgVector / Maven

**代码规模：** 26 个 Java 源文件，9 个功能包，4 套测试用例

---

## 二、自研 Agent 框架（agent/ 包）

### 2.1 三层继承体系 — 状态机 + ReAct 模式 + 工具调用

自行设计并实现了一套分层 Agent 架构，不使用第三方 Agent 框架，完全手写核心逻辑：

```
BaseAgent (抽象基类)
  └── ReActAgent (Think → Act 抽象)
        └── ToolCallAgent (工具调用实现)
              └── ChenManus (最终业务 Agent)
```

### 2.2 BaseAgent — Agent 生命周期引擎

| 功能点 | 实现细节 |
|--------|----------|
| **状态机管理** | 定义 `IDLE → RUNNING → FINISHED / ERROR` 四态流转，严格校验状态转换合法性 |
| **步数控制** | 可配置最大步数（默认 10 步），防止 Agent 无限循环浪费 Token |
| **同步执行 `run()`** | 逐步骤执行 think→act 循环，每一步记录日志和中间结果，最终聚合为完整响应 |
| **SSE 流式推送 `runStream()`** | 基于 `SseEmitter` + `CompletableFuture` 异步执行，每完成一步**实时向前端推送**该步结果 + 最终状态；超时 300 秒自动断开 + 清理资源 |
| **对话历史管理** | 自维护 `List<Message>` 会话记录，支持多轮工具调用上下文累积 |
| **异常兜底** | 捕获 `BusinessException` 后优雅降级，状态置为 `ERROR` 并返回错误描述，不崩溃 |
| **资源清理** | 模板方法 `cleanup()` 钩子，SSE timeout / completion 回调中自动触发 |

### 2.3 ReActAgent — Think → Act 循环抽象

- 定义 `think()` 抽象方法：LLM 决定是否需要调用工具 → 返回 boolean
- 定义 `act()` 抽象方法：执行工具并获得结果
- `step()` 模板方法固化流程：**Think（推理）→ Act（行动）→ 循环**，是 ReAct 论文范式的直接工程实现
- `think()` 返回 false 时自动将状态置为 FINISHED 并终止循环

### 2.4 ToolCallAgent — 工具调用执行器

| 功能点 | 实现细节 |
|--------|----------|
| **Think 阶段** | 组装 Prompt（System Prompt + 消息历史 + nextStepPrompt），调用 ChatClient 发起 LLM 请求，通过 `toolCallbacks` 声明可用工具列表，LLM 返回工具调用意图 |
| **工具选择日志** | 打印每个选中工具的名称 + 参数 JSON，完整记录 Agent 的决策链路 |
| **工具调用判断** | 解析 `AssistantMessage.getToolCalls()`，列表为空 → 对话结束无需行动；非空 → 进入 Act |
| **Act 阶段** | 通过 Spring AI `ToolCallingManager` 统一执行工具，返回 `ToolResponseMessage` 写回 conversationHistory，实现工具结果的自反馈闭环 |
| **ChatOptions** | 使用 DashScope 专有配置，禁用内置工具执行（`internalToolExecutionEnabled=false`），完全由框架代码控制执行逻辑 |
| **异常隔离** | think 异常时记录 AssistantMessage 错误文本进入对话历史；act 异常时抛出 RuntimeException，不污染 Agent 状态 |

### 2.5 ChenManus — 最终业务 Agent

- Spring `@Component` Bean，自动注入 `ChatModel` + 全部 `ToolCallback[]`
- 配置双提示词策略：
  - **System Prompt** — 定义旅行规划师身份 + 工具使用规则
  - **NextStep Prompt** — 每轮工具调用后追加的引导指令（主动选工具、分步解决、终止指令）
- 挂载 `SimpleLoggerAdvisor` 记录每次 LLM 请求/响应的原始文本
- 最大步数 10，ChatClient 手动构造，提供完整自定义能力

---

## 三、工具系统（tools/ 包）— 4 个可被 LLM 调用的工具

所有工具统一通过 Spring AI `@Tool` 注解声明，由 `ToolRegistration` 集中注册为 Bean，Agent 和 ChatClient 共享同一套工具数组。

### 3.1 WeatherTool — 15 日天气预报

| 项目 | 详情 |
|------|------|
| **实现方式** | 调用阿里云 DashScope MCP 市场 API（JSON-RPC 2.0 协议） |
| **协议格式** | 手写 JSON-RPC 2.0 请求体（method: `tools/call`，name: `城市15日预报`） |
| **认证方式** | Bearer Token 认证 |
| **超时控制** | 30 秒 HTTP 超时 |
| **异常处理** | 解析 API 返回的 `error` 字段，失败时返回可读错误信息而非抛异常 |
| **返回格式** | 直接透传 MCP content 字段给 LLM |

### 3.2 WebSearchTool — 百度搜索引擎

| 项目 | 详情 |
|------|------|
| **实现方式** | 调用 SearchAPI.io 第三方搜索 API，指定 `engine=baidu` |
| **结果处理** | 取前 5 条有机搜索结果，转为 JSON 字符串返回 |
| **异常处理** | HTTP 异常捕获后返回友好错误信息 |

### 3.3 EmailTool — Markdown 转 HTML 邮件发送

| 项目 | 详情 |
|------|------|
| **核心功能** | 接收 LLM 生成的 Markdown 正文 → **内存中实时转换为风格化 HTML** → 发送 |
| **Markdown 引擎** | Flexmark（支持表格、删除线、任务列表、Emoji、自动链接 5 种扩展语法） |
| **HTML 样式** | 包裹响应式容器样式（max-width 680px、系统原生字体栈、行高 1.7），无需外部 CSS |
| **编码处理** | UTF-8 编码，MimeMessageHelper 构建，支持中文邮件主题和正文 |
| **配置方式** | `JavaMailSender` + `application.yml` 注入邮件服务器配置 |
| **性能优化** | Flexmark Parser/Renderer 使用 `static final` 单例，类加载时初始化一次，全局复用 |

### 3.4 TerminateTool — 任务终止信号

- 最简单但不可缺的工具，告诉 LLM "你可以调用 `doTerminate` 来主动结束对话"
- Agent 在完成所有子任务后调用此工具 → `think()` 检测到无工具调用 → 状态变 `FINISHED`

### 3.5 ToolRegistration — 统一注册中心

- `@Configuration` 配置类，从 `application.yml` 注入各 API Key 和 Mail 配置
- 返回 `ToolCallback[]` Bean，所有工具一次性注册，被 `ChenManus` 和 `AiMasterApp` 共用
- 新增工具只需在此类加一行，符合开闭原则

---

## 四、RAG 检索增强生成（rag/ 包）

### 4.1 向量存储引擎 — AttRactionPgVectorStoreConfig

| 配置项 | 值 |
|--------|-----|
| **向量数据库** | PostgreSQL + PgVector 扩展 |
| **索引类型** | HNSW（分层可导航小世界图，高精度 + 高速度） |
| **距离算法** | 余弦距离 (COSINE_DISTANCE) |
| **向量维度** | 1024（匹配 DashScope Embedding 输出） |
| **表名** | `pgvectors_store`，自动建表 (`initializeSchema=true`) |
| **批量写入** | 每批 10000 条 maxDocumentBatchSize，实际分批 10 条/批 |

### 4.2 数据加载管道

```
PostgreSQL attraction_details 表
  → AttractionPgSqlLoader.loadFormPgsql()
    → 将数据库行转换为 Spring AI Document（text + metadata[city/lat/lng/ticket]）
      → MyKeywordEnricher.enrichDocuments()
        → LLM 为每条文档提取 5 个关键词写入 metadata
          → PgVectorStore.add() 批量写入向量库
```

### 4.3 启动时自动初始化 — ApplicationRunner

- 启动时查询向量表行数，数据已存在则跳过，**避免重复写入**
- 幂等设计，多次重启不会产生重复数据

### 4.4 检索增强顾问 — RagCustomAdvisorFactory

| 参数 | 值 |
|------|-----|
| **检索方式** | `VectorStoreDocumentRetriever` 语义检索 |
| **相似度阈值** | 0.60（过滤低相关结果） |
| **Top-K** | 5 条最相关文档 |
| **查询增强** | `ContextualQueryAugmenter` — 当检索无结果时，返回提示引导用户回到旅行领域 |

### 4.5 MyKeywordEnricher — LLM 关键词增强

- 使用 `KeywordMetadataEnricher`（Spring AI 内置），调用 DashScope 模型为每条景点文档自动提取 5 个关键词
- 增强后的 metadata 提升 PgVector 检索的召回精度

---

## 五、AiMasterApp — 直接对话应用层

Agent 模式之外的**备选调用路径**，面向不需要多步自主规划的简单对话场景：

| 方法 | 返回 | 特点 |
|------|------|------|
| `doChat(message, chatId)` | `TravelPlan` 结构化对象 | Spring AI 自动将 LLM 输出反序列化为嵌套 Record |
| `doChatWithTool(message, chatId)` | `String` 原始文本 | 保留工具调用能力，返回自然语言 |

**共用能力：** ChatMemory (JDBC 持久化，滑动窗口 10 条) + RAG Advisor + 全部 ToolCallbacks

---

## 六、提示词工程（prompt/ 包）

### 6.1 AgentPrompt — 旅行规划师 System Prompt

精心设计的结构化 System Prompt，全长约 900 字符，包含：

- **身份定义：** 资深旅行规划师，有全球旅行经验和目的地知识
- **行动准则：** 缺数据时主动搜索 → 查天气后再规划 → 规划完后再发邮件（隐式定义了工具调用顺序）
- **能力边界：** 景点推荐、住宿匹配、美食挖掘、交通规划、预算控制
- **输出结构约束：** 行程概览 → 每日行程（三段式） → 预算明细 → 实用贴士
- **格式约束：** 全程中文回复，景点名/地名保留原文，热情有感染力的语气
- **兜底模板：** `emptyContextPromptTemplate`，RAG 检索无结果时引导用户回到旅游问题

### 6.2 TravelPlan — 结构化输出 DTO

使用 Java Record 定义 4 层嵌套数据结构：

```
TravelPlan
├── destination, totalDays, budget, overview, highlights[]
├── dailyPlans: DailyPlan[]
│   ├── day, theme
│   ├── morning / afternoon / evening: Activity[]
│   │   └── name, description, duration, cost
│   └── meals[]
└── budgetBreakdown: BudgetBreakdown
    └── total, accommodation, food, transportation, attractions, other
└── tips[]
```

Spring AI 利用此 Record 定义自动完成 LLM 输出 → Java 对象的 JSON Schema 映射。

---

## 七、异常处理体系（exception/ 包）

| 组件 | 职责 |
|------|------|
| `BaseResponse<T>` | 统一响应体：`{code, data, message}`，泛型支持任意数据类型 |
| `ResultUtils` | 静态工厂方法：`success(data)` / `error(code, msg)` / `error(ErrorCode)` |
| `ErrorCode` | 枚举错误码体系（含 AI 专用码：AI_TIMEOUT=10008, AI_TOKEN_OVER_LIMIT=10010） |
| `BusinessException` | 继承 RuntimeException，携带 `(code, message)` 的业务异常 |
| `ThrowUtils` | 断言式工具：`throwIf(condition, errorCode, msg)`，消除 if-throw 模板代码 |
| `GlobalExceptionHandler` | `@RestControllerAdvice` 全局切面，BusinessException → warn 日志 + 200 状态码；RuntimeException → error 日志 + 系统错误兜底 |

---

## 八、技术亮点总结（可直接用于简历）

### 架构设计能力
1. **从零实现 Agent 框架** — 三层抽象继承体系（BaseAgent → ReActAgent → ToolCallAgent），不依赖现成 Agent 框架，完全自主编码
2. **ReAct 论文范式落地** — 将 Think → Act → Observe 循环工程化为 Java 状态机，控制 Agent 推理质量和终止条件
3. **多模式支持** — 同一项目提供 Agent 自主循环模式 + ChatClient 直接对话模式，灵活适配不同业务复杂度

### AI 工程能力
4. **LLM 工具调用** — 基于 Spring AI ToolCallback 机制，统一注册 4 个工具，LLM 自主选择调用时机和参数
5. **RAG 全栈实现** — 从数据库加载 → Embedding 向量化 → HNSW 索引 → 语义检索 → 关键词增强 → 查询增强，完整 RAG 管线
6. **提示词工程** — 结构化的 System Prompt 设计，控制 LLM 输出格式、工具调用顺序和对话风格
7. **结构化输出** — 通过 Java Record 定义嵌套 DTO，利用 Spring AI Tool 自动实现 LLM 自由文本 → 结构化 JSON 的映射

### 工程实践能力
8. **流式响应 SSE** — 异步非阻塞推送 Agent 每一步执行结果，300s 超时 + 资源自动清理
9. **统一异常体系** — 枚举错误码 + 断言工具 + 全局切面，全链路异常不泄漏到前端
10. **PostgreSQL + PgVector** — 向量数据库的 HNSW 索引优化、批量写入、幂等初始化
11. **MCP 协议集成** — 手动构造 JSON-RPC 2.0 请求调用阿里云 DashScope MCP 市场的天气服务
12. **外部 API 集成** — SearchAPI.io 搜索引擎、Spring Mail 邮件发送、Flexmark Markdown 渲染
13. **配置管理** — Spring Profile 多环境隔离、API Key 外部化、Knife4j 自动文档

---

## 九、项目目录结构

```
src/main/java/com/chen/agent/
├── ChenReactagentApplication.java     # Spring Boot 启动类
├── agent/                              # Agent 核心引擎
│   ├── BaseAgent.java                  #   Agent 生命周期基类（状态机 + 循环 + SSE）
│   ├── ReActAgent.java                #   Think → Act 抽象
│   ├── ToolCallAgent.java             #   工具调用执行器
│   ├── ChenManus.java                 #   最终 Agent Bean
│   └── model/
│       └── AgentState.java            #   IDLE/RUNNING/FINISHED/ERROR 状态枚举
├── aiMasterApp/
│   └── AiMasterApp.java               # 直接对话应用层（RAG + Tool + Memory）
├── controller/
│   └── HealthController.java          # 健康检查端点
├── exception/                          # 异常处理体系
│   ├── BaseResponse.java              #   统一响应体
│   ├── BusinessException.java         #   业务异常
│   ├── ErrorCode.java                 #   错误码枚举
│   ├── GlobalExceptionHandler.java    #   全局异常切面
│   ├── ResultUtils.java               #   响应构造工具
│   └── ThrowUtils.java                #   断言工具
├── prompt/                             # 提示词与数据模型
│   ├── AgentPrompt.java               #   System Prompt + 兜底模板
│   └── TravelPlan.java               #   旅行计划结构 DTO（4 层嵌套 Record）
├── rag/                                # RAG 检索增强管线
│   ├── AttRactionPgVectorStoreConfig.java    #   PgVector 向量库配置 + 启动初始化
│   ├── AttractionPgSqlLoader.java           #   数据库 → Document 加载器
│   ├── ContextualQueryAugmenterFactory.java #   查询增强器工厂
│   ├── MyKeywordEnricher.java               #   LLM 关键词元数据增强
│   └── RagCustomAdvisorFactory.java         #   检索增强顾问工厂
└── tools/                              # LLM 可调用工具
    ├── ToolRegistration.java          #   工具统一注册中心
    ├── WeatherTool.java               #   15 日天气预报（MCP）
    ├── WebSearchTool.java             #   百度搜索
    ├── EmailTool.java                 #   Markdown → HTML 邮件
    └── TerminateTool.java             #   任务终止

src/main/resources/
├── application.yml                    # 主配置（PostgreSQL + DashScope + 多环境）
├── application-local.yml              # 本地环境覆盖配置
└── mcp-servers.json                   # MCP 服务器配置（高德地图）

src/test/java/com/chen/agent/
├── ChenReactagentApplicationTests.java
├── agent/ChenManusTest.java           # Agent 集成测试（完整旅行规划流程）
├── aiMasterApp/AiMasterAppTest.java   # AiMasterApp 测试
└── tools/EmailToolTest.java           # 邮件工具单元测试
```

---

## 十、简历撰写建议

### 项目名称建议
> **基于 ReAct 范式的多工具智能旅行规划 Agent 系统**

### 项目描述（一段话版本）
> 独立设计并实现了一套基于 ReAct 范式的 AI Agent 框架，采用三层抽象继承架构（BaseAgent → ReActAgent → ToolCallAgent），集成大模型工具调用、RAG 检索增强生成、SSE 流式推送和结构化输出能力。系统支持 4 个可被 LLM 自主调用的工具（天气查询、网页搜索、邮件发送、任务终止），通过 PostgreSQL + PgVector 实现景点数据的向量化存储和语义检索，使用 Java Record 定义嵌套 DTO 完成 AI 输出到结构化对象映射。

### 技术关键词
`Java 21` `Spring Boot 3.5` `Spring AI` `ReAct Agent` `LLM 工具调用` `RAG` `PgVector` `HNSW` `SSE 流式推送` `阿里云 DashScope` `MCP 协议` `JSON-RPC 2.0` `Markdown → HTML` `异常处理体系` `Knife4j`

### 可以量化的点（面试用）
- 自研 Agent 框架，3 层抽象，核心代码 ~500 行
- 4 个 LLM 可调用工具，覆盖天气、搜索、邮件三种外部 API
- RAG 管线完整度：DB 加载 → Embedding → HNSW 索引 → 语义检索 → 关键词增强
- 支持 2 种调用模式：Agent 自主循环 + ChatClient 直接对话
- SSE 流式推送，300s 超时控制，异步非阻塞
- 统一异常处理，10 个错误码枚举，全局切面兜底
