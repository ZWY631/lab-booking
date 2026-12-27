
# 第5章 数据库设计

数据库设计是本课题数据库方向的重点。本章依据已定稿的数据库设计材料撰写，包括E-R图说明、表结构说明、约束与规则说明和建库脚本schema.sql，围绕预约业务的数据建模、预约冲突约束、库存变更规则以及事务控制与并发处理展开。数据库的目标环境为MySQL 8.0；根据脚本验证记录，建库脚本的实际验证环境是MariaDB 11.8.9，并未在MySQL 8.0上实测。本章涉及验证结果的地方，均指在MariaDB 11.8.9上的执行结果。

## 5.1 概念结构设计

### 5.1.1 实体及其主要属性

根据需求分析确定的数据需求，数据库设计确定了14个实体，分别对应14张表。各实体的含义和主要属性如下。

（1）角色。表示学生、教师和实验室管理员三类角色，主要属性有角色编码（STUDENT、TEACHER、LAB_ADMIN）和角色名称。

（2）权限。表示功能权限，主要属性有权限编码、名称和所属模块。

（3）角色权限。表示角色与权限之间的多对多关系，主要属性为角色和权限。

（4）院系。表示用户和实验室的所属院系，主要属性有院系编码和名称。

（5）用户。表示系统账号，主要属性有登录账号（唯一）、学号或工号、密码哈希、姓名、角色、院系、联系方式和账号状态。

（6）实验室。表示设备所属的实验室，主要属性有实验室编号、名称、位置、院系和状态。

（7）设备。表示可预约的单台设备，主要属性有设备编号（唯一）、名称、型号、所属实验室、存放位置、状态和每日可开放时长。

（8）预约。表示一次预约申请。预约时段不单独设立实体，而是作为预约的开始时间、结束时间两个属性。预约的主要属性还有预约编号、设备、申请人、用途、状态、是否占用（由状态派生）、审核人、审核时间、审核意见、取消人、取消时间、取消原因、爽约登记人、爽约登记时间和爽约说明、提交时间。

（9）预约状态变更记录。记录预约状态的每次变化，主要属性有预约、原状态、新状态、操作人、时间和原因。

（10）使用记录。由使用登记产生，主要属性有关联预约（唯一）、设备、实际使用人、实际开始时间和实际结束时间、使用前设备状况、归还时设备状况、状况说明、开始登记人及时间、结束登记人及时间、备注。

（11）耗材分类。表示耗材的分类，主要属性为分类名称。

（12）耗材。表示耗材档案与当前库存，主要属性有耗材编号（唯一）、名称、规格、计量单位、分类、存放位置、当前库存、预警阈值和状态。

（13）出入库流水。记录入库、出库和冲销，主要属性有流水编号、耗材、类型、数量、变动前库存、变动后库存、领用人、用途、来源或供应商、关联预约、被冲销的原流水、冲销原因、操作人、操作时间和备注。

（14）库存预警记录。保存预警历史，属于需求中的可选实体，设计中已经实现。主要属性有耗材、预警时库存、阈值、状态、发生时间和解除时间。

需求规定按30分钟粒度的自由起止时间进行预约，因此设计中不设固定的节次或时段表，时段直接表示为预约的开始时间和结束时间，区间按左闭右开[开始, 结束)理解。爽约既体现为预约状态NO_SHOW，也在预约上保存爽约说明、登记人和登记时间。

### 5.1.2 实体之间的联系

实体之间的主要联系及其基数如表5-1所示。

表5-1 实体联系与基数

| 联系 | 基数 | 说明 |
| --- | --- | --- |
| 角色 — 用户 | 1 : N | 每个账号只属于一个角色 |
| 角色 — 角色权限 — 权限 | M : N | 角色拥有的功能权限 |
| 院系 — 用户 | 1 : 0..N | 用户可不属于任何院系 |
| 院系 — 实验室 | 1 : 0..N | 实验室可不属于任何院系 |
| 实验室 — 设备 | 1 : N | 设备必须属于一个实验室 |
| 用户 — 预约（申请人） | 1 : N | 申请人只能是学生或教师 |
| 用户 — 预约（审核人） | 1 : 0..N | 审核人只能是管理员，未审核时为空 |
| 用户 — 预约（取消人、爽约登记人） | 1 : 0..N | 取消人可为申请人本人或管理员 |
| 设备 — 预约 | 1 : N | 冲突检测只在同一设备的预约之间进行 |
| 预约 — 状态变更记录 | 1 : N | 提交时写一条，之后每次状态变化写一条 |
| 预约 — 使用记录 | 1 : 0..1 | 只有进入使用中、已完成的预约有使用记录 |
| 设备 — 使用记录 | 1 : N | 利用率按设备统计 |
| 用户 — 使用记录（实际使用人） | 1 : N | 默认为预约人，可记录实际到场人 |
| 耗材分类 — 耗材 | 1 : 0..N | 可选分类 |
| 耗材 — 出入库流水 | 1 : N | 当前库存等于流水累计 |
| 用户 — 流水（操作人） | 1 : N | 操作人为管理员 |
| 用户 — 流水（领用人） | 1 : 0..N | 出库时记录，入库时为空 |
| 预约 — 流水 | 0..1 : N | 出库可选择关联某次预约 |
| 流水 — 流水（冲销） | 1 : 0..1 | 一条原流水最多被冲销一次 |
| 耗材 — 库存预警记录 | 1 : N | 同一耗材同一时刻至多一条“预警中”记录 |

