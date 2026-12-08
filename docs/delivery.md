# 当前交付说明

项目已从首轮服务代码扩展为带管理后台的完整本地应用。产品入口与操作步骤见根目录
[README](../README.md)，部署过程见 [deployment.md](deployment.md)，实际验证记录见
[verification.md](verification.md)。

## 当前范围

- React 管理后台：会话登录、总览、费用趋势、模型别名、渠道、请求日志、API Key、订单、Playground。
- Go：动态数据库路由、模型映射、流式/非流式代理、限流预扣、输入/输出独立定价、故障恢复与账单 outbox。
- Java：配置与统计 API、密钥加密、账单幂等事务、券订单、批量券码、数据库 outbox 与自动迁移。
- 部署：九服务 Compose、独立密钥初始化、持久卷、健康检查、统一前端/API入口。
- 验证：各语言检查及单测、真实 Compose 集成用例；性能脚本与未执行项目单独记录。

没有加入不可用的占位入口。原生 Anthropic/Gemini 协议、组织 RBAC、真实支付和供应商发票对账
不在当前范围。当前没有对外部署，也没有创建远端 GitHub 仓库。

## 本地开发检查

Go 1.25+，竞态检查需要 CGO 工具链：

```powershell
cd gateway-go
gofmt -w .
go vet ./...
go test -race ./...
go build -mod=readonly ./...
```

Java 21 / Maven：

```powershell
cd trade-java
mvn -s maven-settings.xml spotless:check verify
```

Node 22.12+：

```powershell
cd console-web
npm ci
npm run lint
npm run typecheck
npm test
npm run build
```

启动完整 Compose 后，在项目根目录执行：

```powershell
python -m unittest discover -s tests/integration -v
```

这些命令是可复现入口，是否已通过以验证报告中的实际执行记录为准。
