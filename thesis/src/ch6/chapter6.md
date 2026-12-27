# 第6章 系统详细设计与实现

本章在第4章总体设计和第5章数据库设计的基础上，依据后端和前端的实际代码说明系统的详细设计与实现。内容包括开发环境、设备信息维护、预约申请与时段冲突检测、预约审核、使用登记、耗材入库出库与库存预警、统计、权限管理以及前端页面实现。本章只描述代码中已经存在的实现，不给出系统测试结论。第7章系统测试待正式测试记录形成后再撰写。

## 6.1 开发环境

选题材料给出的开发环境是Windows 10/11、IntelliJ IDEA、MySQL 8.0和Navicat。本次实际实现和运行是在Debian GNU/Linux 13（trixie）上进行的，数据库使用MariaDB 11.8.9，没有在Windows上部署，也没有在MySQL 8.0上运行后端。选题中的Windows和MySQL 8.0仍作为目标环境，不作为本次实际环境。

实际环境如下。操作系统为Debian GNU/Linux 13（trixie）。默认JDK为Eclipse Temurin 17.0.21.1，后端工程的java.version为17。构建工具为Apache Maven 3.9.9。前端使用Node.js v24.24.0和npm 11.21.2。数据库服务端为MariaDB 11.8.9，监听127.0.0.1:3306，库名为lab_booking。后端使用Spring Boot 3.3.6，数据访问使用Spring JDBC，数据库驱动为MariaDB JDBC驱动。前端使用Vue 3.5.48、Vite 8.4.6、Vue Router 4.6.5、Pinia 4.1.1、Element Plus 2.14.10和Axios 1.23.0。

后端监听端口为8080，接口基础路径为/api，时区为Asia/Shanghai。前端开发服务器的配置文件vite.config.js中默认端口是5173；当前实际启动的开发服务使用了命令行参数--port 5174 --strictPort，因此实际访问端口是5174。开发服务器把/api代理到http://localhost:8080。

数据库连接信息不写在源码中。application.yml通过环境变量LAB_DB_HOST、LAB_DB_PORT、LAB_DB_NAME、LAB_DB_USER和LAB_DB_PASSWORD读取连接参数，启动脚本从权限受限的凭据文件读取这些值。本文和配套说明都不记录数据库密码。

## 6.2 设备信息维护

设备信息维护由EquipmentController和EquipmentService实现。已登录用户可以查询设备列表、设备详情和某日占用时段。新增、修改、变更状态和删除仅实验室管理员可以执行，服务方法开头调用authService.requireAdmin。

设备列表支持按关键字、实验室和状态筛选并分页。关键字匹配设备编号、设备名称和型号。学生和教师在未指定状态时，列表只返回状态为AVAILABLE的设备；管理员未指定状态时返回全部状态。设备状态取值为AVAILABLE、MAINTENANCE、DISABLED和SCRAPPED，分别表示可用、维修中、停用和报废。只有AVAILABLE的设备可以被新预约。

新增设备时，设备编号和名称必填，所属实验室必须存在，设备编号不能重复。每日可开放时长dailyOpenHours必须大于0且不超过24。未指定状态时默认为AVAILABLE。修改设备时同样检查实验室是否存在、编号是否与其他设备重复。

变更设备状态时，如果新状态不是AVAILABLE，接口会查出该设备上尚未开始、状态为PENDING或APPROVED的预约，放在返回结果的affectedReservations中，供管理员决定是否另行取消。状态变更本身不会自动取消这些预约。

删除设备前检查该设备是否已有预约或使用记录。如果有，则拒绝删除，并提示改为停用。没有历史记录时才执行删除。

某日占用时段接口返回该设备在指定日期上occupies = 1的预约。学生和教师只能看到开始时间、结束时间和预约状态；管理员还可以看到申请人和用途。接口同时返回开放时间08:00和22:00，供前端绘制30分钟格子。

## 6.3 预约申请与时段冲突检测

预约申请由ReservationController和ReservationService实现。学生和教师可以提交预约，管理员不能提交预约。提交接口为POST /api/reservations，提交前还可以调用POST /api/reservations/conflict-check做只读预检。预检不锁定数据，也不保证随后提交一定成功，最终结果以提交时的事务检查为准。