系统的E-R图如图5-1所示，该图来自数据库设计的E-R图文件。

![图5-1 系统E-R图](figures/fig5-1-ER图.png)

### 5.1.3 从E-R图到关系模式

将概念结构转换为关系模式时，多对多的“角色—权限”联系转换为关联表sys_role_permission。预约与使用记录之间是1 : 0..1联系，在使用记录上设置reservation_id并加唯一约束。流水的冲销是自关联，在冲销流水上设置reversed_txn_id并加唯一约束。预约时段不单独成表，作为预约的两个属性保存。

## 5.2 逻辑结构设计

### 5.2.1 通用约定与表清单

数据库名为lab_booking。存储引擎为InnoDB，字符集为utf8mb4，排序规则为utf8mb4_0900_ai_ci。除关联表外，主键均为BIGINT UNSIGNED AUTO_INCREMENT。所有外键均采用默认的RESTRICT，即不允许删除或修改被引用的主键，以此保证有业务记录的设备、耗材和用户不能被物理删除。状态类字段采用VARCHAR加CHECK约束，便于阅读和扩展。

数据库共有14张表，如表5-2所示。

表5-2 数据表清单

| 序号 | 表名 | 中文名 | 说明 |
| --- | --- | --- | --- |
| 1 | sys_role | 角色 | 学生、教师、实验室管理员 |
| 2 | sys_permission | 功能权限 | 权限编码 |
| 3 | sys_role_permission | 角色权限 | 角色与权限多对多 |
| 4 | department | 院系 | 用户、实验室所属院系 |
| 5 | sys_user | 用户 | 账号、角色、状态 |
| 6 | laboratory | 实验室 | 设备所属实验室 |
| 7 | equipment | 设备 | 单台设备档案 |
| 8 | reservation | 预约 | 含预约时段（开始、结束时间） |
| 9 | reservation_status_log | 预约状态变更记录 | 由触发器自动写入 |
| 10 | usage_record | 使用记录 | 使用登记 |
| 11 | consumable_category | 耗材分类 | 耗材的分类 |
| 12 | consumable | 耗材 | 当前库存、预警阈值 |
| 13 | stock_transaction | 出入库流水 | 入库、出库、入库冲销、出库冲销 |
| 14 | stock_alert | 库存预警记录 | 预警历史，由触发器维护 |

此外，设计中还定义了5个视图：v_usage_finished（已结束的使用记录）、v_no_show（爽约预约）、v_consumable_consumption_detail（耗材消耗明细）、v_stock_warning（当前预警耗材）和v_stock_reconciliation（库存与流水核对）。

### 5.2.2 用户与权限相关表

角色表sys_role包括角色ID、角色编码、角色名称、说明和创建时间。角色编码有唯一约束，并通过CHECK约束限定为STUDENT、TEACHER、LAB_ADMIN之一，对应角色取值只能是三类角色的要求。

功能权限表sys_permission包括权限ID、权限编码、权限名称、所属模块和说明，权限编码唯一。角色权限表sys_role_permission以角色ID和权限ID组成联合主键，二者分别通过外键引用角色表和权限表，并记录授权时间。

院系表department包括院系ID、院系编码、院系名称和创建时间，院系编码唯一。

用户表sys_user的结构如表5-3所示。

表5-3 用户表sys_user

