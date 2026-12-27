-- =====================================================================
-- 基于Spring Boot与Vue的实验室设备预约与耗材管理系统 —— 建库脚本（定稿 V1.0）
-- 依据：requirements/ 需求分析文档 V1.0（重点：01 第 8 节结论、05 数据需求清单 DC-01～DC-32）
-- 目标数据库：MySQL 8.0（要求 >= 8.0.16，CHECK 约束自 8.0.16 起生效）
-- 实际验证环境：MariaDB 11.8.9（见《脚本验证记录.md》）
-- 字符集：utf8mb4 / utf8mb4_0900_ai_ci    存储引擎：InnoDB
-- 说明：
--   1. 脚本会先 DROP 再 CREATE 数据库 lab_booking，重复执行会清空该库。不要在其他库上执行。
--   2. 预约冲突由触发器强制（锁定设备行 + 左闭右开区间重叠检查）；预约状态流转、库存变更同样由
--      触发器/存储过程约束。规则详见《约束与规则说明.md》。
--   3. 执行方式：mysql -u root -p --default-character-set=utf8mb4 < schema.sql
-- =====================================================================

DROP DATABASE IF EXISTS lab_booking;
CREATE DATABASE lab_booking
  DEFAULT CHARACTER SET utf8mb4
  DEFAULT COLLATE utf8mb4_0900_ai_ci;
USE lab_booking;

SET NAMES utf8mb4;

-- ---------------------------------------------------------------------
-- 1. 权限与用户
-- ---------------------------------------------------------------------

CREATE TABLE sys_role (
  id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '角色ID',
  role_code   VARCHAR(32)  NOT NULL COMMENT '角色编码：STUDENT/TEACHER/LAB_ADMIN',
  role_name   VARCHAR(50)  NOT NULL COMMENT '角色名称',
  description VARCHAR(255) NULL COMMENT '说明',
  created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_role_code (role_code),
  CONSTRAINT ck_role_code CHECK (role_code IN ('STUDENT', 'TEACHER', 'LAB_ADMIN'))
) ENGINE = InnoDB COMMENT = '角色表（学生、教师、实验室管理员，DC-30）';

CREATE TABLE sys_permission (
  id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '权限ID',
  perm_code   VARCHAR(64)  NOT NULL COMMENT '权限编码，如 reservation:audit',
  perm_name   VARCHAR(50)  NOT NULL COMMENT '权限名称',
  module      VARCHAR(32)  NOT NULL COMMENT '所属模块',
  description VARCHAR(255) NULL COMMENT '说明',
  PRIMARY KEY (id),
  UNIQUE KEY uk_perm_code (perm_code)
) ENGINE = InnoDB COMMENT = '功能权限表';

CREATE TABLE sys_role_permission (
  role_id       BIGINT UNSIGNED NOT NULL COMMENT '角色ID',
  permission_id BIGINT UNSIGNED NOT NULL COMMENT '权限ID',
  created_at    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '授权时间',
  PRIMARY KEY (role_id, permission_id),
  KEY idx_rp_permission (permission_id),
  CONSTRAINT fk_rp_role FOREIGN KEY (role_id) REFERENCES sys_role (id),
  CONSTRAINT fk_rp_permission FOREIGN KEY (permission_id) REFERENCES sys_permission (id)
) ENGINE = InnoDB COMMENT = '角色-权限关联表';

CREATE TABLE department (
  id         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '院系ID',
  dept_code  VARCHAR(32)  NOT NULL COMMENT '院系编码',
  dept_name  VARCHAR(100) NOT NULL COMMENT '院系名称',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_dept_code (dept_code)
) ENGINE = InnoDB COMMENT = '院系表';

CREATE TABLE sys_user (
  id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '用户ID',
  username      VARCHAR(50)  NOT NULL COMMENT '登录账号（DC-29 唯一）',
  user_no       VARCHAR(50)  NULL COMMENT '学号或工号',
  password_hash VARCHAR(100) NOT NULL COMMENT '密码哈希（BCrypt 等，DC-31 禁止明文）',
  real_name     VARCHAR(50)  NOT NULL COMMENT '姓名',
  role_id       BIGINT UNSIGNED NOT NULL COMMENT '角色ID（一个账号只属于一个角色）',
  department_id BIGINT UNSIGNED NULL COMMENT '所属院系ID',
  phone         VARCHAR(20)  NULL COMMENT '联系电话',
  email         VARCHAR(100) NULL COMMENT '邮箱',
  status        VARCHAR(16)  NOT NULL DEFAULT 'ACTIVE' COMMENT '账号状态：ACTIVE启用/DISABLED停用（有业务记录的用户只能停用，DC-32）',
  created_at    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_user_username (username),
  UNIQUE KEY uk_user_user_no (user_no),
  KEY idx_user_role (role_id),
  KEY idx_user_department (department_id),
  CONSTRAINT fk_user_role FOREIGN KEY (role_id) REFERENCES sys_role (id),
  CONSTRAINT fk_user_department FOREIGN KEY (department_id) REFERENCES department (id),
  CONSTRAINT ck_user_status CHECK (status IN ('ACTIVE', 'DISABLED'))
) ENGINE = InnoDB COMMENT = '用户表';

-- ---------------------------------------------------------------------
-- 2. 实验室与设备
-- ---------------------------------------------------------------------

CREATE TABLE laboratory (
  id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '实验室ID',
  lab_code    VARCHAR(32)  NOT NULL COMMENT '实验室编号',
  lab_name    VARCHAR(100) NOT NULL COMMENT '实验室名称',
  location    VARCHAR(200) NULL COMMENT '位置（楼栋房间）',
  department_id BIGINT UNSIGNED NULL COMMENT '所属院系ID',
  status      VARCHAR(16) NOT NULL DEFAULT 'OPEN' COMMENT '状态：OPEN开放/CLOSED关闭',
  description VARCHAR(500) NULL COMMENT '说明',
  created_at  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_lab_code (lab_code),
  KEY idx_lab_department (department_id),
  CONSTRAINT fk_lab_department FOREIGN KEY (department_id) REFERENCES department (id),
  CONSTRAINT ck_lab_status CHECK (status IN ('OPEN', 'CLOSED'))
) ENGINE = InnoDB COMMENT = '实验室表（设备的“所属实验室”）';

CREATE TABLE equipment (
  id               BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '设备ID',
  equipment_code   VARCHAR(50)  NOT NULL COMMENT '设备编号（DC-14 唯一）',
  equipment_name   VARCHAR(100) NOT NULL COMMENT '设备名称',
  model            VARCHAR(100) NULL COMMENT '型号',
  lab_id           BIGINT UNSIGNED NOT NULL COMMENT '所属实验室ID',
  location         VARCHAR(200) NULL COMMENT '存放位置',
  status           VARCHAR(16) NOT NULL DEFAULT 'AVAILABLE' COMMENT '状态：AVAILABLE可用/MAINTENANCE维修中/DISABLED停用/SCRAPPED报废；只有可用设备能产生新预约（DC-15）',
  daily_open_hours DECIMAL(4, 2) NOT NULL DEFAULT 14.00 COMMENT '每日可开放时长（小时），默认14，用于设备利用率分母（DC-17 > 0）',
  description      VARCHAR(500) NULL COMMENT '说明',
  created_at       DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at       DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_equipment_code (equipment_code),
  KEY idx_equipment_lab (lab_id),
  KEY idx_equipment_status (status),
  CONSTRAINT fk_equipment_lab FOREIGN KEY (lab_id) REFERENCES laboratory (id),
  CONSTRAINT ck_equipment_status CHECK (status IN ('AVAILABLE', 'MAINTENANCE', 'DISABLED', 'SCRAPPED')),
  CONSTRAINT ck_equipment_open_hours CHECK (daily_open_hours > 0 AND daily_open_hours <= 24)
) ENGINE = InnoDB COMMENT = '设备表（按单台建档；预约冲突以本表行锁串行化；有预约或使用记录的设备不能删除，DC-16 由外键 RESTRICT 保证）';

