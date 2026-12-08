# 部署与维护

## 首次部署

准备 Linux x86-64 服务器、Docker Engine、Docker Compose、Python 3.10+，并保证可以
访问镜像和依赖仓库。将源码复制到服务器，不要把 `.env`、`.tools`、缓存和数据卷打包为公开源码。

```bash
sh scripts/start.sh --production
```

`--production` 仅用于没有 `.env` 的新部署，生成独立随机凭据并设置 `DEMO_MODE=false`。
数据库第一次迁移会禁用公开演示租户、模拟渠道和模型。首次在网页自行注册管理员用户名和密码，
随后登录并创建自己的渠道、模型和租户。首次注册建议在开放公网之前，通过服务器本机或 SSH 隧道完成。
注册成功后公开注册自动关闭；重启保留管理员账号，不提供默认用户名或密码。
重启时直接执行 `sh scripts/start.sh`，保留现有配置。

迁移只执行一次，不覆盖管理员后续修改。如果从演示环境升级为正式环境，需要先停用演示账户
和渠道、轮换管理凭据并确认使用自己的模型配置；更改 DEMO_MODE 不会重置已有库。

## 对外入口

控制台 nginx 代理 `/api` 和 `/v1`，所有客户端只需一个入口。数据库和 Redis 不映射宿主端口，
Java/Go 调试端口和 mock 管理端口仅绑定 localhost。
正式部署由 HTTPS 反向代理转发控制台端口；流式路径需要关闭代理缓冲并允许 120 秒以上读取超时。
已有 nginx 可参考：

```nginx
location / {
    proxy_pass http://127.0.0.1:3000;
    proxy_set_header Host $host;
    proxy_set_header X-Forwarded-Proto $scheme;
    proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
    proxy_http_version 1.1;
    proxy_buffering off;
    proxy_read_timeout 150s;
}
```

在 `.env` 设置 `APP_BIND=127.0.0.1` 可仅允许本机反向代理访问。生产初始化设置
`SESSION_COOKIE_SECURE=true`，管理登录需要 HTTPS；本地演示默认 false。
项目没有替你申请域名或证书，也没有向外部服务器部署。临时通过受信网络或 SSH 隧道使用
HTTP 时需显式设 false，正式 HTTPS 入口恢复 true。

本轮已验证全新数据卷下的生产初始化、演示身份禁用、Secure cookie 和真实模型调用计费链路，
详见 [验证报告](verification.md)。可在本地复现独立部署验收：

```bash
python3 tests/deployment/verify_fresh_install.py
```

此脚本要求主项目镜像已构建，创建独立测试项目并在结束后清理其新数据卷，不修改主项目数据。

## 持久化与升级

保留 MySQL、Redis、RabbitMQ 数据卷和 `.env`。配置加密密钥丢失后，上游密钥无法解密；
应恢复原密钥或重新录入所有渠道密钥，不能直接更换随机加密密钥继续使用旧密文。
升级时备份数据，更新源码并执行：

```bash
docker compose up -d --build --wait --wait-timeout 240
```

Flyway 使用版本迁移升级结构。不要修改已执行的迁移文件；后续结构变化增加新版本。
`scripts/init_db.sql` 仅用于空数据卷初次建表，已有数据卷由 Flyway 升级。

MySQL 备份示例（Linux shell）：

```bash
mkdir -p backups
docker compose exec -T mysql sh -c 'MYSQL_PWD="$MYSQL_PASSWORD" mysqldump -u"$MYSQL_USER" --single-transaction --no-tablespaces "$MYSQL_DATABASE"' > backups/aegisgate.sql
```

Redis 包含实时余额、预扣和未发送账单。需要一致性恢复时，应先停入口流量，等待账单与 outbox 排空，
再同时备份持久层。不能在 Redis 全量丢失后直接采用可能落后的 MySQL 余额开放流量。
恢复涉及目标数据覆盖，需根据目标库和备份制定，不提供自动覆盖数据的一键脚本。

## 管理行为

- 页面使用用户名/密码登录，保留 HttpOnly 会话 cookie 和 CSRF Token；CLI 支持 `X-Admin-Token`。
- `ADMIN_TOKEN` 是内部接口凭据，不是网页登录密码；请同其他部署秘密一起保管。
- 密码仅保存 BCrypt 哈希，账号存于 MySQL；V3 迁移不会预置或替换管理员。
- 查询不返回上游 API Key，留空更新表示保留，清除需要显式操作。
- 租户密钥只在创建/轮换时返回，撤销生效有最长约 5 秒的短缓存窗口。
- 修改单价只影响新请求，进入网关时的价格快照用于结算和恢复。
- `pay` 仅演示订单状态迁移，不代表真实支付，不自动充值 token。

## 故障排查

```bash
docker compose ps
docker compose logs --tail 100 trade gateway console
```

按调用日志中的 requestId、错误码和渠道定位问题，不要把密钥、请求正文或 cookie 发到公开 issue。
`billing.dead.queue` 和 `order.failed.queue` 保留重试耗尽的事件，需要排查原因后处理。
修改 `ORDER_TTL_MS` 会改变 RabbitMQ 队列参数，已有队列需要专门迁移，不能为此删除业务数据。