| 字段 | 类型 | 键/约束 | 含义 |
| --- | --- | --- | --- |
| id | BIGINT UNSIGNED | 主键 | 用户ID |
| username | VARCHAR(50) | 唯一 | 登录账号 |
| user_no | VARCHAR(50) | 唯一，可空 | 学号或工号 |
| password_hash | VARCHAR(100) | 非空 | 密码哈希，禁止明文，加密算法由后端保证 |
| real_name | VARCHAR(50) | 非空 | 姓名 |
| role_id | BIGINT UNSIGNED | 外键引用sys_role | 角色（一个账号一个角色） |
| department_id | BIGINT UNSIGNED | 外键引用department，可空 | 所属院系 |
| phone | VARCHAR(20) | 可空 | 联系电话 |
| email | VARCHAR(100) | 可空 | 邮箱 |
| status | VARCHAR(16) | CHECK限定为ACTIVE、DISABLED，默认ACTIVE | 启用/停用 |
| created_at / updated_at | DATETIME | 默认当前时间 | 创建/更新时间 |

### 5.2.3 实验室与设备表

实验室表laboratory包括实验室ID、实验室编号（唯一）、名称、位置、所属院系、状态（CHECK限定为OPEN、CLOSED）、说明以及创建和更新时间。

设备表equipment的结构如表5-4所示。

表5-4 设备表equipment

| 字段 | 类型 | 键/约束 | 含义 |
| --- | --- | --- | --- |
| id | BIGINT UNSIGNED | 主键 | 设备ID |
| equipment_code | VARCHAR(50) | 唯一 | 设备编号 |
| equipment_name | VARCHAR(100) | 非空 | 设备名称 |
| model | VARCHAR(100) | 可空 | 型号 |
| lab_id | BIGINT UNSIGNED | 外键引用laboratory，非空 | 所属实验室 |
| location | VARCHAR(200) | 可空 | 存放位置 |
| status | VARCHAR(16) | CHECK限定为AVAILABLE、MAINTENANCE、DISABLED、SCRAPPED，默认AVAILABLE | 可用/维修中/停用/报废；只有AVAILABLE能产生新预约 |
| daily_open_hours | DECIMAL(4,2) | CHECK限定大于0且不超过24，默认14.00 | 每日可开放时长，作为利用率的分母 |
| description | VARCHAR(500) | 可空 | 说明 |
| created_at / updated_at | DATETIME | 默认当前时间 | 创建/更新时间 |

设备表的注释说明，预约冲突以设备表的行锁进行串行化。有预约或使用记录的设备不能删除，由外键的RESTRICT保证。

### 5.2.4 预约与预约时段

预约表reservation同时保存预约申请和预约时段，其结构如表5-5所示。

表5-5 预约表reservation

| 字段 | 类型 | 键/约束 | 含义 |
| --- | --- | --- | --- |
| id | BIGINT UNSIGNED | 主键 | 预约ID |
| reservation_no | VARCHAR(32) | 唯一 | 预约编号 |
| equipment_id | BIGINT UNSIGNED | 外键引用equipment | 设备 |
| applicant_id | BIGINT UNSIGNED | 外键引用sys_user；索引(applicant_id, start_time) | 申请人（学生或教师） |
| start_time | DATETIME | 见时间CHECK约束 | 预约开始时间（含） |
| end_time | DATETIME | 见时间CHECK约束 | 预约结束时间（不含） |
| purpose | VARCHAR(500) | 可空 | 用途 |
| status | VARCHAR(16) | CHECK限定为7种状态，默认PENDING；索引(status, start_time) | 预约状态 |
| occupies | TINYINT(1) | 存储生成列；索引(equipment_id, occupies, start_time, end_time) | 是否占用时段：状态属于待审核、已通过、使用中、已完成、爽约时为1 |
| reviewer_id | BIGINT UNSIGNED | 外键引用sys_user，可空 | 审核人 |
| reviewed_at | DATETIME | 可空 | 审核时间 |
| review_comment | VARCHAR(500) | CHECK：状态为REJECTED时必须非空 | 审核意见/驳回原因 |
| cancelled_by | BIGINT UNSIGNED | 外键引用sys_user，可空 | 取消人 |
| cancelled_at | DATETIME | 可空 | 取消时间 |
| cancel_reason | VARCHAR(500) | 可空 | 取消原因（管理员取消时必填，由存储过程校验） |
| no_show_by | BIGINT UNSIGNED | 外键引用sys_user，可空 | 爽约登记人 |
| no_show_at | DATETIME | 可空 | 爽约登记时间 |
| no_show_note | VARCHAR(500) | 可空 | 爽约说明 |
| created_at / updated_at | DATETIME | 默认当前时间 | 提交/更新时间 |

