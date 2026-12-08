# 开源项目参考与采用范围

调研日期：2026-11-03。参考公开仓库和维护方文档的产品设计与接口组织，自行实现，
没有复制这些项目的后端代码、前端组件或视觉资源。

| 来源 | 已观察到的设计 | AegisGate 对应设计 |
| --- | --- | --- |
| [New API](https://github.com/QuantumNous/new-api/blob/main/README.md#capabilities) | 模型映射、渠道权重与优先级、配额、用量日志、渠道和模型管理控制台 | 将上游渠道、对外模型别名、定价和消费记录分开管理，保留现有网关与交易服务 |
| [LiteLLM 模型管理](https://docs.litellm.ai/docs/proxy/model_management) | 对外模型名与供应商模型分离；管理界面编辑输入/输出单价、连接参数；数据库配置无需重启 | 后台维护别名、实际模型及路由，管理页面可以修改模型与价格，密钥查询仅返回设置状态 |
| [LiteLLM 定价](https://docs.litellm.ai/docs/proxy/model_cost_map) | 按输入和输出 token 各自单价计费，汇总实际调用成本 | 页面使用“每百万 token”作为单价单位，账单记录有效价格与币种，汇总时不把不同币种直接相加 |
| [Portkey Gateway](https://github.com/Portkey-AI/gateway/blob/main/README.md) | 权重负载均衡、重试与 fallback、可观察的请求日志 | 复用当前加权调度和熔断，展示渠道运行状态、请求用量及切换标记 |
| [Portkey 路由示例](https://github.com/Portkey-AI/gateway/blob/main/cookbook/getting-started/resilient-loadbalancing-with-failure-mitigating-fallbacks.md) | 用 trace ID 关联路由行为和包含模型、token、成本的调用日志 | 以 requestId 串联调用记录、上游、用量与最终花费 |

## 本轮产品范围

本轮将这些模式用于实际可操作的管理后台：花费总览、趋势与模型分布、消费流水、
模型别名和独立输入/输出定价、渠道配置和状态、租户/API Key 管理、流式调用体验。
新功能必须连接真实的本地后端数据；空数据库展示空状态，不填充伪造的统计数。

费用统计来自配置价格和上游 usage；没有拿到 usage 的恢复计费需要明确显示估算状态。
供应商实际发票仍可能存在缓存 token、特殊计费单位或折扣差异，这轮不伪装为供应商账单对账。
默认 mock 用来让没有模型密钥的安装也能演示完整流程；真实模型连接由管理员明确配置。

本轮不实现上述项目的全部协议或商业功能，例如 Anthropic/Gemini 原生协议转换、
图像音视频任务、语义缓存、插件商城、OIDC、团队 RBAC 或真实支付。
这不是这些功能的预留实现，也不在界面放置不可用的占位入口。

## 来源许可记录

- New API 的 [LICENSE](https://github.com/QuantumNous/new-api/blob/main/LICENSE) 为 AGPLv3；
  项目 [README 许可段](https://github.com/QuantumNous/new-api/blob/main/README.md#-license)
  还说明了适用于修改版本的额外署名条款。
- LiteLLM 的 [LICENSE](https://github.com/BerriAI/litellm/blob/main/LICENSE) 将普通核心代码列为 MIT，
  `enterprise/` 目录采用其独立许可。
- Portkey Gateway 的 [LICENSE](https://github.com/Portkey-AI/gateway/blob/main/LICENSE) 为 MIT。

以上只是本次查看到的来源许可记录；本项目当前仅借鉴产品模式，没有导入这些项目的源码依赖。