-- ---------------------------------------------------------------------
-- 3. 预约、状态变更记录、使用记录
--    预约时段按 30 分钟粒度的自由起止时间，直接保存为 reservation 的开始、结束时间，不设固定节次表。
-- ---------------------------------------------------------------------

CREATE TABLE reservation (
  id               BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '预约ID',
  reservation_no   VARCHAR(32) NOT NULL COMMENT '预约编号',
  equipment_id     BIGINT UNSIGNED NOT NULL COMMENT '设备ID',
  applicant_id     BIGINT UNSIGNED NOT NULL COMMENT '申请人ID（只能是学生或教师，触发器校验）',
  start_time       DATETIME NOT NULL COMMENT '预约开始时间（含），整点或半点',
  end_time         DATETIME NOT NULL COMMENT '预约结束时间（不含），整点或半点',
  purpose          VARCHAR(500) NULL COMMENT '用途',
  status           VARCHAR(16) NOT NULL DEFAULT 'PENDING' COMMENT '状态：PENDING待审核/APPROVED已通过/REJECTED已驳回/CANCELLED已取消/IN_USE使用中/COMPLETED已完成/NO_SHOW爽约（DC-08）',
  occupies         TINYINT(1) GENERATED ALWAYS AS (
                     CASE WHEN status IN ('PENDING', 'APPROVED', 'IN_USE', 'COMPLETED', 'NO_SHOW') THEN 1 ELSE 0 END
                   ) STORED COMMENT '是否占用时段（DC-03）：1占用/0不占用（已驳回、已取消）',
  reviewer_id      BIGINT UNSIGNED NULL COMMENT '审核人ID（实验室管理员）',
  reviewed_at      DATETIME NULL COMMENT '审核时间',
  review_comment   VARCHAR(500) NULL COMMENT '审核意见；驳回时为驳回原因（DC-11 必填）',
  cancelled_by     BIGINT UNSIGNED NULL COMMENT '取消人ID（申请人本人或管理员）',
  cancelled_at     DATETIME NULL COMMENT '取消时间',
  cancel_reason    VARCHAR(500) NULL COMMENT '取消原因（管理员取消时必填，DC-11）',
  no_show_by       BIGINT UNSIGNED NULL COMMENT '爽约登记人ID（管理员）',
  no_show_at       DATETIME NULL COMMENT '爽约登记时间',
  no_show_note     VARCHAR(500) NULL COMMENT '爽约说明',
  created_at       DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '提交时间',
  updated_at       DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_reservation_no (reservation_no),
  KEY idx_resv_conflict (equipment_id, occupies, start_time, end_time),
  KEY idx_resv_applicant (applicant_id, start_time),
  KEY idx_resv_status_start (status, start_time),
  KEY idx_resv_reviewer (reviewer_id),
  KEY idx_resv_cancelled_by (cancelled_by),
  KEY idx_resv_no_show_by (no_show_by),
  CONSTRAINT fk_resv_equipment FOREIGN KEY (equipment_id) REFERENCES equipment (id),
  CONSTRAINT fk_resv_applicant FOREIGN KEY (applicant_id) REFERENCES sys_user (id),
  CONSTRAINT fk_resv_reviewer FOREIGN KEY (reviewer_id) REFERENCES sys_user (id),
  CONSTRAINT fk_resv_cancelled_by FOREIGN KEY (cancelled_by) REFERENCES sys_user (id),
  CONSTRAINT fk_resv_no_show_by FOREIGN KEY (no_show_by) REFERENCES sys_user (id),
  CONSTRAINT ck_resv_status CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'CANCELLED', 'IN_USE', 'COMPLETED', 'NO_SHOW')),
  CONSTRAINT ck_resv_time CHECK (start_time < end_time),
  -- 预约时间规则（01 第 7.1 节，设计假设 A14）：30 分钟粒度、30 分钟～4 小时、08:00–22:00、不跨天
  CONSTRAINT ck_resv_granularity CHECK (
        MINUTE(start_time) IN (0, 30) AND SECOND(start_time) = 0
    AND MINUTE(end_time)   IN (0, 30) AND SECOND(end_time)   = 0),
  CONSTRAINT ck_resv_duration CHECK (TIMESTAMPDIFF(MINUTE, start_time, end_time) BETWEEN 30 AND 240),
  CONSTRAINT ck_resv_same_day CHECK (CAST(start_time AS DATE) = CAST(end_time AS DATE)),
  CONSTRAINT ck_resv_open_hours CHECK (CAST(start_time AS TIME) >= '08:00:00' AND CAST(end_time AS TIME) <= '22:00:00'),
  CONSTRAINT ck_resv_reject_reason CHECK (status <> 'REJECTED' OR (review_comment IS NOT NULL AND CHAR_LENGTH(TRIM(review_comment)) > 0))
) ENGINE = InnoDB COMMENT = '设备预约表（时间区间左闭右开 [start_time, end_time)）';

CREATE TABLE reservation_status_log (
  id             BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '记录ID',
  reservation_id BIGINT UNSIGNED NOT NULL COMMENT '预约ID',
  from_status    VARCHAR(16) NULL COMMENT '原状态（提交时为空）',
  to_status      VARCHAR(16) NOT NULL COMMENT '新状态',
  operator_id    BIGINT UNSIGNED NULL COMMENT '操作人ID（系统自动处理时可为空）',
  reason         VARCHAR(500) NULL COMMENT '原因（审核意见、驳回原因、取消原因、爽约说明等）',
  changed_at     DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '操作时间',
  PRIMARY KEY (id),
  KEY idx_rsl_reservation (reservation_id, changed_at),
  KEY idx_rsl_operator (operator_id),
  CONSTRAINT fk_rsl_reservation FOREIGN KEY (reservation_id) REFERENCES reservation (id),
  CONSTRAINT fk_rsl_operator FOREIGN KEY (operator_id) REFERENCES sys_user (id),
  CONSTRAINT ck_rsl_to CHECK (to_status IN ('PENDING', 'APPROVED', 'REJECTED', 'CANCELLED', 'IN_USE', 'COMPLETED', 'NO_SHOW')),
  CONSTRAINT ck_rsl_from CHECK (from_status IS NULL OR from_status IN ('PENDING', 'APPROVED', 'REJECTED', 'CANCELLED', 'IN_USE', 'COMPLETED', 'NO_SHOW'))
) ENGINE = InnoDB COMMENT = '预约状态变更记录表（由触发器自动写入，只追加，用于追溯审核、取消等操作）';

