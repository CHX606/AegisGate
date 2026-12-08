# 架构与一致性边界

## 管理与动态配置

React 后台与 nginx 提供统一入口，Java 管理会话、CSRF、模型、渠道、租户和统计。
首次注册只创建一个管理员，MySQL 单行约束保证并发请求不能创建第二个管理员。
后续通过用户名和密码登录，账号在重启后保留。密码使用 Spring Security Crypto 的
[BCryptPasswordEncoder](https://docs.spring.io/spring-security/reference/6.5/features/authentication/password-storage.html)
保存单向哈希，工作因子为 12；不保存或返回明文密码。浏览器使用会话 cookie 和 CSRF，
`ADMIN_TOKEN` 仅用于服务间调用和 CLI，不再用于网页登录。
Go 每 5 秒读取数据库中启用的模型与路由，替换上游请求中的实际模型名，并在返回中保留公开别名。
管理页面查询不到上游密钥明文；Java 使用 AES-256-GCM 加密，Go 用部署密钥解密后仅发给配置的上游。
模型输入与输出价格分别以 USD / 百万 token 保存，请求开始时快照定价，历史费用不随调价改变。
支持流式和非流式 OpenAI-compatible 聊天；请求日志覆盖成功、失败、中断和恢复结算。

## 请求与账单

```mermaid
flowchart LR
    Client[客户端] --> Gateway[Go / Gin]
    Gateway --> Auth[租户鉴权缓存 / Bloom]
    Auth --> MySQL[(MySQL)]
    Gateway --> Redis[(Redis Lua / 预扣)]
    Gateway --> Breaker[加权节点 / 熔断冷却]
    Breaker --> P[Mock Primary]
    Breaker --> B[Mock Backup]
    Breaker --> F[Mock Fallback]
    Gateway --> Settle[Lua 结算 + Stream Outbox]
    Settle --> Redis
    Redis --> Publisher[Go 发布器]
    Publisher --> Rabbit[(RabbitMQ)]
    Rabbit --> Trade[Java 幂等计费事务]
    Trade --> MySQL
```

API Key 以 SHA-256 哈希索引 MySQL。启动时加载合法哈希到 Bloom；Bloom 的肯定结果
仍需要缓存或数据库确认，不能替代鉴权。负缓存缩短不存在 key 的重复查询，TTL 抖动
分散过期时间；同 key 的回源合并降低击穿。热门活动另外使用 Redisson 分布式锁与双重检查。

管理员修改租户限流额度时，先提交 MySQL，再删除 Redis 租户元数据缓存。
该路径不向 Redis 重写余额。删除缓存失败会明确报错；数据库写入已提交的事实不会被隐藏。
Cache-Aside 的旧读回填竞态仍有 TTL 窗口，不宣称全局强一致缓存。

限流脚本使用 ZSET 滑动窗口和唯一请求 ID；单次 Redis Lua 中完成过期记录移除、
窗口计数检查、余额检查与预扣。返回码区分限流和余额不足。不同请求不能用相同毫秒
时间戳充当 ZSET 唯一 member，否则会少算同一毫秒的并发请求。

流式代理保留一次请求的有效载荷，在尚未向下游发送内容前尝试备用节点。
收到 429、5xx 或首包超时会隔离节点；后续流中断不会回放原请求。
实现需要读取 SSE usage，因此属于有界缓冲的流式转发，不是 socket 零拷贝。

预扣按原始 JSON 的 UTF-8 字节数 + 64 估计输入量并加上 max_tokens。有效上游 usage 是最终实际耗用；
若实际数超出预扣，记录超额并追加扣减，余额可能为负，后续请求将因余额不足被拒绝。
缺少 usage 的已开始响应，以及进程崩溃留下的过期预扣，采用全预扣计费的保守策略。
整条流最长 120 秒，超过 150 秒仍未结算的预扣进入恢复结算，并使用 `recovery-unknown`
标识未知上游。这避免无条件退款造成已消费额度被返还，但可能高估消费；真实计费必须增加供应商对账。
金额为 `(输入 token × 输入单价 + 输出 token × 输出单价) / 1000000`，保留 6 位小数。
这是管理员配置价格下的 USD 费用估算，并非供应商最终发票或真实支付扣款。

Redis 结算与 Stream outbox 写入在同一次 Lua 执行，避免余额已结算但消息还未入队。
发布器等待 RabbitMQ publisher confirm 后才确认 Stream 消息。RabbitMQ 确认丢失
可能引起重发，Java 以唯一 request_id 和同一数据库事务中的账户扣减处理重复。
这里提供的是 at-least-once 交付加幂等处理，不是跨 Redis / RabbitMQ / MySQL 的分布式事务。
消费失败会做有限重试，最终进入 `billing.dead.queue` 保留待处理消息；该队列需要排查原因并重放，
当前没有自动重放管理接口。协议依据：[RabbitMQ confirms 与 consumer acknowledgements](https://www.rabbitmq.com/docs/confirms)。

## 订单与关单

```mermaid
stateDiagram-v2
    [*] --> UNPAID: Lua预扣 + MySQL订单事务
    UNPAID --> PAID: 所属用户支付状态CAS
    UNPAID --> CLOSED: 延迟消息 / 到期CAS
    PAID --> [*]
    CLOSED --> [*]: 幂等返库存
```

Redis 负责快速拒绝无库存或重复用户；MySQL 的库存条件更新和
`UNIQUE(user_id, voucher_id)` 是最终防线。Redis 预扣与 MySQL 提交不在同一事务，
使用待确认预扣记录、用户活动互斥与定时补偿来回收没有对应订单的预扣。
MySQL 库存不能因为绕开 Redis 或 Redis 数据滞后而变成负数。

订单与延迟事件在同一 MySQL 事务内写入。outbox 发布成功后标记事件完成；发布后进程
崩溃可能重复投递，关单的状态和版本 CAS 保证只执行一次状态转换。
延迟队列设置 TTL 和 DLX，再交给关单消费者。Redis 库存归还通过持久化补偿事件重试，
Lua 中保存幂等标记，防止重试多次增加库存。

RabbitMQ TTL 不是精确定时器。消息过期、死信转发、消费者重试都可能使实际关单晚于
15 分钟。支付和关单同时发生时只有一个 CAS 成功，状态已经 PAID 的订单不得被关单。
数据库到期扫描另作关单补偿，避免仅依赖延迟消息。基础队列与单节点 Compose 不构成
高可用集群，也不能承诺所有故障场景下的无损转发。

## 批量券码与分页

批处理使用有界 JUC 线程池、CallerRunsPolicy、CountDownLatch；每片 2000 条，
各自打开 MyBatis BATCH 会话并提交。任务失败仍要释放 latch 并向调用者报告错误，
不能吞掉子线程异常。分片事务降低长事务和锁持有时间，但不提供整个批次的原子回滚。
券码与镜像 outbox 同片提交，Redis Hash 异步写入并重试。兑换券码只实现生成与存储，
没有兑换履约接口。

账单查询固定租户条件，并按自增 id 倒序。下一页传上一页最后一个 ID，使用 `id < cursor`，
不依赖客户端时间戳。覆盖索引列为：

```sql
(tenant_id, id DESC, consume_tokens, model_name, cost_amount)
```

游标接口只选这些列，避免因为额外选择字段破坏覆盖查询。对比接口故意使用 `SELECT *`
和 OFFSET，展示深分页扫描成本。是否选择覆盖索引仍要看真实数据分布和 EXPLAIN；
不能仅凭索引定义声称优化器一定 `Using index` 或耗时小于 18ms。

## 部署边界

- Redis 为单节点；跨租户 Stream 与预扣键的 Lua 操作不能直接迁移到 Redis Cluster。
- Redis AOF 和 MySQL 数据卷都必须保留。Redis 丢失后不能在未对账时直接用可能滞后的
  MySQL 余额重新开放流量。
- MySQL `frozen_balance` 保留结构字段；实时预扣状态由 Redis 管理，账户接口的 MySQL
  余额是异步持久账本视图，不是实时可用额度。
- 管理后台支持管理员创建租户与密钥轮换；没有公开账户注册或真实支付。
- Java Snowflake worker ID 需要实例间唯一；不能以相同 ID 启动多个发号实例。
- Compose 依赖健康状态控制启动顺序，不能代替运行时重连和故障恢复。
  [Docker Compose 启动顺序说明](https://docs.docker.com/compose/how-tos/startup-order/)。
