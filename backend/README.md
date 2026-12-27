# 实验室设备预约与耗材管理系统 — 后端

Spring Boot 3 + MariaDB（兼容 MySQL 8 目标环境）。接口说明见同目录 `接口说明.md`。

## 环境

- JDK 17
- Maven 3.9.9
- 数据库：本机 MariaDB 11.8.9，库名 `lab_booking`
- 数据库账号凭据：`/workspace/lab-booking/.db-credentials`（不要把密码写进仓库或文档）

## 启动

```bash
cd /workspace/lab-booking/backend
./scripts/start.sh
```

启动脚本会读取 `.db-credentials`，导出 `LAB_DB_*` 环境变量后执行 `mvn spring-boot:run`。

- 监听端口：**8080**
- 基础路径：`/api`
- 时区：Asia/Shanghai

也可手动导出环境变量后启动：

```bash
export LAB_DB_HOST=...
export LAB_DB_PORT=...
export LAB_DB_NAME=lab_booking
export LAB_DB_USER=...
export LAB_DB_PASSWORD=...
mvn spring-boot:run
```

## 演示账号

演示数据脚本中的密码哈希是 `{DEMO}` 占位符。后端启动时，**仅当**哈希仍以 `{DEMO}` 开头时，会替换为 BCrypt；已改过的不会覆盖。

| 用户名 | 角色 | 演示密码 |
| --- | --- | --- |
| admin01 | 实验室管理员 | Lab@2026 |
| admin02 | 实验室管理员 | Lab@2026 |
| T2026001 | 教师 | Lab@2026 |
| S2026001 | 学生 | Lab@2026 |
| S2026002 | 学生 | Lab@2026 |

登录示例：

```bash
curl -s -X POST http://127.0.0.1:8080/api/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"username":"admin01","password":"Lab@2026"}'
```

后续请求在 Header 中携带：`Authorization: Bearer <token>`。

## 说明

- 不修改 `database/`、`requirements/` 定稿，不访问 `iam_db`。
- 预约提交在同一事务中锁定设备行并用 `FOR UPDATE` 锁定读检查冲突。
- 流水不可改删，录错通过冲销接口处理。