时间规则在ReservationService.validateTimeRules中校验，并与前文确认的规则一致：

- 结束时刻必须晚于开始时刻。
- 开始时刻必须晚于提交时的当前时刻。当天尚未开始的时段可以预约，只要开始时刻晚于当前时刻。
- 开始日期不能晚于当前日期之后第14天，即最晚可预约未来14天内（含第14天）的时段。
- 开始、结束时刻必须为整点或半点，秒为00。
- 单次预约时长为30分钟至4小时。
- 开始和结束必须在同一天，不能跨天。
- 开始时刻不早于08:00，结束时刻不晚于22:00。

冲突只在同一设备的占用预约之间判断。占用状态为PENDING、APPROVED、IN_USE、COMPLETED和NO_SHOW。重叠条件为已有预约的开始时间早于新预约的结束时间，并且新预约的开始时间早于已有预约的结束时间。首尾相接不算冲突。

并发提交时，后端没有调用存储过程sp_submit_reservation，而是在ReservationService.submit中直接执行与第5章相同的事务步骤。submit方法标注了@Transactional。角色检查和时间规则校验在锁定之前完成，此时还没有对预约表做普通查询。随后在同一事务中先锁定设备行，再用FOR UPDATE检查重叠，计数为0时插入状态为PENDING的预约，否则抛出冲突。触发器仍然作为兜底，但不能代替这一事务约定。实际代码与第5章已确认的写法一致。

提交预约的关键代码如下。

```java
@Transactional
public Map<String, Object> submit(LoginUser user, Map<String, Object> body) {
    // 角色检查和时间规则校验在锁定之前完成
    List<Map<String, Object>> eqRows = jdbc.queryForList(
            "SELECT id, status FROM equipment WHERE id = ? FOR UPDATE", equipmentId);
    // 设备不存在，或状态不是 AVAILABLE 时拒绝
    Integer conflict = jdbc.queryForObject("""
            SELECT COUNT(*) FROM reservation
             WHERE equipment_id = ? AND occupies = 1
               AND start_time < ? AND end_time > ?
             FOR UPDATE
            """, Integer.class, equipmentId, Timestamp.valueOf(end), Timestamp.valueOf(start));
    if (conflict != null && conflict > 0) {
        throw new BizException(HttpStatus.CONFLICT, ErrorCodes.RESV_CONFLICT, "该时段已被占用");
    }
    jdbc.update("""
            INSERT INTO reservation (reservation_no, equipment_id, applicant_id, start_time, end_time, purpose, status)
            VALUES (?, ?, ?, ?, ?, ?, 'PENDING')
            """, no, equipmentId, user.getId(), Timestamp.valueOf(start), Timestamp.valueOf(end), purpose);
}
```

如果插入时触发器仍然拒绝，并且错误信息包含“预约冲突”或“已被预约”，后端同样返回“该时段已被占用”。新预约的状态固定为PENDING，等待管理员审核。

学生和教师可以查询本人预约，管理员可以查询全部预约。查询列表和详情时，后端会把已经到达开始时刻但仍为PENDING的预约更新为REJECTED，审核意见写为“逾期未审核”。学生和教师只能查看本人预约的详情和状态变更记录。取消预约时，后端先锁定预约行。只有PENDING或APPROVED可以取消。管理员取消必须填写原因。申请人取消本人已通过的预约时，如果已经到达开始时刻，则不能自行取消。更新使用条件WHERE id = ? AND status = ?，影响行数为0时提示状态已变化。

## 6.4 预约审核

预约审核接口为POST /api/reservations/{id}/audit，只有管理员可以调用。审核动作action只能是APPROVE或REJECT。驳回必须填写原因。

审核时先锁定预约行。如果当前状态不是PENDING，返回状态已变化。通过审核时，如果当前时刻已经不早于预约开始时刻，则不能通过，只能驳回。通过前还会锁定该设备行，并用FOR UPDATE检查同一设备上除本条以外的占用预约是否重叠；如果已被其他预约占用，则不能通过。更新语句带有WHERE id = ? AND status = 'PENDING'，避免并发审核互相覆盖。状态变更记录由数据库触发器写入reservation_status_log。