生成列occupies的定义为：当status属于PENDING、APPROVED、IN_USE、COMPLETED、NO_SHOW时取1，否则取0。这样，占用与否完全由状态决定，状态改为已驳回或已取消后，该行的occupies立即变为0，不再参与冲突比较。

预约时间规则通过CHECK约束落实，如表5-6所示。

表5-6 预约时间CHECK约束

| 约束 | 内容 |
| --- | --- |
| ck_resv_time | start_time < end_time |
| ck_resv_granularity | 开始、结束的分钟为0或30，秒为0 |
| ck_resv_duration | 时长在30～240分钟之间 |
| ck_resv_same_day | 开始与结束在同一天（不跨天） |
| ck_resv_open_hours | 开始时刻不早于08:00，结束时刻不晚于22:00 |

“开始时刻晚于当前时刻”和“最多提前14天”依赖当前时间，而CHECK约束不能使用NOW()，因此这两项由应用层校验。按照主管确认的规则，当天稍晚的时段可以预约，即开始时刻必须晚于提交时的当前时刻，并且最晚可预约未来14天内（含第14天）的时段。

预约表上的触发器包括：trg_reservation_bi，检查新预约只能为待审核、申请人角色、设备可用，并进行冲突检查；trg_reservation_bu，检查状态流转，禁止修改设备、申请人或时间，并检查使用记录是否存在；trg_reservation_ai和trg_reservation_au，写入状态变更记录；trg_reservation_bd，禁止删除预约。

预约状态变更记录表reservation_status_log包括记录ID、预约、原状态（提交时为空）、新状态、操作人、原因和操作时间。该表只追加，触发器trg_rsl_bu和trg_rsl_bd禁止修改和删除。

### 5.2.5 使用记录表

使用记录表usage_record的结构如表5-7所示。

表5-7 使用记录表usage_record

| 字段 | 类型 | 键/约束 | 含义 |
| --- | --- | --- | --- |
| id | BIGINT UNSIGNED | 主键 | 使用记录ID |
| reservation_id | BIGINT UNSIGNED | 唯一；外键引用reservation | 关联预约，一条预约最多一条使用记录 |
| equipment_id | BIGINT UNSIGNED | 外键引用equipment；索引(equipment_id, actual_start_time) | 设备（与预约一致） |
| actual_user_id | BIGINT UNSIGNED | 外键引用sys_user | 实际使用人 |
| actual_start_time | DATETIME | 非空 | 实际开始时间 |
| actual_end_time | DATETIME | 可空；CHECK：不早于actual_start_time | 实际结束时间 |
| condition_before | VARCHAR(16) | CHECK限定为NORMAL、ABNORMAL，默认NORMAL | 使用前设备状况 |
| condition_after | VARCHAR(16) | CHECK限定为NORMAL、ABNORMAL、DAMAGED，可空 | 归还时设备状况 |
| condition_note | VARCHAR(500) | 可空 | 状况说明 |
| start_registered_by | BIGINT UNSIGNED | 外键引用sys_user | 开始使用登记人（管理员） |
| start_registered_at | DATETIME | 默认当前时间 | 开始使用登记时间 |
| end_registered_by | BIGINT UNSIGNED | 外键引用sys_user；CHECK：与actual_end_time同时为空或同时非空 | 结束使用登记人 |
| end_registered_at | DATETIME | 可空 | 结束使用登记时间 |
| remark | VARCHAR(500) | 可空 | 备注 |

使用记录表上的触发器包括：trg_usage_bi，要求预约须为已通过、设备与预约一致、登记人为管理员，且开始登记时不能填写结束时间；trg_usage_bu，禁止把使用记录改挂到其他预约或设备，已登记结束的记录不能再修改；trg_usage_bd，禁止删除使用记录。

### 5.2.6 耗材、出入库流水与库存预警记录表

耗材分类表consumable_category包括分类ID、分类名称（唯一）和说明。

耗材表consumable的结构如表5-8所示。

表5-8 耗材表consumable

| 字段 | 类型 | 键/约束 | 含义 |
| --- | --- | --- | --- |
| id | BIGINT UNSIGNED | 主键 | 耗材ID |
| consumable_code | VARCHAR(50) | 唯一 | 耗材编号 |
| consumable_name | VARCHAR(100) | 非空 | 名称 |
| specification | VARCHAR(100) | 可空 | 规格 |
| unit | VARCHAR(16) | 非空 | 计量单位 |
| category_id | BIGINT UNSIGNED | 外键引用consumable_category，可空 | 分类 |
| location | VARCHAR(200) | 可空 | 存放位置 |
| stock_qty | DECIMAL(12,2) | CHECK限定不小于0，默认0 | 当前库存 |
| warning_threshold | DECIMAL(12,2) | CHECK限定不小于0，默认0 | 预警阈值，保存在耗材上 |
| status | VARCHAR(16) | CHECK限定为ACTIVE、DISABLED，默认ACTIVE | 启用/停用 |
| remark | VARCHAR(500) | 可空 | 备注 |
| created_at / updated_at | DATETIME | 默认当前时间 | 创建/更新时间 |