CREATE TABLE usage_record (
  id                  BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '使用记录ID',
  reservation_id      BIGINT UNSIGNED NOT NULL COMMENT '预约ID（DC-12 一条预约最多一条使用记录）',
  equipment_id        BIGINT UNSIGNED NOT NULL COMMENT '设备ID（与预约一致，触发器校验）',
  actual_user_id      BIGINT UNSIGNED NOT NULL COMMENT '实际使用人ID（默认为预约人，可记录实际到场人）',
  actual_start_time   DATETIME NOT NULL COMMENT '实际开始时间',
  actual_end_time     DATETIME NULL COMMENT '实际结束时间（使用中为空；DC-13 不早于实际开始时间）',
  condition_before    VARCHAR(16) NOT NULL DEFAULT 'NORMAL' COMMENT '使用前设备状况：NORMAL正常/ABNORMAL异常',
  condition_after     VARCHAR(16) NULL COMMENT '归还时设备状况：NORMAL正常/ABNORMAL异常/DAMAGED损坏',
  condition_note      VARCHAR(500) NULL COMMENT '状况说明（异常或损坏时填写）',
  start_registered_by BIGINT UNSIGNED NOT NULL COMMENT '开始使用登记人ID（管理员）',
  start_registered_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '开始使用登记时间',
  end_registered_by   BIGINT UNSIGNED NULL COMMENT '结束使用登记人ID（管理员）',
  end_registered_at   DATETIME NULL COMMENT '结束使用登记时间',
  remark              VARCHAR(500) NULL COMMENT '备注',
  PRIMARY KEY (id),
  UNIQUE KEY uk_usage_reservation (reservation_id),
  KEY idx_usage_equipment_time (equipment_id, actual_start_time),
  KEY idx_usage_actual_user (actual_user_id),
  KEY idx_usage_start_reg (start_registered_by),
  KEY idx_usage_end_reg (end_registered_by),
  CONSTRAINT fk_usage_reservation FOREIGN KEY (reservation_id) REFERENCES reservation (id),
  CONSTRAINT fk_usage_equipment FOREIGN KEY (equipment_id) REFERENCES equipment (id),
  CONSTRAINT fk_usage_actual_user FOREIGN KEY (actual_user_id) REFERENCES sys_user (id),
  CONSTRAINT fk_usage_start_reg FOREIGN KEY (start_registered_by) REFERENCES sys_user (id),
  CONSTRAINT fk_usage_end_reg FOREIGN KEY (end_registered_by) REFERENCES sys_user (id),
  CONSTRAINT ck_usage_time CHECK (actual_end_time IS NULL OR actual_end_time >= actual_start_time),
  CONSTRAINT ck_usage_before CHECK (condition_before IN ('NORMAL', 'ABNORMAL')),
  CONSTRAINT ck_usage_after CHECK (condition_after IS NULL OR condition_after IN ('NORMAL', 'ABNORMAL', 'DAMAGED')),
  CONSTRAINT ck_usage_end_reg CHECK ((actual_end_time IS NULL) = (end_registered_by IS NULL))
) ENGINE = InnoDB COMMENT = '设备使用记录表（管理员使用登记产生，设备利用率统计的分子来源；不允许删除）';

-- ---------------------------------------------------------------------
-- 4. 耗材、出入库流水（含冲销）、库存预警记录
-- ---------------------------------------------------------------------

CREATE TABLE consumable_category (
  id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '分类ID',
  category_name VARCHAR(50) NOT NULL COMMENT '分类名称',
  description   VARCHAR(255) NULL COMMENT '说明',
  PRIMARY KEY (id),
  UNIQUE KEY uk_cons_category_name (category_name)
) ENGINE = InnoDB COMMENT = '耗材分类表';

CREATE TABLE consumable (
  id                BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '耗材ID',
  consumable_code   VARCHAR(50)  NOT NULL COMMENT '耗材编号（DC-27 唯一）',
  consumable_name   VARCHAR(100) NOT NULL COMMENT '耗材名称',
  specification     VARCHAR(100) NULL COMMENT '规格',
  unit              VARCHAR(16)  NOT NULL COMMENT '计量单位，如 个、盒、瓶',
  category_id       BIGINT UNSIGNED NULL COMMENT '耗材分类ID',
  location          VARCHAR(200) NULL COMMENT '存放位置',
  stock_qty         DECIMAL(12, 2) NOT NULL DEFAULT 0 COMMENT '当前库存（DC-18 >= 0；初始为0，通过入库形成；只能由存储过程随流水修改）',
  warning_threshold DECIMAL(12, 2) NOT NULL DEFAULT 0 COMMENT '预警阈值（DC-25 >= 0）；启用耗材 stock_qty <= warning_threshold 时预警（DC-26）',
  status            VARCHAR(16) NOT NULL DEFAULT 'ACTIVE' COMMENT '状态：ACTIVE启用/DISABLED停用（DC-28 停用耗材不能入库、出库）',
  remark            VARCHAR(500) NULL COMMENT '备注',
  created_at        DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at        DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_consumable_code (consumable_code),
  KEY idx_consumable_category (category_id),
  KEY idx_consumable_warning (status, stock_qty, warning_threshold),
  CONSTRAINT fk_consumable_category FOREIGN KEY (category_id) REFERENCES consumable_category (id),
  CONSTRAINT ck_consumable_stock CHECK (stock_qty >= 0),
  CONSTRAINT ck_consumable_threshold CHECK (warning_threshold >= 0),
  CONSTRAINT ck_consumable_status CHECK (status IN ('ACTIVE', 'DISABLED'))
) ENGINE = InnoDB COMMENT = '耗材表（当前库存为流水累计的冗余值，DC-22；有流水的耗材不能删除，DC-27 由外键 RESTRICT 保证）';

CREATE TABLE stock_transaction (
  id              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '流水ID',
  txn_no          VARCHAR(32) NOT NULL COMMENT '流水编号',
  consumable_id   BIGINT UNSIGNED NOT NULL COMMENT '耗材ID',
  txn_type        VARCHAR(16) NOT NULL COMMENT '类型：IN入库/OUT出库/IN_REVERSE入库冲销/OUT_REVERSE出库冲销',
  quantity        DECIMAL(12, 2) NOT NULL COMMENT '数量（DC-19 > 0，最多两位小数）',
  before_qty      DECIMAL(12, 2) NOT NULL COMMENT '变动前库存',
  after_qty       DECIMAL(12, 2) NOT NULL COMMENT '变动后库存',
  receiver_id     BIGINT UNSIGNED NULL COMMENT '领用人ID（出库时记录，学生或教师；入库时为空）',
  purpose         VARCHAR(255) NULL COMMENT '用途（出库时）',
  source          VARCHAR(255) NULL COMMENT '来源/供应商（入库时）',
  reservation_id  BIGINT UNSIGNED NULL COMMENT '关联预约ID（出库时可选）',
  reversed_txn_id BIGINT UNSIGNED NULL COMMENT '被冲销的原流水ID（冲销时必填；唯一，保证一条原流水最多被冲销一次，DC-23）',
  reverse_reason  VARCHAR(500) NULL COMMENT '冲销原因',
  operator_id     BIGINT UNSIGNED NOT NULL COMMENT '操作人ID（实验室管理员）',
  remark          VARCHAR(500) NULL COMMENT '备注',
  created_at      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '操作时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_stock_txn_no (txn_no),
  UNIQUE KEY uk_stock_txn_reversed (reversed_txn_id),
  KEY idx_stock_txn_consumable_time (consumable_id, created_at),
  KEY idx_stock_txn_type_time (txn_type, created_at),
  KEY idx_stock_txn_receiver (receiver_id),
  KEY idx_stock_txn_reservation (reservation_id),
  KEY idx_stock_txn_operator (operator_id),
  CONSTRAINT fk_stock_txn_consumable FOREIGN KEY (consumable_id) REFERENCES consumable (id),
  CONSTRAINT fk_stock_txn_receiver FOREIGN KEY (receiver_id) REFERENCES sys_user (id),
  CONSTRAINT fk_stock_txn_reservation FOREIGN KEY (reservation_id) REFERENCES reservation (id),
  CONSTRAINT fk_stock_txn_reversed FOREIGN KEY (reversed_txn_id) REFERENCES stock_transaction (id),
  CONSTRAINT fk_stock_txn_operator FOREIGN KEY (operator_id) REFERENCES sys_user (id),
  CONSTRAINT ck_stock_txn_type CHECK (txn_type IN ('IN', 'OUT', 'IN_REVERSE', 'OUT_REVERSE')),
  CONSTRAINT ck_stock_txn_qty CHECK (quantity > 0),
  CONSTRAINT ck_stock_txn_nonneg CHECK (before_qty >= 0 AND after_qty >= 0),
  CONSTRAINT ck_stock_txn_balance CHECK (
    (txn_type IN ('IN', 'OUT_REVERSE')  AND after_qty = before_qty + quantity) OR
    (txn_type IN ('OUT', 'IN_REVERSE')  AND after_qty = before_qty - quantity)
  ),
  CONSTRAINT ck_stock_txn_reverse_ref CHECK (
    (txn_type IN ('IN', 'OUT') AND reversed_txn_id IS NULL) OR
    (txn_type IN ('IN_REVERSE', 'OUT_REVERSE') AND reversed_txn_id IS NOT NULL)
  )
) ENGINE = InnoDB COMMENT = '耗材出入库流水表（只追加，DC-23 不允许修改或删除；录错通过冲销更正）';