管理员还可以在全部预约中取消预约，规则见6.3节。

## 6.5 使用登记

使用登记由UsageController和UsageService实现，开始使用、结束使用和登记爽约都只允许管理员操作，并且都在事务中先锁定预约行。

登记开始使用时，预约必须是APPROVED，并且还没有使用记录。当前时刻须不早于预约开始前15分钟，且不晚于开始时刻之后30分钟。实际使用人未指定时默认为申请人，指定时该用户必须存在。实际开始时间未指定时取当前时刻；指定时不能晚于当前时刻，并且须落在开始前15分钟到开始后30分钟之间。使用前状况为NORMAL或ABNORMAL，异常时必须填写状况说明。写入使用记录后，把预约状态从APPROVED条件更新为IN_USE。

登记结束使用时，预约必须是IN_USE。后端锁定对应的使用记录。实际结束时间不能早于实际开始时间，也不能晚于当前时刻。归还时状况为NORMAL、ABNORMAL或DAMAGED，异常或损坏时必须填写状况说明。更新使用记录后，把预约状态从IN_USE条件更新为COMPLETED。

登记爽约时，预约必须是APPROVED，当前时刻必须已经超过开始时刻30分钟，并且该预约不能已有使用记录。满足条件后，把状态条件更新为NO_SHOW，并记录登记人、时间和说明。

使用记录列表对非管理员只返回其本人作为申请人的预约所对应的记录。使用记录没有删除接口。

## 6.6 耗材入库、出库与库存预警

耗材档案由ConsumableController和ConsumableService维护。所有已登录角色可以查看耗材目录和当前库存。新增、修改、启用或停用、删除仅管理员可以执行。新增耗材时当前库存固定写入0，库存只能通过出入库流水变化。预警阈值不能小于0，最多两位小数。耗材编号不能重复。已有出入库流水的耗材不能删除，只能停用。

入库、出库和冲销由StockController和StockService实现，仅管理员可以操作。这三个方法都标注了@Transactional，并在事务中调用数据库存储过程：入库调用sp_stock_in，出库调用sp_stock_out，冲销调用sp_stock_reverse。存储过程内部不提交事务，由后端事务统一提交或回滚。这与第5章“存储过程内部不执行START TRANSACTION和COMMIT，事务由后端业务层控制”的约定一致。

入库和出库前检查耗材处于启用状态。出库必须选择领用人，领用人必须是学生或教师。出库可以关联一个预约，后端只检查该预约是否存在。冲销必须填写原因。冲销流水不能再被冲销，一条原流水不能重复冲销。存储过程抛出的库存不足、停用等错误由后端转换为对应的业务提示。

流水没有修改和删除接口。当前预警列表查询视图v_stock_warning，按缺口排序。预警历史查询stock_alert，该表由触发器维护。学生和教师可以查询本人作为领用人的领用记录。

## 6.7 设备利用率与耗材消耗统计

统计由StatisticsController和StatisticsService实现。设备利用率接口为GET /api/statistics/equipment-utilization，耗材消耗接口为GET /api/statistics/consumable-consumption。两者都要求教师或管理员，学生调用会被拒绝。统计开始日期不能晚于结束日期。

设备利用率按设备计算。可开放时长等于该设备的每日可开放时长乘以统计天数，统计天数包含起止两天。实际使用时长取已完成预约的使用记录，把实际开始、结束时间裁剪到统计日期范围内后求和，再换算为小时。利用率等于实际使用时长除以可开放时长再乘以100，保留两位小数。接口同时给出预约时长和爽约次数。预约时长统计状态为APPROVED、IN_USE、COMPLETED和NO_SHOW的预约，并同样裁剪到统计日期范围。爽约次数统计开始日期落在范围内且状态为NO_SHOW的预约。结果可以按设备编号或利用率排序。

耗材消耗按流水发生日期统计。分组方式groupBy可以是CONSUMABLE、RECEIVER或RECEIVER_ROLE。消耗量等于出库数量减去出库冲销数量。接口同时返回入库数量和当前库存。出库冲销通过reversed_txn_id找到原流水，从而把冲销归到原领用人。

