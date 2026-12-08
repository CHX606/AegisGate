# 压测方法与结果记录

大规模压测当前状态：**未执行**。已执行 20 请求、并发 2 的本地流式烟测，全部完成，
实际数值记录在 [验证报告](verification.md)；该小样本不代表压测目标已达成。
本文提供完整压测的运行方法，不包含捏造的实测值。
原始需求提到的 420ms→18ms、Lua <5ms、fallback <10ms、99.95% 是待验证目标，
不是此实现已经取得的指标。

## 环境记录

正式测量时，把以下内容和原始结果一并保存：

| 项目 | 当前记录 |
| --- | --- |
| Git commit | 待初始化仓库并记录 |
| CPU / 内存 / OS | 待测机器记录 |
| Docker / Compose 版本 | 待测机器记录 |
| 容器 CPU / 内存限制 | Compose 当前没有固定资源限额 |
| MySQL 数据量 / 每租户分布 | 种子脚本为租户 1 写入 1,000,000 条合成账单 |
| 负载并发 / 时长 | 脚本参数写入结果文件 |
| 上游模式 | 本地模拟上游；不可外推为真实模型延迟 |
| 冷缓存 / 热缓存 | 分开记录，不能混合比较 |

## 流式请求

从仓库根目录执行：

```powershell
python benchmarks/stream_latency.py --requests 100 --concurrency 5 --output benchmarks/results/stream.json
k6 run benchmarks/gateway.js
```

Python 不需要安装第三方包。`API_KEY` 可通过环境变量覆盖；默认演示 key。
Python 报告包括首个非空 `delta.content` 的 TTFT、整条流耗时、HTTP 状态、失败原因、
上游名称与 fallback 标记。采样分位数使用有序样本索引，样本量很小时只作调试观察。

k6 在收到整个响应后判断 HTTP 200 与 `[DONE]`；报告全请求延迟和完成率。
`http_req_waiting` 可能仅是响应头时间，不能当生成 TTFT。设置方式：

```powershell
$env:VUS = '10'
$env:DURATION = '60s'
$env:PAUSE_SECONDS = '0.2'
$env:RESULT_FILE = 'benchmarks/results/gateway.json'
k6 run benchmarks/gateway.js
```

脚本阈值 `stream_success > 99%`、请求 p95 < 5s 是用户可调整的失败条件。
**阈值定义不等于已达到阈值**。单租户默认上限 100 次 / 秒，超限 429 应单独分析，
不能把故意触发的限流和上游可靠性混为一个可用性指标。测试同样消耗演示账户余额。

## 故障切换与 TTFT

先取正常基线，再对 8091 的主节点设置 `{"status":429}` 或 `{"status":503}`，
重复相同负载并查看响应 `X-Fallback-Triggered`、节点状态与 mock 请求计数。
首包超时使用 `{"status":200,"firstByteDelayMs":4000}`，网关默认阈值为 3000ms。
重置使用 `/admin/reset` 和空 JSON 对象，并等待冷却结束后再做下一组对照。

主节点失败后的总请求耗时包含触发失败本身的等待时间。例如 3s TTFT 超时后的 fallback，
不可能让整条请求在 10ms 内完成。若要测“决策到开始备用请求 <10ms”，需要额外的
同一请求 trace 时间点；现有 HTTP 基准不能直接证明该指标。

中途断流用 `disconnectAfterChunks: 2`。该场景应该留下未完成的流而不回放另一节点。
全节点故障、用户取消、RabbitMQ 暂停、Redis 重启属于独立的恢复实验，当前未执行。

## 百万账单与分页

```powershell
Get-Content -Raw scripts/seed_billing.sql | docker compose exec -T mysql sh -c 'MYSQL_PWD="$MYSQL_PASSWORD" mysql -u"$MYSQL_USER" "$MYSQL_DATABASE"'
Get-Content -Raw scripts/explain_billing.sql | docker compose exec -T mysql sh -c 'MYSQL_PWD="$MYSQL_PASSWORD" mysql -u"$MYSQL_USER" "$MYSQL_DATABASE"'
python benchmarks/pagination.py --offset 500000 --limit 20 --rounds 20
```

种子数据的 request_id 使用固定 benchmark 前缀，重复执行不会重复灌入同一批。
这些是合成查询数据，不代表实际消费，也不会修改租户余额；不要用混有种子数据的账本做资金对账。

分页脚本先取 offset 前一行的 ID 作为游标，让两个查询返回同一页，然后交替请求顺序。
正式样本前有一组预热，全部样本保留在 JSON 中。记录的是包含鉴权、SQL、序列化的 HTTP 往返；
SQL 本身耗时要从 `EXPLAIN ANALYZE` 另行记录。为了保持页边界相同，应停止新增账单。

## 待填写结果

| 实验 | 样本量 | p50 | p95 | p99 / 成功率 | 状态 |
| --- | --- | --- | --- | --- | --- |
| 正常 SSE TTFT | — | — | — | — | 未执行 |
| 正常 SSE 完成耗时 | — | — | — | — | 未执行 |
| 429 / 503 fallback | — | — | — | — | 未执行 |
| 首包超时切换 | — | — | — | — | 未执行 |
| Lua 原子限流预扣 | — | — | — | — | 尚无独立延迟采样 |
| OFFSET 500000 | — | — | — | — | 未执行 |
| 对应游标页 | — | — | — | — | 未执行 |

短时本地压测不能证明长期 99.95% 可用性。报告需要明确观测窗口、失败定义、请求总数和
故障场景，再讨论能支持的结论；不能把一次小样本全成功包装成生产 SLA。