CREATE TABLE stock_alert (
  id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '预警ID',
  consumable_id BIGINT UNSIGNED NOT NULL COMMENT '耗材ID',
  stock_qty     DECIMAL(12, 2) NOT NULL COMMENT '预警发生时的库存',
  threshold_qty DECIMAL(12, 2) NOT NULL COMMENT '预警发生时的阈值',
  status        VARCHAR(16) NOT NULL DEFAULT 'OPEN' COMMENT '状态：OPEN预警中/RESOLVED已解除',
  open_key      BIGINT UNSIGNED GENERATED ALWAYS AS (
                  CASE WHEN status = 'OPEN' THEN consumable_id ELSE NULL END
                ) STORED COMMENT '预警中唯一键：同一耗材至多一条 OPEN 记录',
  created_at    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '预警发生时间',
  resolved_at   DATETIME NULL COMMENT '解除时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_stock_alert_open (open_key),
  KEY idx_stock_alert_consumable (consumable_id, status),
  CONSTRAINT fk_stock_alert_consumable FOREIGN KEY (consumable_id) REFERENCES consumable (id),
  CONSTRAINT ck_stock_alert_status CHECK (status IN ('OPEN', 'RESOLVED'))
) ENGINE = InnoDB COMMENT = '库存预警记录表（可选的预警历史，由耗材变更触发器维护，与实时判断 stock_qty <= warning_threshold 保持一致）';

-- ---------------------------------------------------------------------
-- 5. 触发器
-- ---------------------------------------------------------------------

DELIMITER $$

-- 5.1 预约：新增。新预约只能是待审核（DC-09）；申请人只能是学生或教师；设备必须可用（DC-15）；
--     先锁定设备行，再按左闭右开区间检查重叠（DC-01、DC-02、DC-04）。
CREATE TRIGGER trg_reservation_bi BEFORE INSERT ON reservation
FOR EACH ROW
BEGIN
  DECLARE v_eq_status VARCHAR(16) DEFAULT NULL;
  DECLARE v_conflict  INT DEFAULT 0;

  IF NEW.status <> 'PENDING' THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '新提交的预约状态只能是待审核';
  END IF;

  IF NOT EXISTS (SELECT 1 FROM sys_user u JOIN sys_role r ON r.id = u.role_id
                 WHERE u.id = NEW.applicant_id AND r.role_code IN ('STUDENT', 'TEACHER')) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '预约申请人只能是学生或教师';
  END IF;

  -- 锁定设备行：同一设备上的预约写入被串行化；不同设备互不阻塞
  SELECT status INTO v_eq_status FROM equipment WHERE id = NEW.equipment_id FOR UPDATE;

  IF v_eq_status IS NULL THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '设备不存在';
  ELSEIF v_eq_status <> 'AVAILABLE' THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '设备当前不可预约（维修中、停用或报废）';
  END IF;

  -- 注意：触发器内不能对同一张表做锁定读（会报 ERROR 1442），这里是一致性读。
  -- 在 REPEATABLE READ 下，若本事务此前已做过普通查询，可能读到旧快照，
  -- 因此应用层必须按《约束与规则说明.md》的事务约定先锁定设备行并用锁定读检查冲突。
  SELECT COUNT(*) INTO v_conflict
    FROM reservation r
   WHERE r.equipment_id = NEW.equipment_id
     AND r.occupies = 1
     AND r.start_time < NEW.end_time
     AND r.end_time   > NEW.start_time;
  IF v_conflict > 0 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '预约冲突：该设备在所选时段已被预约';
  END IF;
END$$

-- 5.2 预约：修改。只允许 DC-10 列出的状态流转；设备、申请人、时间提交后不可改；
--     状态从非占用变为占用时重新检查冲突。
CREATE TRIGGER trg_reservation_bu BEFORE UPDATE ON reservation
FOR EACH ROW
BEGIN
  DECLARE v_conflict INT DEFAULT 0;
  DECLARE v_lock_id  BIGINT UNSIGNED DEFAULT NULL;

  IF NEW.equipment_id <> OLD.equipment_id OR NEW.applicant_id <> OLD.applicant_id
     OR NEW.start_time <> OLD.start_time OR NEW.end_time <> OLD.end_time THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '预约提交后不能修改设备、申请人或预约时间，请取消后重新预约';
  END IF;

  IF NEW.status <> OLD.status THEN
    IF NOT (
         (OLD.status = 'PENDING'  AND NEW.status IN ('APPROVED', 'REJECTED', 'CANCELLED'))
      OR (OLD.status = 'APPROVED' AND NEW.status IN ('CANCELLED', 'IN_USE', 'NO_SHOW'))
      OR (OLD.status = 'IN_USE'   AND NEW.status = 'COMPLETED')
    ) THEN
      SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '不允许的预约状态流转';
    END IF;

    -- 审核通过前防御性复查冲突（01 第 7.2 节第 5 条）
    IF OLD.status = 'PENDING' AND NEW.status = 'APPROVED' THEN
      SELECT id INTO v_lock_id FROM equipment WHERE id = NEW.equipment_id FOR UPDATE;
      SELECT COUNT(*) INTO v_conflict
        FROM reservation r
       WHERE r.equipment_id = NEW.equipment_id
         AND r.id <> OLD.id
         AND r.occupies = 1
         AND r.start_time < NEW.end_time
         AND r.end_time   > NEW.start_time;
      IF v_conflict > 0 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '预约冲突：该设备在所选时段已被其他预约占用';
      END IF;
    END IF;
  END IF;

  -- 正常流转不会从非占用变为占用；此处兜底
  IF NEW.occupies = 1 AND OLD.occupies = 0 THEN
    SELECT id INTO v_lock_id FROM equipment WHERE id = NEW.equipment_id FOR UPDATE;
    SELECT COUNT(*) INTO v_conflict
      FROM reservation r
     WHERE r.equipment_id = NEW.equipment_id
       AND r.id <> OLD.id
       AND r.occupies = 1
       AND r.start_time < NEW.end_time
       AND r.end_time   > NEW.start_time;
    IF v_conflict > 0 THEN
      SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '预约冲突：该设备在所选时段已被预约';
    END IF;
  END IF;

  -- 使用中、已完成必须有使用记录（DC-12）
  IF NEW.status = 'IN_USE' AND NOT EXISTS (SELECT 1 FROM usage_record WHERE reservation_id = NEW.id) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '登记开始使用时必须同时生成使用记录';
  END IF;
  IF NEW.status = 'COMPLETED' AND NOT EXISTS (
       SELECT 1 FROM usage_record WHERE reservation_id = NEW.id AND actual_end_time IS NOT NULL) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '登记结束使用时必须填写使用记录的实际结束时间';
  END IF;