## 6.8 权限管理

登录接口为POST /api/auth/login。后端用BCrypt校验密码。登录成功后，TokenService生成随机令牌，保存在服务端内存中，有效期由lab.auth.token-ttl-seconds配置，默认28800秒，即8小时。后续请求在Authorization头中携带Bearer令牌。除登录外，/api/**都经过AuthInterceptor。拦截器解析令牌后重新读取用户的角色和账号状态。账号停用时，该用户的令牌全部失效。当前用户编号从令牌取得，不使用请求中传入的用户编号。

修改本人密码时，原密码必须正确，新密码长度为6～32位，修改后该用户的全部令牌失效。管理员可以新增用户、修改基本信息、启用或停用用户、重置密码。修改基本信息不改变角色。管理员不能停用自己的账号。停用用户或重置密码后，该用户的令牌全部失效。

角色检查在各服务方法中完成。requireAdmin限制管理员操作，requireApplicant限制学生和教师提交预约、查看本人预约和本人领用记录，requireStats限制教师和管理员查看统计。学生、教师访问他人预约或他人使用记录时返回无权访问他人数据。设备占用时段对非管理员不返回申请人和用途。前端的路由和菜单也按角色过滤，但前端控制只影响显示，权限判断以后端为准。

演示数据中的密码哈希是占位值。后端启动时，DemoPasswordInitializer只把仍以{DEMO}开头的哈希替换为BCrypt哈希，已经修改过的密码不会被覆盖。演示登录口令不写入本章。

## 6.9 前端页面实现

前端是Vue 3单页应用。路由定义在src/router/index.js，菜单定义在src/router/menus.js，角色权限表在src/constants/permissions.js。未登录访问业务页面时跳转到登录页；已登录但角色没有该路由所需权限时进入/403。登录后，学生和教师进入设备查询页，管理员进入全部预约页。登录会话保存在sessionStorage。Axios实例的基础路径为/api，请求时附带Bearer令牌，成功时取出统一响应中的data，失败时显示后端返回的message。收到401时清除会话并回到登录页。

已实现的页面如下。

- 登录页/login，以及修改本人密码页/password。
- 设备查询/equipment和设备详情/equipment/:id。详情页用OccupancyGrid按30分钟一格显示某日占用时段，并注明时段按左闭右开计算、首尾相接不算冲突。管理员在占用列表中可以看到申请人和用途。
- 预约申请/reservations/apply。页面提示的规则与后端一致：整点或半点，单次30分钟至4小时，每天08:00–22:00，不跨天，当天尚未开始的时段可以预约，最多提前14天且含第14天。用户可以选择时段，也可以在格子上点选。页面会调用冲突预检，提交结果以后端为准。
- 我的预约/reservations/mine，以及管理员的全部预约/admin/reservations和预约审核/admin/audit。
- 我的使用记录/usage/mine，以及管理员的使用登记/admin/usage。
- 耗材目录/consumables，以及管理员的耗材信息维护/admin/consumables、入库/admin/stock-in、出库/admin/stock-out、流水与冲销/admin/transactions、库存预警/admin/alerts。
- 我的领用记录/stock/my-receipts。
- 统计分析/stats，分为设备利用率和耗材消耗两个页签。
- 用户管理/admin/users。
- 无权访问页/403和页面不存在页。

项目目录中没有运行界面截图，因此本章用页面说明和代码说明界面，不附截图。

## 6.10 本章小结

本章依据实际代码说明了系统的详细设计与实现。后端按认证、设备、预约、使用登记、耗材、出入库和统计划分，前端按角色提供对应页面。预约时间规则与前文一致：当天尚未开始的时段可以预约，开始时刻必须晚于提交时的当前时刻，最晚可预约未来14天内（含第14天）的时段。提交预约时，后端在同一事务中先锁定设备行，再用FOR UPDATE检查重叠，触发器作为兜底。实际代码采用这一顺序，与第5章的约定一致。入库、出库和冲销在后端事务中调用存储过程。本章没有写入系统测试结论，第7章待正式测试记录形成后再撰写。
