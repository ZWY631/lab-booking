# 基于Spring Boot与Vue的实验室设备预约与耗材管理系统设计与实现

本仓库是**最终完成版**。项目已完成验收，可以交付。这里展示的是最终版本，不是约 80% 的中间版本。

系统面向学生、教师和实验室管理员，覆盖设备信息维护、预约申请、时段冲突检测、预约审核、使用登记、耗材出入库、库存预警和统计分析。前后端分离：浏览器用 Vue 3 页面，后端用 Spring Boot 3 提供接口。

## 运行界面

下面几张图来自实际运行中的页面截图，不是示意图。

### 登录

![登录页](docs/screenshots/login.png)

### 预约申请

学生或教师选择设备、日期和时段后提交预约。页面会标出空闲、已占用和不可选的时段。

![预约申请](docs/screenshots/reservation-apply.png)

### 预约审核

实验室管理员审核待审核预约，可以通过或驳回。

![预约审核](docs/screenshots/reservation-audit.png)

### 设备信息维护

管理员维护设备编号、名称、型号、所属实验室、存放位置和状态。

![设备信息维护](docs/screenshots/equipment-manage.png)

### 统计分析

管理员和教师可以查看设备利用率。管理员还可以查看耗材消耗统计。

![统计分析](docs/screenshots/statistics.png)

## 系统架构

浏览器中的 Vue 3 前端负责页面、路由和菜单显示。请求经 HTTP/JSON 进入 Spring Boot 3 后端，由接口层、认证与权限拦截、业务层和数据访问层处理，再访问数据库。

架构图按设计中的 MySQL 8 绘制。本次实际运行的数据库是 MariaDB 11.8.9，没有在 MySQL 8.0 上实测。

![系统架构图](thesis/figures/fig4-1-系统架构图.png)

## 角色与用例

三类角色是学生、教师和实验室管理员。学生和教师可以提交、查看和取消本人预约，并查看本人使用记录。教师和管理员可以查看统计。设备维护、审核、使用登记、耗材出入库、库存预警和用户管理由实验室管理员完成。紫色连线表示实验室管理员同时具有公共用例和统计用例的权限。

![用例图](thesis/figures/fig3-1-用例图.png)

## 功能模块

系统分为系统管理、设备管理、预约管理、使用登记、耗材管理和统计分析六个模块。

![功能模块图](thesis/figures/fig4-2-功能模块图.png)

## 权限

用户属于学生、教师或实验室管理员中的一个角色。角色拥有功能权限，数据权限区分本人数据和全部数据。前端菜单只控制显示，接口权限以后端校验为准。

![权限模型图](thesis/figures/fig4-3-权限模型图.png)

## 预约流程

提交预约时会检查角色、时间规则、设备是否可预约，以及同一设备上是否已有占用时段。冲突检测在事务中锁定该设备的记录。首尾相接不算冲突。

![预约申请与冲突检测流程图](thesis/figures/fig3-3-预约申请与冲突检测流程图.png)

预约从待审核开始，之后可以变为已通过、已驳回或已取消。已通过的预约在登记开始使用后进入使用中，结束使用后为已完成；超过开始时间仍未登记开始，可以记为爽约。

![预约状态流转图](thesis/figures/fig3-2-预约状态流转图.png)

## 耗材出库

耗材出库的流程见下图。库存不能为负，出库不能超过当前库存。出入库流水不能直接改删，录错时通过冲销处理。

![耗材出库流程图](thesis/figures/fig3-4-耗材出库流程图.png)

## 数据库

E-R 图包含院系、实验室、用户、角色与权限、设备、预约、使用记录、耗材、出入库流水和库存预警等实体。

![E-R 图](thesis/figures/fig5-1-ER图-横版.png)

建库脚本在 `database/schema.sql`，演示数据在 `database/demo_data.sql`。`schema.sql` 会先删除再创建 `lab_booking`，重复执行会清空该库。

## 技术栈

| 部分 | 内容 |
| --- | --- |
| 后端 | Spring Boot 3.3.6，Java 17 |
| 前端 | Vue 3、Vite、Vue Router、Pinia、Element Plus、Axios |
| 数据库 | 设计目标为 MySQL 8；本次实际使用 MariaDB 11.8.9 |
| 结构 | B/S，前后端分离 |

## 目录

| 目录 | 内容 |
| --- | --- |
| `requirements/` | 需求分析与总体设计 |
| `database/` | 数据库脚本、E-R 图与说明 |
| `backend/` | Spring Boot 后端 |
| `frontend/` | Vue 前端 |
| `tests/` | 测试用例与执行记录 |
| `thesis/` | 毕业论文及配套文档 |
| `docs/` | 选题、环境说明和运行界面截图 |
| `acceptance/` | 验收记录 |

## 本地运行

更完整的步骤见 [部署说明](thesis/部署说明.md)、[后端说明](backend/README.md) 和 [前端说明](frontend/README.md)。

数据库连接使用环境变量 `LAB_DB_HOST`、`LAB_DB_PORT`、`LAB_DB_NAME`、`LAB_DB_USER` 和 `LAB_DB_PASSWORD`。密码不要写进仓库。

后端：

```bash
cd backend
./scripts/start.sh
```

启动后监听 8080，接口基础路径为 `/api`。

前端：

```bash
cd frontend
npm install
npm run dev -- --port 5174 --strictPort
```

开发服务把 `/api` 代理到 `http://localhost:8080`。本次实际使用的开发端口是 5174。

## 测试与验收

正式测试记录为 60 项全部通过，见 [执行记录](tests/执行记录.md)。验收记录的结论是可以交付，见 [验收记录](acceptance/验收记录.md)。

## 未包含的内容

以下文件没有放入本仓库：

- `.db-credentials`：本地数据库凭据
- `frontend/node_modules/`：前端依赖，可重新安装
- `backend/target/`：后端编译产物，可重新编译
- `frontend/dist/`：前端打包产物，可重新构建

数据库密码不写入本仓库。