END$$

-- 5.3 预约状态变更记录：自动写入，只追加
CREATE TRIGGER trg_reservation_ai AFTER INSERT ON reservation
FOR EACH ROW
BEGIN
  INSERT INTO reservation_status_log (reservation_id, from_status, to_status, operator_id, reason)
  VALUES (NEW.id, NULL, NEW.status, NEW.applicant_id, '提交预约');
END$$

CREATE TRIGGER trg_reservation_au AFTER UPDATE ON reservation
FOR EACH ROW
BEGIN
  IF NEW.status <> OLD.status THEN
    INSERT INTO reservation_status_log (reservation_id, from_status, to_status, operator_id, reason)
    VALUES (NEW.id, OLD.status, NEW.status,
            CASE NEW.status
              WHEN 'APPROVED'  THEN NEW.reviewer_id
              WHEN 'REJECTED'  THEN NEW.reviewer_id
              WHEN 'CANCELLED' THEN NEW.cancelled_by
              WHEN 'NO_SHOW'   THEN NEW.no_show_by
              WHEN 'IN_USE'    THEN (SELECT start_registered_by FROM usage_record WHERE reservation_id = NEW.id)
              WHEN 'COMPLETED' THEN (SELECT end_registered_by FROM usage_record WHERE reservation_id = NEW.id)
            END,
            CASE NEW.status
              WHEN 'APPROVED'  THEN NEW.review_comment
              WHEN 'REJECTED'  THEN NEW.review_comment
              WHEN 'CANCELLED' THEN NEW.cancel_reason
              WHEN 'NO_SHOW'   THEN NEW.no_show_note
            END);
  END IF;
END$$

CREATE TRIGGER trg_reservation_bd BEFORE DELETE ON reservation
FOR EACH ROW
BEGIN
  SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '预约记录不允许删除';
END$$

CREATE TRIGGER trg_rsl_bu BEFORE UPDATE ON reservation_status_log
FOR EACH ROW
BEGIN
  SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '预约状态变更记录不允许修改';
END$$

CREATE TRIGGER trg_rsl_bd BEFORE DELETE ON reservation_status_log
FOR EACH ROW
BEGIN
  SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '预约状态变更记录不允许删除';
END$$

-- 5.4 使用记录：只能对已通过的预约登记开始使用；设备与预约一致；登记人须为管理员；不允许删除
CREATE TRIGGER trg_usage_bi BEFORE INSERT ON usage_record
FOR EACH ROW
BEGIN
  DECLARE v_eq     BIGINT UNSIGNED DEFAULT NULL;
  DECLARE v_status VARCHAR(16) DEFAULT NULL;

  SELECT equipment_id, status INTO v_eq, v_status
    FROM reservation WHERE id = NEW.reservation_id FOR UPDATE;

  IF v_eq IS NULL THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '预约不存在';
  END IF;
  IF v_status <> 'APPROVED' THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '只有已通过的预约能登记开始使用';
  END IF;
  IF NEW.equipment_id <> v_eq THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '使用记录的设备必须与预约一致';
  END IF;
  IF NEW.actual_end_time IS NOT NULL THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '登记开始使用时不能填写实际结束时间';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM sys_user u JOIN sys_role r ON r.id = u.role_id
                 WHERE u.id = NEW.start_registered_by AND r.role_code = 'LAB_ADMIN') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '使用登记只能由实验室管理员操作';
  END IF;
END$$

CREATE TRIGGER trg_usage_bu BEFORE UPDATE ON usage_record
FOR EACH ROW
BEGIN
  IF NEW.reservation_id <> OLD.reservation_id OR NEW.equipment_id <> OLD.equipment_id THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '使用记录不能改挂到其他预约或设备';
  END IF;
  IF OLD.actual_end_time IS NOT NULL THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '已登记结束使用的使用记录不允许再修改';
  END IF;
END$$

CREATE TRIGGER trg_usage_bd BEFORE DELETE ON usage_record
FOR EACH ROW
BEGIN
  SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '使用记录不允许删除';
END$$

-- 5.5 耗材：库存只能由存储过程随流水修改；新建耗材初始库存必须为 0（DC-22）
CREATE TRIGGER trg_consumable_bi BEFORE INSERT ON consumable
FOR EACH ROW
BEGIN
  IF NEW.stock_qty <> 0 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '新建耗材初始库存必须为 0，请通过入库形成库存';
  END IF;
END$$

CREATE TRIGGER trg_consumable_bu BEFORE UPDATE ON consumable
FOR EACH ROW
BEGIN
  IF NEW.stock_qty <> OLD.stock_qty AND COALESCE(@lab_stock_proc, 0) <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '库存只能通过出入库（含冲销）存储过程变更';
  END IF;
END$$

-- 5.6 库存预警记录：与实时判断保持一致（启用 且 当前库存 <= 阈值）
CREATE TRIGGER trg_consumable_ai AFTER INSERT ON consumable
FOR EACH ROW
BEGIN
  IF NEW.status = 'ACTIVE' AND NEW.stock_qty <= NEW.warning_threshold THEN
    INSERT INTO stock_alert (consumable_id, stock_qty, threshold_qty, status)
    VALUES (NEW.id, NEW.stock_qty, NEW.warning_threshold, 'OPEN');
  END IF;
END$$

CREATE TRIGGER trg_consumable_au AFTER UPDATE ON consumable
FOR EACH ROW
BEGIN
  IF NEW.status = 'ACTIVE' AND NEW.stock_qty <= NEW.warning_threshold THEN
    IF NOT EXISTS (SELECT 1 FROM stock_alert WHERE consumable_id = NEW.id AND status = 'OPEN') THEN
      INSERT INTO stock_alert (consumable_id, stock_qty, threshold_qty, status)
      VALUES (NEW.id, NEW.stock_qty, NEW.warning_threshold, 'OPEN');
    END IF;
  ELSE
    UPDATE stock_alert
       SET status = 'RESOLVED', resolved_at = NOW()
     WHERE consumable_id = NEW.id AND status = 'OPEN';
  END IF;
END$$

-- 5.7 出入库流水：只追加（DC-23）
CREATE TRIGGER trg_stock_txn_bu BEFORE UPDATE ON stock_transaction
FOR EACH ROW
BEGIN
  SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '出入库流水不允许修改，录错请做冲销';
END$$

CREATE TRIGGER trg_stock_txn_bd BEFORE DELETE ON stock_transaction
FOR EACH ROW
BEGIN
  SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '出入库流水不允许删除，录错请做冲销';
END$$

-- ---------------------------------------------------------------------
-- 6. 存储过程
--    过程内部不 START/COMMIT：由调用方（后端 Service）开启事务并提交或回滚，
--    这样“状态变更 + 相关记录写入”可以作为一个事务（NFR-01）。
--    在客户端 autocommit=1 下直接 CALL 时，过程内每条语句各自提交；演示数据按此方式执行。
-- ---------------------------------------------------------------------

