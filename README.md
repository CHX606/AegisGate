# AegisGate

带中文管理后台的模型 API 网关。Go 处理模型路由、流式转发、限流和额度；
Java 处理配置、费用统计、API Key、账单和订单；React 提供可直接操作的管理界面。

## 功能

| 页面 / 模块 | 功能 |
| --- | --- |
| 总览 | 请求量、输入/输出 token、花费、成功率、延迟、每日趋势、模型与渠道分布 |
| 模型管理 | 对外别名、上游真实模型名、多渠道路由、输入/输出单价、启停 |
| 渠道管理 | 上游地址、加密保存 API Key、权重、启停、连通性探测、获取模型和勾选导入 |
| 调用日志 | 请求 ID、模型、渠道、用量、费用、状态、延迟、fallback；筛选与 CSV 导出 |
| 租户 / API Key | 创建账户与额度、限流、启停、密钥轮换；新密钥只展示一次 |
| Playground | 通过真实网关试用流式和非流式聊天，观察返回与用量 |
| 商城 | 当前为空商品页，不展示演示商品 |
| 订单管理 | 查看订单；后端保留 Redis 防超卖、幂等下单、支付状态演示、超时关单与库存补偿 |
| 批量券码 | JUC 线程池、2000 条分片事务、数据库 outbox 异步同步 Redis |

后台全部连接实际 API，没有填充假统计值。费用按配置单价和实际 usage 计算，
未取得 usage 的中断/恢复记录采用预扣量估算。每条账单保存价格快照，调价不影响历史。
参考设计及出处见 [开源参考](docs/open-source-references.md)。

## 本地启动并打开后台

需要 Docker Desktop / Docker Engine、Docker Compose 和 Python 3.10+。
本机不必安装 Go、Java、Maven 或 Node，服务在多阶段 Dockerfile 内构建。

Windows PowerShell：

```powershell
.\scripts\start.ps1
```

Linux / macOS：

```bash
sh scripts/start.sh
```

脚本生成本地 `.env`（保留已有密钥）、构建九个服务并等待健康检查。
Windows 脚本在就绪后自动打开后台；也可手动访问 **http://localhost:3000**。
首次构建需要下载镜像和依赖，耗时取决于网络。

| 本地演示入口 | 值 |
| --- | --- |
| 管理后台 | `http://localhost:3000` |
| 管理登录 | 首次自行注册用户名和密码，之后使用该账号登录 |
| 租户 API Key | `ag-demo-key` |
| 统一模型 API | `http://localhost:3000/v1` |
| 内置模型别名 | `demo-model` |

演示渠道指向三个本地模拟服务，无需真实模型密钥即可走通请求、费用和统计链路。
默认输入价格 $1 / 百万 token，输出价格 $2 / 百万 token，仅用于演示，不代表供应商报价。
演示 API Key 只用于本地；正式部署初始化会关闭演示身份和模拟模型配置。

首次打开页面会显示“创建管理员账号”。注册只开放一次，成功后关闭公开注册并转到登录页。
管理员账号保存在 MySQL，重启不会重新开放注册；没有预置用户名或密码。
用户名保留注册时输入的大小写，登录时不区分大小写；密码区分大小写。
`ADMIN_TOKEN` 仅供服务间和 CLI 管理接口使用，不再作为网页登录凭据。

## 接入自己的模型

1. 在「上游渠道」新增名称、服务地址和上游 API Key，保存渠道。
2. 点击该渠道的「获取模型」，搜索并勾选所需模型，填写输入/输出价格后导入，一次最多 200 个。
3. 导入会创建同名公开别名与当前渠道路由；已有同名别名会跳过，不覆盖原价格或路由。
4. 在「租户 / API Key」创建账户，保存仅展示一次的密钥。
5. 在「模型体验」选择模型并填入该租户密钥，发送请求，再查看总览与调用日志。

模型列表不包含供应商报价，价格需要自行填写；零价表示本实例按零费用记账，token 配额仍正常计算。
如需自定义别名或为已有模型增加备用渠道，在「模型与别名」里编辑路由。