耗材表建有索引(status, stock_qty, warning_threshold)。相关触发器包括：trg_consumable_bi，要求新建耗材的初始库存必须为0；trg_consumable_bu，禁止直接修改库存；trg_consumable_ai和trg_consumable_au，维护预警记录。

出入库流水表stock_transaction的结构如表5-9所示。

表5-9 出入库流水表stock_transaction

| 字段 | 类型 | 键/约束 | 含义 |
| --- | --- | --- | --- |
| id | BIGINT UNSIGNED | 主键 | 流水ID |
| txn_no | VARCHAR(32) | 唯一 | 流水编号 |
| consumable_id | BIGINT UNSIGNED | 外键引用consumable；索引(consumable_id, created_at) | 耗材 |
| txn_type | VARCHAR(16) | CHECK限定为IN、OUT、IN_REVERSE、OUT_REVERSE | 入库/出库/入库冲销/出库冲销 |
| quantity | DECIMAL(12,2) | CHECK限定大于0 | 数量 |
| before_qty | DECIMAL(12,2) | CHECK限定不小于0 | 变动前库存 |
| after_qty | DECIMAL(12,2) | CHECK限定不小于0；CHECK：入库、出库冲销时after = before + quantity，出库、入库冲销时after = before − quantity | 变动后库存 |
| receiver_id | BIGINT UNSIGNED | 外键引用sys_user，可空 | 领用人（出库） |
| purpose | VARCHAR(255) | 可空 | 用途（出库） |
| source | VARCHAR(255) | 可空 | 来源/供应商（入库） |
| reservation_id | BIGINT UNSIGNED | 外键引用reservation，可空 | 关联预约（可选） |
| reversed_txn_id | BIGINT UNSIGNED | 唯一；外键引用本表；CHECK：冲销类型必须填写，非冲销类型必须为空 | 被冲销的原流水 |
| reverse_reason | VARCHAR(500) | 可空 | 冲销原因 |
| operator_id | BIGINT UNSIGNED | 外键引用sys_user，非空 | 操作人（管理员） |
| remark | VARCHAR(500) | 可空 | 备注 |
| created_at | DATETIME | 默认当前时间 | 操作时间 |

流水表只追加，触发器trg_stock_txn_bu和trg_stock_txn_bd禁止修改和删除。

库存预警记录表stock_alert包括预警ID、耗材、预警发生时库存、预警发生时阈值、状态（CHECK限定为OPEN、RESOLVED）、发生时间和解除时间。其中open_key是生成列：状态为OPEN时等于耗材ID，否则为NULL，并在其上建立唯一约束，从而保证同一耗材至多有一条“预警中”记录。

### 5.2.7 权限数据

建库脚本写入角色、权限和角色权限基础数据，角色与权限的对应关系依据总体设计中的角色-功能矩阵。数据库层另外强制的角色规则包括：预约申请人只能是学生或教师；审核、爽约登记、出入库和冲销的操作人必须是管理员；使用登记人必须是管理员；出库领用人必须是学生或教师。其余接口级权限由后端校验。数据权限由后端按数据归属判断：预约看applicant_id，使用记录看其预约的applicant_id，本人领用记录看流水的receiver_id。需求没有按实验室划分管理员的负责范围，因此不设管理员与实验室的分配表。

### 5.2.8 统计所需数据

设备利用率的数据来源是使用记录的设备、实际开始时间和实际结束时间，以及设备的每日可开放时长。视图v_usage_finished只包含已完成且已登记结束的使用记录。爽约次数来自状态为NO_SHOW的预约，对应视图v_no_show。耗材消耗来自出入库流水的类型、数量、时间和领用人，对应视图v_consumable_consumption_detail，其中出库记为正、出库冲销记为负，消耗量为出库数量合计减去出库冲销数量合计。

## 5.3 预约冲突约束

### 5.3.1 冲突判定规则