-- 6.1 提交预约：状态固定为 PENDING（DC-09），冲突由触发器拒绝
CREATE PROCEDURE sp_submit_reservation (
  IN  p_reservation_no VARCHAR(32),
  IN  p_equipment_id   BIGINT UNSIGNED,
  IN  p_applicant_id   BIGINT UNSIGNED,
  IN  p_start_time     DATETIME,
  IN  p_end_time       DATETIME,
  IN  p_purpose        VARCHAR(500),
  OUT p_reservation_id BIGINT UNSIGNED
)
BEGIN
  INSERT INTO reservation (reservation_no, equipment_id, applicant_id, start_time, end_time, purpose, status)
  VALUES (p_reservation_no, p_equipment_id, p_applicant_id, p_start_time, p_end_time, p_purpose, 'PENDING');
  SET p_reservation_id = LAST_INSERT_ID();
END$$

-- 6.2 审核预约：p_action = APPROVE / REJECT。条件更新（DC-07）：只有仍为 PENDING 才更新。
--     驳回必须填写原因（DC-11）。通过后仍占用；驳回后释放。
CREATE PROCEDURE sp_audit_reservation (
  IN p_reservation_id BIGINT UNSIGNED,
  IN p_auditor_id     BIGINT UNSIGNED,
  IN p_action         VARCHAR(16),
  IN p_comment        VARCHAR(500)
)
BEGIN
  IF p_action NOT IN ('APPROVE', 'REJECT') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '审核动作只能是 APPROVE 或 REJECT';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM sys_user u JOIN sys_role r ON r.id = u.role_id
                 WHERE u.id = p_auditor_id AND r.role_code = 'LAB_ADMIN') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '只有实验室管理员可以审核预约';
  END IF;
  IF p_action = 'REJECT' AND (p_comment IS NULL OR CHAR_LENGTH(TRIM(p_comment)) = 0) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '驳回必须填写驳回原因';
  END IF;
  IF p_action = 'APPROVE' AND EXISTS (
       SELECT 1 FROM reservation WHERE id = p_reservation_id AND status = 'PENDING' AND start_time <= NOW()) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '预约已到开始时刻仍未审核，不能通过，只能驳回';
  END IF;

  UPDATE reservation
     SET status = IF(p_action = 'APPROVE', 'APPROVED', 'REJECTED'),
         reviewer_id = p_auditor_id,
         reviewed_at = NOW(),
         review_comment = p_comment
   WHERE id = p_reservation_id
     AND status = 'PENDING';
  IF ROW_COUNT() = 0 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '预约不存在或已不是待审核状态，请刷新';
  END IF;
END$$

-- 6.3 取消预约：申请人取消本人预约，或管理员取消。条件更新。
--     管理员取消必须填写原因（DC-11）；申请人取消“已通过”的预约须在开始时刻之前（A23）。
CREATE PROCEDURE sp_cancel_reservation (
  IN p_reservation_id BIGINT UNSIGNED,
  IN p_operator_id    BIGINT UNSIGNED,
  IN p_reason         VARCHAR(500)
)
BEGIN
  DECLARE v_status    VARCHAR(16) DEFAULT NULL;
  DECLARE v_applicant BIGINT UNSIGNED DEFAULT NULL;
  DECLARE v_start     DATETIME DEFAULT NULL;
  DECLARE v_is_admin  INT DEFAULT 0;
  DECLARE v_found     INT DEFAULT 1;
  DECLARE CONTINUE HANDLER FOR NOT FOUND SET v_found = 0;

  SELECT status, applicant_id, start_time INTO v_status, v_applicant, v_start
    FROM reservation WHERE id = p_reservation_id FOR UPDATE;
  IF v_found = 0 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '预约不存在';
  END IF;

  SELECT COUNT(*) INTO v_is_admin FROM sys_user u JOIN sys_role r ON r.id = u.role_id
   WHERE u.id = p_operator_id AND r.role_code = 'LAB_ADMIN';

  IF v_is_admin = 0 AND p_operator_id <> v_applicant THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '只能取消本人的预约';
  END IF;
  IF v_status NOT IN ('PENDING', 'APPROVED') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '只有待审核或已通过的预约可以取消';
  END IF;
  IF v_is_admin = 1 AND (p_reason IS NULL OR CHAR_LENGTH(TRIM(p_reason)) = 0) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '管理员取消预约必须填写取消原因';
  END IF;
  IF v_is_admin = 0 AND v_status = 'APPROVED' AND NOW() >= v_start THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '已通过的预约在开始时刻之后不能自行取消，请联系管理员';
  END IF;

  UPDATE reservation
     SET status = 'CANCELLED', cancelled_by = p_operator_id, cancelled_at = NOW(), cancel_reason = p_reason
   WHERE id = p_reservation_id
     AND status = v_status;
  IF ROW_COUNT() = 0 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '预约状态已变化，请刷新';
  END IF;
END$$

-- 6.4 登记开始使用：已通过 → 使用中，并生成使用记录（DC-12）
CREATE PROCEDURE sp_start_usage (
  IN p_reservation_id    BIGINT UNSIGNED,
  IN p_actual_user_id    BIGINT UNSIGNED,
  IN p_actual_start_time DATETIME,
  IN p_condition_before  VARCHAR(16),
  IN p_condition_note    VARCHAR(500),
  IN p_registered_by     BIGINT UNSIGNED,
  IN p_remark            VARCHAR(500)
)
BEGIN
  DECLARE v_status VARCHAR(16) DEFAULT NULL;
  DECLARE v_eq     BIGINT UNSIGNED DEFAULT NULL;
  DECLARE v_applicant BIGINT UNSIGNED DEFAULT NULL;
  DECLARE v_found  INT DEFAULT 1;
  DECLARE CONTINUE HANDLER FOR NOT FOUND SET v_found = 0;

  SELECT status, equipment_id, applicant_id INTO v_status, v_eq, v_applicant
    FROM reservation WHERE id = p_reservation_id FOR UPDATE;
  IF v_found = 0 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '预约不存在';
  ELSEIF v_status <> 'APPROVED' THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '只有已通过的预约能登记开始使用';
  END IF;

  INSERT INTO usage_record (reservation_id, equipment_id, actual_user_id, actual_start_time,
                            condition_before, condition_note, start_registered_by, remark)
  VALUES (p_reservation_id, v_eq, COALESCE(p_actual_user_id, v_applicant), COALESCE(p_actual_start_time, NOW()),
          COALESCE(p_condition_before, 'NORMAL'), p_condition_note, p_registered_by, p_remark);

  UPDATE reservation SET status = 'IN_USE'
   WHERE id = p_reservation_id AND status = 'APPROVED';
  IF ROW_COUNT() = 0 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '预约状态已变化，请刷新';
  END IF;
END$$

-- 6.5 登记结束使用：使用中 → 已完成
CREATE PROCEDURE sp_finish_usage (
  IN p_reservation_id  BIGINT UNSIGNED,
  IN p_actual_end_time DATETIME,
  IN p_condition_after VARCHAR(16),
  IN p_condition_note  VARCHAR(500),
  IN p_registered_by   BIGINT UNSIGNED,
  IN p_remark          VARCHAR(500)
)
BEGIN
  DECLARE v_end DATETIME;
  SET v_end = COALESCE(p_actual_end_time, NOW());
  IF v_end > NOW() THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '实际结束时间不能晚于当前时刻';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM reservation WHERE id = p_reservation_id AND status = 'IN_USE') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '只有使用中的预约能登记结束使用';
  END IF;

  UPDATE usage_record
     SET actual_end_time = v_end,
         condition_after = COALESCE(p_condition_after, 'NORMAL'),
         condition_note = COALESCE(p_condition_note, condition_note),
         end_registered_by = p_registered_by,
         end_registered_at = NOW(),
         remark = COALESCE(p_remark, remark)
   WHERE reservation_id = p_reservation_id AND actual_end_time IS NULL;
  IF ROW_COUNT() = 0 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '使用记录不存在或已登记结束';
  END IF;

  UPDATE reservation SET status = 'COMPLETED'
   WHERE id = p_reservation_id AND status = 'IN_USE';
  IF ROW_COUNT() = 0 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '预约状态已变化，请刷新';
  END IF;