当前支持 OpenAI-compatible `/v1/models` 与 `/v1/chat/completions` 协议。
渠道地址可填服务根地址或末尾带 `/v1` 的地址，保存时会规范化。
在 Windows/macOS Docker Desktop 中访问宿主机服务，应使用 `http://host.docker.internal:端口`。
获取模型调用上游 `/v1/models`，不发送生成请求；超时或鉴权失败会显示错误，不会伪装成空列表。
Anthropic/Gemini 原生协议需要兼容代理，本项目没有宣称实现原生协议转换。
配置通常在 5 秒内生效，不必重启。API Key 停用或轮换也有最长约 5 秒的缓存窗口。

```powershell
$env:AEGISGATE_DEMO_KEY = "ag-demo-key"
curl.exe -N http://localhost:3000/v1/chat/completions -H ("Authorization: Bearer " + $env:AEGISGATE_DEMO_KEY) -H "Content-Type: application/json" --data-binary "@examples/chat.json"
```

`stream: false` 获取普通 JSON 回复。当前支持文本消息，`max_tokens` 为 1–4096；
请求体上限 128KiB，单 SSE 事件 256KiB，完整请求最长 120 秒。
余额是 token 配额；花费按 USD 分项统计，并非实际扣取银行卡或供应商钱包余额。

## 部署与数据

详细步骤见 [部署说明](docs/deployment.md)。新服务器首次初始化：

```bash
sh scripts/start.sh --production
```

该模式生成随机内部管理令牌、数据库密码、消息队列密码及配置加密密钥。
网页账号由你首次注册；`.env` 的 `ADMIN_TOKEN` 仅用于内部接口和运维脚本。
已有 `.env` 时不会覆盖或自动旋转密钥。
渠道密钥使用 AES-256-GCM 保存，备份数据库时必须同时安全备份 `CONFIG_ENCRYPTION_KEY`。

MySQL、Redis AOF 与 RabbitMQ 使用持久数据卷。Flyway 自动升级结构，普通重启保留数据。
`docker compose down` 停止服务；加 `-v` 会删除数据卷，不属于普通重启步骤。

```powershell
docker compose ps
docker compose logs --tail 100 gateway trade console
docker compose up -d
docker compose down
```

## 验证与压测

执行结果和验收范围记录在 [验证报告](docs/verification.md)。
运行中的完整项目可以用以下命令检查跨服务行为：

```powershell
python -m unittest discover -s tests/integration -v
```

集成检查会创建独立测试别名和账户，发送本地请求，检查定价、历史价格、流式别名、
会话 CSRF、密钥撤销、订单归属及 CSV。结束时删除测试别名并停用账户，保留账单和订单审计记录。
请在演示环境运行。

```powershell
python benchmarks/stream_latency.py --url http://localhost:3000 --requests 20 --concurrency 2
k6 run benchmarks/gateway.js
```

百万行种子和分页对比见 [压测说明](docs/benchmark_report.md)。没有将原方案中的
420ms→18ms、99.95% 等目标数字写成实测成绩。

## 界面字体

英文和数字使用 Inter Variable，中文使用 Noto Sans SC Variable，字体随前端构建本地托管。
字体按 Unicode 分片按需加载，运行时不请求外部字体 CDN。正文和 Ant Design 组件共用同一字体配置。
两套字体使用 OFL-1.1 许可，原文与来源说明保存在 `console-web/public/licenses/fonts/`。
代码、请求 ID 和密钥等字段继续使用系统等宽字体。

## 代码组织

```text
console-web/        React + TypeScript 管理后台与 nginx 代理
gateway-go/         Go 网关、动态渠道目录、定价、SSE 和异步账单
trade-java/         Spring Boot 配置/统计/账户/订单服务
mock-upstream/     可注入状态码、首包延迟和断流的模拟上游
scripts/          启动配置、SQL、Flyway 迁移、Redis Lua
tests/integration/ 跨服务验收
benchmarks/       负载、TTFT 与分页测量
docs/             架构、部署、验证与开源参考
```

一致性边界见 [架构文档](docs/architecture.md)。当前面向单机 Compose 部署；
Redis Cluster、真实支付、组织 RBAC 和供应商发票对账不在当前实现范围。