预约冲突约束的规则与需求分析一致。冲突只在同一设备的预约之间判断。时间区间按左闭右开[开始, 结束)处理，两条预约重叠当且仅当“已有预约的开始时间 < 新预约的结束时间”且“新预约的开始时间 < 已有预约的结束时间”，首尾相接不算冲突。占用状态集合为待审核、已通过、使用中、已完成和爽约；已驳回、已取消不占用，时段随之释放。占用与否由生成列occupies从status派生，状态改为已驳回或已取消后，该行不再参与冲突比较，不需要额外删除占用记录。预约提交后不能修改设备、申请人或时间，触发器禁止这类修改；需要变更时应取消后重新预约，因此不存在通过修改时间造成冲突的路径。

### 5.3.2 约束方案

MySQL没有范围排他约束，唯一索引也无法表达“区间不重叠”。本设计采用触发器与应用层事务约定相结合的方案，没有采用按时段切片的方案，而是直接按时间区间判断。

第一，数据库触发器兜底。trg_reservation_bi在插入预约前，先执行SELECT ... FROM equipment WHERE id = NEW.equipment_id FOR UPDATE锁定设备行，再检查设备是否可用，以及是否存在同一设备上occupies = 1且区间重叠的预约，存在则通过SIGNAL拒绝。trg_reservation_bu在审核通过时进行防御性复查。

第二，应用层必须遵守事务约定，具体见5.5节。

第三，索引idx_resv_conflict(equipment_id, occupies, start_time, end_time)用于支撑冲突查询。

锁的粒度是设备行，不同设备的并发提交互不阻塞。

### 5.3.3 预约状态约束

合法的状态流转由trg_reservation_bu强制，如表5-10所示。

表5-10 合法的预约状态流转

| 原状态 | 允许的新状态 |
| --- | --- |
| 待审核 | 已通过、已驳回、已取消 |
| 已通过 | 已取消、使用中、爽约 |
| 使用中 | 已完成 |
| 已驳回、已取消、已完成、爽约 | 终态，不能再变 |

状态变更使用条件更新UPDATE ... WHERE id = ? AND status = 原状态，影响行数为0表示状态已被其他操作改变。驳回必须有原因，由CHECK约束ck_resv_reject_reason和存储过程sp_audit_reservation保证；管理员取消必须有原因，由sp_cancel_reservation校验。待审核预约到开始时刻仍未审核的，不能再通过，sp_audit_reservation会拒绝通过；自动将其置为“已驳回（逾期未审核）”由应用层在查询或处理时执行。每次状态变化由触发器写入reservation_status_log，记录原状态、新状态、操作人、时间和原因。

### 5.3.4 使用登记约束

只有已通过的预约能登记开始使用，由trg_usage_bi检查。一条预约最多有一条使用记录，由唯一约束uk_usage_reservation保证。使用中、已完成的预约必须有使用记录：预约改为IN_USE时必须已有使用记录，改为COMPLETED时使用记录必须已填写实际结束时间，这两项由trg_reservation_bu检查。设计推荐使用sp_start_usage和sp_finish_usage，它们在同一次调用中写入使用记录并修改状态。实际结束时间不早于实际开始时间由CHECK约束ck_usage_time保证；实际结束时间不晚于当前时刻由sp_finish_usage校验。开始使用登记窗口（开始前15分钟至开始后30分钟）以及爽约需超过开始时刻30分钟这两项依赖当前时间，由应用层判断。使用记录不允许删除。

## 5.4 库存变更规则

### 5.4.1 流水与当前库存

consumable.stock_qty表示当前库存，是流水累计的冗余值。新建耗材的初始库存必须为0，由触发器保证，库存通过入库形成。流水类型包括IN（入库）、OUT（出库）、IN_REVERSE（入库冲销）和OUT_REVERSE（出库冲销），数量恒为正。当前库存与流水之间满足：当前库存 = 入库合计 − 出库合计 − 入库冲销合计 + 出库冲销合计。视图v_stock_reconciliation用于核对当前库存与流水累计是否一致。设计中不设盘点调整类型。录错的流水通过冲销更正：生成一条反向流水，其reversed_txn_id指向原流水，原流水保持不变。

### 5.4.2 库存规则的落实方式

库存变更规则及其落实方式如表5-11所示。

表5-11 库存变更规则的落实方式