END$$

-- 6.6 登记爽约：已通过 → 爽约（是否超过开始时刻 30 分钟由应用层判断，A9）
CREATE PROCEDURE sp_mark_no_show (
  IN p_reservation_id BIGINT UNSIGNED,
  IN p_operator_id    BIGINT UNSIGNED,
  IN p_note           VARCHAR(500)
)
BEGIN
  IF NOT EXISTS (SELECT 1 FROM sys_user u JOIN sys_role r ON r.id = u.role_id
                 WHERE u.id = p_operator_id AND r.role_code = 'LAB_ADMIN') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '只有实验室管理员可以登记爽约';
  END IF;
  UPDATE reservation
     SET status = 'NO_SHOW', no_show_by = p_operator_id, no_show_at = NOW(), no_show_note = p_note
   WHERE id = p_reservation_id AND status = 'APPROVED';
  IF ROW_COUNT() = 0 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '只有已通过的预约可以登记爽约';
  END IF;
END$$

-- 6.7 库存变更核心：锁定耗材行 → 计算并校验 → 更新库存 → 写流水（同一事务，DC-20、DC-21）
CREATE PROCEDURE sp_apply_stock_change (
  IN p_txn_no          VARCHAR(32),
  IN p_consumable_id   BIGINT UNSIGNED,
  IN p_txn_type        VARCHAR(16),
  IN p_quantity        DECIMAL(12, 2),
  IN p_operator_id     BIGINT UNSIGNED,
  IN p_receiver_id     BIGINT UNSIGNED,
  IN p_purpose         VARCHAR(255),
  IN p_source          VARCHAR(255),
  IN p_reservation_id  BIGINT UNSIGNED,
  IN p_reversed_txn_id BIGINT UNSIGNED,
  IN p_reverse_reason  VARCHAR(500),
  IN p_remark          VARCHAR(500),
  OUT p_after_qty      DECIMAL(12, 2)
)
BEGIN
  DECLARE v_before DECIMAL(12, 2) DEFAULT NULL;
  DECLARE v_after  DECIMAL(12, 2) DEFAULT NULL;
  DECLARE v_status VARCHAR(16) DEFAULT NULL;
  DECLARE v_found  INT DEFAULT 1;
  DECLARE CONTINUE HANDLER FOR NOT FOUND SET v_found = 0;
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    SET @lab_stock_proc = 0;
    RESIGNAL;
  END;

  IF p_quantity IS NULL OR p_quantity <= 0 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '数量必须大于 0';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM sys_user u JOIN sys_role r ON r.id = u.role_id
                 WHERE u.id = p_operator_id AND r.role_code = 'LAB_ADMIN') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '只有实验室管理员可以办理出入库和冲销';
  END IF;

  -- 锁定耗材行：同一耗材的库存变更串行化
  SELECT stock_qty, status INTO v_before, v_status
    FROM consumable WHERE id = p_consumable_id FOR UPDATE;
  IF v_found = 0 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '耗材不存在';
  END IF;
  IF v_status <> 'ACTIVE' AND p_txn_type IN ('IN', 'OUT') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '耗材已停用，不能入库或出库';
  END IF;

  IF p_txn_type IN ('IN', 'OUT_REVERSE') THEN
    SET v_after = v_before + p_quantity;
  ELSE
    IF v_before < p_quantity THEN
      SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '库存不足，操作后库存不能为负';
    END IF;
    SET v_after = v_before - p_quantity;
  END IF;

  SET @lab_stock_proc = 1;
  UPDATE consumable SET stock_qty = v_after WHERE id = p_consumable_id;
  SET @lab_stock_proc = 0;

  INSERT INTO stock_transaction (txn_no, consumable_id, txn_type, quantity, before_qty, after_qty,
                                 receiver_id, purpose, source, reservation_id,
                                 reversed_txn_id, reverse_reason, operator_id, remark)
  VALUES (p_txn_no, p_consumable_id, p_txn_type, p_quantity, v_before, v_after,
          p_receiver_id, p_purpose, p_source, p_reservation_id,
          p_reversed_txn_id, p_reverse_reason, p_operator_id, p_remark);
  SET p_after_qty = v_after;
END$$

-- 6.8 入库
CREATE PROCEDURE sp_stock_in (
  IN p_txn_no VARCHAR(32), IN p_consumable_id BIGINT UNSIGNED, IN p_quantity DECIMAL(12, 2),
  IN p_operator_id BIGINT UNSIGNED, IN p_source VARCHAR(255), IN p_remark VARCHAR(500),
  OUT p_after_qty DECIMAL(12, 2)
)
BEGIN
  CALL sp_apply_stock_change(p_txn_no, p_consumable_id, 'IN', p_quantity, p_operator_id,
                             NULL, NULL, p_source, NULL, NULL, NULL, p_remark, p_after_qty);
END$$

-- 6.9 出库（领用人须为学生或教师；可关联预约）
CREATE PROCEDURE sp_stock_out (
  IN p_txn_no VARCHAR(32), IN p_consumable_id BIGINT UNSIGNED, IN p_quantity DECIMAL(12, 2),
  IN p_operator_id BIGINT UNSIGNED, IN p_receiver_id BIGINT UNSIGNED,
  IN p_purpose VARCHAR(255), IN p_reservation_id BIGINT UNSIGNED, IN p_remark VARCHAR(500),
  OUT p_after_qty DECIMAL(12, 2)
)
BEGIN
  IF p_receiver_id IS NULL OR NOT EXISTS (
       SELECT 1 FROM sys_user u JOIN sys_role r ON r.id = u.role_id
        WHERE u.id = p_receiver_id AND r.role_code IN ('STUDENT', 'TEACHER')) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '出库必须登记领用人，且领用人须为学生或教师';
  END IF;
  CALL sp_apply_stock_change(p_txn_no, p_consumable_id, 'OUT', p_quantity, p_operator_id,
                             p_receiver_id, p_purpose, NULL, p_reservation_id, NULL, NULL, p_remark, p_after_qty);
END$$

-- 6.10 冲销：对一条入库或出库流水生成反向流水，数量与原流水相同，原流水不变。
--      一条原流水最多冲销一次；冲销流水不能再被冲销；冲销入库后库存不得为负（DC-23、DC-24）。
CREATE PROCEDURE sp_stock_reverse (
  IN p_txn_no          VARCHAR(32),
  IN p_original_txn_id BIGINT UNSIGNED,
  IN p_operator_id     BIGINT UNSIGNED,
  IN p_reason          VARCHAR(500),
  OUT p_after_qty      DECIMAL(12, 2)
)
BEGIN
  DECLARE v_cid   BIGINT UNSIGNED DEFAULT NULL;
  DECLARE v_type  VARCHAR(16) DEFAULT NULL;
  DECLARE v_qty   DECIMAL(12, 2) DEFAULT NULL;
  DECLARE v_found INT DEFAULT 1;
  DECLARE CONTINUE HANDLER FOR NOT FOUND SET v_found = 0;

  SELECT consumable_id, txn_type, quantity INTO v_cid, v_type, v_qty
    FROM stock_transaction WHERE id = p_original_txn_id;
  IF v_found = 0 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '原流水不存在';
  END IF;
  IF v_type NOT IN ('IN', 'OUT') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '冲销流水不能再被冲销';
  END IF;
  IF EXISTS (SELECT 1 FROM stock_transaction WHERE reversed_txn_id = p_original_txn_id) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '该流水已被冲销，不能重复冲销';
  END IF;
  IF p_reason IS NULL OR CHAR_LENGTH(TRIM(p_reason)) = 0 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '冲销必须填写原因';
  END IF;

  CALL sp_apply_stock_change(p_txn_no, v_cid, IF(v_type = 'IN', 'IN_REVERSE', 'OUT_REVERSE'), v_qty,
                             p_operator_id, NULL, NULL, NULL, NULL,
                             p_original_txn_id, p_reason, NULL, p_after_qty);
