# 实验室设备预约与耗材管理系统 — 前端

课题：基于Spring Boot与Vue的实验室设备预约与耗材管理系统设计与实现
技术栈：Vue 3 + Vite + Vue Router + Pinia + Element Plus + Axios

## 安装、运行、构建

```bash
cd /workspace/lab-booking/frontend
npm install
npm run dev       # 开发服务器，地址 http://localhost:5174（当前实际运行的开发服务使用 --port 5174 启动）
npm run build     # 生产构建，输出到 dist/
npm run preview   # 预览构建结果
```

开发服务器把 `/api` 代理到后端（`backend/接口说明.md` 1.1 约定基础路径为 `/api`）。后端地址默认 `http://localhost:8080`，可用 `.env.development` 中的 `VITE_DEV_PROXY_TARGET` 修改（见 `.env.example`）。生产部署时需要由 Web 服务器把 `/api` 反向代理到后端。

## 演示账号（仅供参考，未写入代码）

| 账号 | 角色 |
| --- | --- |
| admin01、admin02 | 实验室管理员 |
| T2026001 | 教师 |
| S2026001、S2026002 | 学生 |

演示密码统一为 `Lab@2026`（登录密码，不是数据库密码）。

## 页面与路由（按角色）

路由守卫（`src/router/index.js`）：未登录访问业务页面跳转登录页；已登录但角色没有该路由所需权限时进入 `/403`。菜单（`src/router/menus.js`）按同一权限表过滤。权限表在 `src/constants/permissions.js`，对应 `requirements/04-系统总体设计.md` 第 3.2 节角色-功能矩阵。前端权限只控制显示，安全校验以后端为准。

| 路由 | 页面 | 学生 | 教师 | 实验室管理员 | 权限 |
| --- | --- | --- | --- | --- | --- |
| /login | 登录 | ✓ | ✓ | ✓ | 无需登录 |
| /equipment | 设备查询 | ✓ | ✓ | ✓ | equipment:view |
| /equipment/:id | 设备详情与某日占用时段（30 分钟格子） | ✓ | ✓ | ✓（额外显示申请人、用途） | equipment:view |
| /reservations/apply | 预约申请与时段选择 | ✓ | ✓ | ✗ | reservation:apply |
| /reservations/mine | 我的预约与取消 | ✓ | ✓ | ✗ | reservation:view_own |
| /usage/mine | 我的使用记录 | ✓ | ✓ | ✗ | usage:view_own |
| /consumables | 耗材目录与当前库存（只读） | ✓ | ✓ | ✓ | consumable:view |
| /stock/my-receipts | 我的领用记录 | ✓ | ✓ | ✗ | stock:txn_view_own |
| /stats | 统计分析（设备利用率、耗材消耗） | ✗ | ✓（只读） | ✓ | stats:view |
| /password | 修改本人密码 | ✓ | ✓ | ✓ | 已登录 |
| /admin/equipment | 设备信息维护（新增、修改、变更状态、删除） | ✗ | ✗ | ✓ | equipment:manage |
| /admin/reservations | 全部预约与管理员取消（须填原因） | ✗ | ✗ | ✓ | reservation:view_all |
| /admin/audit | 预约审核（通过、驳回） | ✗ | ✗ | ✓ | reservation:audit |
| /admin/usage | 使用登记（开始使用、结束使用、爽约）与使用记录查询 | ✗ | ✗ | ✓ | usage:register |
| /admin/consumables | 耗材信息维护、设置预警阈值、启用/停用、删除 | ✗ | ✗ | ✓ | consumable:manage |
| /admin/stock-in | 耗材入库 | ✗ | ✗ | ✓ | stock:in |
| /admin/stock-out | 耗材出库 | ✗ | ✗ | ✓ | stock:out |
| /admin/transactions | 出入库流水与冲销 | ✗ | ✗ | ✓ | stock:txn_view_all |
| /admin/alerts | 库存预警（当前预警、预警历史） | ✗ | ✗ | ✓ | stock:alert |
| /admin/users | 用户管理 | ✗ | ✗ | ✓ | user:manage |
| /403 | 无权访问 | | | | |

登录后首页：学生、教师 → `/equipment`；管理员 → `/admin/reservations`。

## 预约时间规则（前端即时校验，最终以后端为准）

- 开始、结束时刻为整点或半点（30 分钟粒度），可在格子上点选，也可用下拉框选择。
- 单次 30 分钟至 4 小时；每天 08:00–22:00，不跨天。
- 当天尚未开始的时段可以预约，只要开始时刻晚于当前时刻；日期选择器不禁用今天。
- 最晚可预约未来 14 天内（含第 14 天）的时段。
- 参数在 `src/constants/bookingRules.js`。

## 接口对接位置

接口按 `backend/接口说明.md`（V0.2）对接，全部集中在 `src/api/`：

| 文件 | 内容 |
| --- | --- |
| http.js | Axios 实例，基础路径 `/api`；请求头 `Authorization: Bearer <token>`；解析统一响应 `{ code, message, data }`，成功返回 `data`，失败抛出 ApiError；收到 401 时清除会话并回到登录页 |
| errors.js | `extractBackendMessage()` 取后端 `message`（参数校验失败时附带 `data.errors` 明细） |
| auth.js / equipment.js / reservation.js / usage.js / consumable.js / stock.js / stats.js / user.js | 各模块接口函数，注释标明对应的接口说明章节 |

错误显示：页面在 `catch` 中调用 `showError(err)`（`src/utils/feedback.js`），以消息提示和页面顶部提示条显示后端返回的 `message`，预约冲突、库存不足、越权等失败都走这一处。

登录会话保存在 sessionStorage（`src/stores/session.js`）。

## 目录结构

```
frontend/
  index.html
  vite.config.js
  package.json
  src/
    main.js, App.vue
    api/          接口层
    components/   OccupancyGrid（30 分钟时段格子）、ReservationDetail、StatusTag、Pager、LoadErrorEmpty
    constants/    roles.js、permissions.js、status.js、bookingRules.js
    layouts/      MainLayout.vue（侧边菜单 + 顶栏，三类角色共用，菜单按角色过滤）
    router/       index.js（路由与守卫）、menus.js
    stores/       auth.js、session.js
    utils/        time.js、feedback.js
    views/        Login、Forbidden、NotFound、account/、equipment/、reservation/、usage/、consumable/、stock/、stats/、user/
```