| 规则 | 落实方式 |
| --- | --- |
| 库存不小于0 | CHECK约束ck_consumable_stock；流水的before_qty、after_qty不小于0 |
| 出入库数量大于0 | CHECK约束ck_stock_txn_qty |
| 出库数量不超过出库前库存 | 存储过程锁定耗材行后判断；不足则拒绝，库存不变、不写流水 |
| 库存变更与流水写入在同一事务中 | 存储过程在调用方事务中先修改库存再写流水；任一步失败由调用方回滚 |
| 流水不可修改、删除 | 触发器trg_stock_txn_bu、trg_stock_txn_bd |
| 一条原流水最多被冲销一次 | 唯一约束uk_stock_txn_reversed；sp_stock_reverse预先检查 |
| 冲销流水不能再被冲销 | sp_stock_reverse |
| 冲销入库后库存不得为负 | 入库冲销按减少库存处理，库存不足则拒绝 |
| 停用耗材不能入库、出库 | 存储过程检查 |
| 库存只能随流水变化 | 触发器trg_consumable_bu禁止直接更新stock_qty，存储过程通过会话变量@lab_stock_proc放行 |

库存变更的核心存储过程是sp_apply_stock_change。它先检查数量大于0、操作人为管理员，再锁定耗材行，检查停用耗材不能入库或出库，然后根据流水类型计算变动后库存：入库和出库冲销使库存增加，出库和入库冲销使库存减少，减少时若库存不足则拒绝。随后更新库存并写入流水，流水记录变动前库存和变动后库存。入库、出库和冲销分别通过sp_stock_in、sp_stock_out和sp_stock_reverse调用该过程；出库时还要求登记领用人，且领用人须为学生或教师。

### 5.4.3 库存预警

预警阈值保存在consumable.warning_threshold中，每种耗材一个，且不小于0。预警条件为耗材启用且stock_qty <= warning_threshold；阈值为0时，只有库存为0才预警。预警列表以实时判断为准，对应视图v_stock_warning。stock_alert保存预警历史，由耗材的插入和更新触发器维护：满足预警条件且没有“预警中”记录时新增一条记录；不再满足条件（库存大于阈值或耗材停用）时，将记录置为已解除。出库、入库、冲销、修改阈值和停用都会触发重新判断。

## 5.5 事务控制与并发下的重复预约防止

### 5.5.1 验证环境

根据脚本验证记录，建库脚本的实际验证环境是MariaDB 11.8.9（11.8.9-MariaDB-0+deb13u1 from Debian），不是MySQL 8.0，目标环境MySQL 8.0上未实测。脚本使用的CHECK约束、生成列、SIGNAL、存储过程和触发器是MySQL 8.0支持的写法，但验证记录指出，MySQL 8.0与MariaDB在错误码以及REPEATABLE READ下锁定读的行为上可能存在差异，部署到MySQL 8.0后建议重新执行验证。因此，本节所述验证结果均来自MariaDB 11.8.9，不能视为MySQL 8.0上的实测结果。

验证记录记载：建库建表成功，得到14张表、5个视图、16个触发器、10个存储过程和27个CHECK约束，并写入角色、权限和角色权限基础数据；演示数据执行成功；约束与触发器验证中，所有“应失败”的用例均被拒绝，所有“应成功”的用例均成功。这些结果属于数据库脚本层面的验证，系统层面的功能测试和并发测试待后续测试工作完成后，在第7章中说明。

### 5.5.2 应用层提交预约的事务约定

后端提交预约时，必须在同一事务中先锁定设备行，再用FOR UPDATE锁定读检查重叠，约定如下：

```sql
START TRANSACTION;
-- 1. 锁定设备行，串行化同一设备上的预约写入
SELECT id, status FROM equipment WHERE id = ? FOR UPDATE;
-- 2. 锁定读检查冲突（锁定读读取最新已提交数据，不受旧快照影响）
SELECT COUNT(*) FROM reservation
 WHERE equipment_id = ? AND occupies = 1
   AND start_time < ? AND end_time > ? FOR UPDATE;
-- 3. 计数为 0 时插入（状态固定为 PENDING），否则回滚并提示冲突
INSERT INTO reservation (reservation_no, equipment_id, applicant_id,
                         start_time, end_time, purpose, status)
VALUES (?, ?, ?, ?, ?, ?, 'PENDING');
COMMIT;
```

其中，第2步中的两个时间参数分别是新预约的结束时间和开始时间。也可以调用存储过程sp_submit_reservation提交预约，该过程固定写入状态为PENDING的预约，但调用前仍须在同一事务中执行上述第1步和第2步。

### 5.5.3 触发器不能对reservation做锁定读

之所以要求应用层遵守上述约定，是因为触发器内部不能对触发它的同一张表做锁定读，否则会报ERROR 1442 Can't update table 'reservation' in stored function/trigger。约束与规则说明记载，这一问题已在MariaDB 11.8.9上遇到，并据此去掉了触发器中的FOR UPDATE。schema.sql中trg_reservation_bi的注释同样写明，触发器内不能对同一张表做锁定读，这里的冲突查询是一致性读。触发器仍然会对设备行加锁，即先锁定equipment中的设备行，但随后对reservation的重叠检查是一致性读。