END$$

DELIMITER ;

-- ---------------------------------------------------------------------
-- 7. 统计与查询视图
-- ---------------------------------------------------------------------

-- 7.1 已登记结束的使用记录（利用率分子的基础数据；跨统计边界的截取由查询按日期范围处理）
CREATE OR REPLACE VIEW v_usage_finished AS
SELECT ur.id AS usage_record_id, ur.equipment_id, ur.reservation_id, ur.actual_user_id,
       ur.actual_start_time, ur.actual_end_time,
       TIMESTAMPDIFF(MINUTE, ur.actual_start_time, ur.actual_end_time) AS used_minutes
  FROM usage_record ur
  JOIN reservation r ON r.id = ur.reservation_id
 WHERE ur.actual_end_time IS NOT NULL AND r.status = 'COMPLETED';

-- 7.2 爽约预约（爽约次数统计）
CREATE OR REPLACE VIEW v_no_show AS
SELECT r.id AS reservation_id, r.equipment_id, r.applicant_id, r.start_time, r.end_time, r.no_show_at
  FROM reservation r
 WHERE r.status = 'NO_SHOW';

-- 7.3 耗材消耗基础数据：出库为正，出库冲销为负，按操作时间统计
CREATE OR REPLACE VIEW v_consumable_consumption_detail AS
SELECT t.id AS txn_id, t.consumable_id, c.consumable_code, c.consumable_name, c.unit,
       t.txn_type, t.quantity,
       CASE WHEN t.txn_type = 'OUT' THEN t.quantity ELSE -t.quantity END AS consumption_qty,
       t.receiver_id, ru.role_id AS receiver_role_id, t.created_at
  FROM stock_transaction t
  JOIN consumable c ON c.id = t.consumable_id
  LEFT JOIN stock_transaction o ON o.id = t.reversed_txn_id
  LEFT JOIN sys_user ru ON ru.id = COALESCE(t.receiver_id, o.receiver_id)
 WHERE t.txn_type = 'OUT'
    OR (t.txn_type = 'OUT_REVERSE');

-- 7.4 当前预警耗材（实时判断：启用 且 当前库存 <= 阈值）
CREATE OR REPLACE VIEW v_stock_warning AS
SELECT c.id AS consumable_id, c.consumable_code, c.consumable_name, c.unit,
       c.stock_qty, c.warning_threshold, c.warning_threshold - c.stock_qty AS shortage,
       a.id AS alert_id, a.created_at AS alert_since
  FROM consumable c
  LEFT JOIN stock_alert a ON a.consumable_id = c.id AND a.status = 'OPEN'
 WHERE c.status = 'ACTIVE' AND c.stock_qty <= c.warning_threshold;

-- 7.5 库存与流水核对（DC-22）：stock_qty 应等于 ledger_qty
CREATE OR REPLACE VIEW v_stock_reconciliation AS
SELECT c.id AS consumable_id, c.consumable_code, c.stock_qty,
       COALESCE(SUM(CASE WHEN t.txn_type IN ('IN', 'OUT_REVERSE') THEN t.quantity
                         WHEN t.txn_type IN ('OUT', 'IN_REVERSE') THEN -t.quantity END), 0) AS ledger_qty
  FROM consumable c
  LEFT JOIN stock_transaction t ON t.consumable_id = c.id
 GROUP BY c.id, c.consumable_code, c.stock_qty;

-- ---------------------------------------------------------------------
-- 8. 基础数据：角色、权限、角色权限（系统运行必需，非演示数据）
--    依据 04-系统总体设计.md 第 3.2 节角色-功能矩阵
-- ---------------------------------------------------------------------

INSERT INTO sys_role (role_code, role_name, description) VALUES
  ('STUDENT',   '学生',         '提交预约、查看和取消本人预约、查看本人使用记录、查看耗材目录与库存、查看本人领用记录'),
  ('TEACHER',   '教师',         '与学生相同，另可只读查看设备利用率与耗材消耗统计'),
  ('LAB_ADMIN', '实验室管理员', '设备维护、预约审核与取消、使用登记、耗材与出入库、冲销、预警、统计、用户管理；不提交预约');

INSERT INTO sys_permission (perm_code, perm_name, module) VALUES
  ('equipment:view',         '查看设备与占用时段',   '设备'),
  ('equipment:manage',       '维护设备信息与状态',   '设备'),
  ('reservation:apply',      '提交预约申请',         '预约'),
  ('reservation:view_own',   '查看本人预约',         '预约'),
  ('reservation:cancel_own', '取消本人预约',         '预约'),
  ('reservation:view_all',   '查看全部预约',         '预约'),
  ('reservation:audit',      '审核预约',             '预约'),
  ('reservation:cancel_all', '取消他人预约',         '预约'),
  ('usage:view_own',         '查看本人使用记录',     '使用登记'),
  ('usage:register',         '使用登记与爽约登记',   '使用登记'),
  ('usage:view_all',         '查看全部使用记录',     '使用登记'),
  ('consumable:view',        '查看耗材目录与库存',   '耗材'),
  ('consumable:manage',      '维护耗材信息与阈值',   '耗材'),
  ('stock:in',               '耗材入库',             '耗材'),
  ('stock:out',              '耗材出库',             '耗材'),
  ('stock:reverse',          '出入库冲销',           '耗材'),
  ('stock:txn_view_own',     '查看本人领用的出库记录', '耗材'),
  ('stock:txn_view_all',     '查看出入库流水',       '耗材'),
  ('stock:alert',            '查看库存预警',         '耗材'),
  ('stats:view',             '查看统计分析',         '统计'),
  ('user:manage',            '用户管理',             '系统');

-- 学生
INSERT INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id FROM sys_role r JOIN sys_permission p
 WHERE r.role_code = 'STUDENT'
   AND p.perm_code IN ('equipment:view', 'reservation:apply', 'reservation:view_own', 'reservation:cancel_own',
                       'usage:view_own', 'consumable:view', 'stock:txn_view_own');

-- 教师：学生的全部权限 + 只读统计 stats:view
INSERT INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id FROM sys_role r JOIN sys_permission p
 WHERE r.role_code = 'TEACHER'
   AND p.perm_code IN ('equipment:view', 'reservation:apply', 'reservation:view_own', 'reservation:cancel_own',
                       'usage:view_own', 'consumable:view', 'stock:txn_view_own', 'stats:view');

-- 实验室管理员：不含 reservation:apply
INSERT INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id FROM sys_role r JOIN sys_permission p
 WHERE r.role_code = 'LAB_ADMIN'
   AND p.perm_code IN ('equipment:view', 'equipment:manage',
                       'reservation:view_all', 'reservation:audit', 'reservation:cancel_all',
                       'usage:register', 'usage:view_all',
                       'consumable:view', 'consumable:manage', 'stock:in', 'stock:out', 'stock:reverse',
                       'stock:txn_view_all', 'stock:alert', 'stats:view', 'user:manage');