在默认隔离级别REPEATABLE READ下，如果事务在插入之前已经做过普通查询，例如先查询了预约列表，一致性读会使用那时建立的快照，看不到之后其他事务提交的预约。验证记录记载的实测情况是：在REPEATABLE READ下，会话B先普通读取reservation，会话A提交了一条重叠预约，会话B再直接插入，触发器没有发现冲突，两条重叠的占用预约都写入成功。

按照5.5.2的约定，在锁定设备行之后用FOR UPDATE锁定读检查冲突，读取的是最新已提交数据。验证记录记载，在REPEATABLE READ和READ COMMITTED下，上述场景中会话B都能检测到冲突，没有插入；两个会话同时按约定提交同一设备的重叠时段时，只有一条成功。

### 5.5.4 数据库与应用层的分工

数据库能够强制的规则与应用层必须保证的事项如表5-12所示。

表5-12 数据库与应用层在预约约束上的分工

| 事项 | 数据库 | 应用层 |
| --- | --- | --- |
| 结束时间晚于开始时间 | CHECK约束ck_resv_time | — |
| 30分钟粒度、30分钟～4小时、08:00–22:00、不跨天 | CHECK约束 | 提前提示 |
| 开始时刻晚于当前时刻、最多提前14天 | 不能（CHECK不能使用NOW()） | 必须校验 |
| 新预约为待审核 | 触发器 | — |
| 申请人是学生或教师、设备可用 | 触发器 | 权限校验 |
| 冲突判断（顺序提交，或并发但事务此前未做普通读） | 触发器 | — |
| 并发冲突且事务此前已建立快照（REPEATABLE READ） | 触发器可能漏判 | 必须先锁定设备行并用锁定读检查 |
| 状态流转合法 | 触发器 | 条件更新 |
| 取消、驳回后释放 | 生成列occupies自动变化 | — |

约束与规则说明建议后端统一按上述事务约定执行，不依赖触发器单独保证并发正确性；也可以把预约事务的隔离级别设为READ COMMITTED，此时触发器的一致性读也能看到最新数据，但仍建议保留锁定读。

### 5.5.5 状态变更与库存变更的事务控制

审核、取消等状态变更通过存储过程中的条件更新完成，只有当前状态等于预期原状态时才更新成功，从而避免并发操作同一预约时相互覆盖。取消预约时，sp_cancel_reservation先对预约行执行FOR UPDATE锁定读，再校验操作人、状态和原因。

库存并发方面，sp_apply_stock_change先执行SELECT stock_qty ... FROM consumable WHERE id = ? FOR UPDATE锁定耗材行，使同一耗材的入库、出库和冲销串行化，后到的事务在前一个事务提交后读取新库存再作判断。验证记录记载，库存为5时两个事务并发各出库3，只有一个成功，库存为2。等价写法是条件更新UPDATE consumable SET stock_qty = stock_qty - ? WHERE id = ? AND stock_qty >= ?，影响行数为0即表示库存不足。

存储过程内部不执行START TRANSACTION和COMMIT，事务由后端业务层控制，便于把状态变更和相关记录写入放在同一事务中。约束与规则说明指出，在autocommit = 1的客户端中直接调用存储过程时，过程中的每条语句各自提交，如果更新库存后写流水失败，库存不会自动回退，因此后端必须显式开启事务。

## 5.6 本章小结

本章依据定稿的数据库设计材料，说明了系统的数据库设计。概念结构设计确定了角色、权限、用户、实验室、设备、预约、使用记录、耗材、出入库流水、库存预警记录等14个实体及其联系，预约时段作为预约的开始时间和结束时间两个属性。逻辑结构设计给出了14张表的主要字段、键和约束，以及视图和权限数据。预约冲突约束通过生成列occupies、CHECK约束、触发器和索引落实，时间区间按左闭右开处理，首尾相接不算冲突。库存变更规则通过CHECK约束、触发器、唯一约束和存储过程保证库存不为负、流水不可修改删除、冲销规则正确，并由触发器维护预警记录。事务控制与并发方面，由于触发器不能对reservation做锁定读，后端提交预约时必须在同一事务中先锁定设备行，再用FOR UPDATE检查重叠。建库脚本的实际验证环境是MariaDB 11.8.9，尚未在MySQL 8.0上实测。
