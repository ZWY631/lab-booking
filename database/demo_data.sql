-- =====================================================================
-- 【演示数据】实验室设备预约与耗材管理系统（定稿 V1.0）
-- 注意：本文件全部为演示/测试用数据，不是真实数据，正式部署时不要导入。
-- 前置：先执行 schema.sql（其中已包含角色、权限及角色权限基础数据）。
-- 演示账号的 password_hash 均为占位字符串，不能用于真实登录；后端接入时应替换为 BCrypt 哈希。
-- 预约日期使用 2027-01-04 ～ 2027-01-08（相对脚本编写日 2026-12-27 为未来日期）。
-- 执行方式：mysql -u root -p --default-character-set=utf8mb4 lab_booking < demo_data.sql
-- =====================================================================

USE lab_booking;
SET NAMES utf8mb4;

INSERT INTO department (id, dept_code, dept_name) VALUES
  (1, 'CS', '计算机学院'),
  (2, 'EE', '电子信息学院');

INSERT INTO sys_user (id, username, user_no, password_hash, real_name, role_id, department_id, phone) VALUES
  (1, 'admin01',  'A0001',   '{DEMO}not-a-real-hash', '王管理', (SELECT id FROM sys_role WHERE role_code = 'LAB_ADMIN'), 1, '13800000001'),
  (2, 'admin02',  'A0002',   '{DEMO}not-a-real-hash', '李管理', (SELECT id FROM sys_role WHERE role_code = 'LAB_ADMIN'), 2, '13800000002'),
  (3, 'T2026001', 'T2026001','{DEMO}not-a-real-hash', '张老师', (SELECT id FROM sys_role WHERE role_code = 'TEACHER'),   1, '13800000003'),
  (4, 'S2026001', 'S2026001','{DEMO}not-a-real-hash', '赵同学', (SELECT id FROM sys_role WHERE role_code = 'STUDENT'),   1, '13800000004'),
  (5, 'S2026002', 'S2026002','{DEMO}not-a-real-hash', '钱同学', (SELECT id FROM sys_role WHERE role_code = 'STUDENT'),   1, '13800000005');

INSERT INTO laboratory (id, lab_code, lab_name, location, department_id) VALUES
  (1, 'LAB-A101', '计算机网络实验室', '实验楼A101', 1),
  (2, 'LAB-B203', '电子电路实验室',   '实验楼B203', 2);

INSERT INTO equipment (id, equipment_code, equipment_name, model, lab_id, location, status, daily_open_hours) VALUES
  (1, 'EQ-0001', '路由器',     'AR1220',   1, 'A101-机柜1', 'AVAILABLE',   14),
  (2, 'EQ-0002', '交换机',     'S5720',    1, 'A101-机柜2', 'AVAILABLE',   14),
  (3, 'EQ-0003', '数字示波器', 'DS1102E',  2, 'B203-台3',   'AVAILABLE',   14),
  (4, 'EQ-0004', '信号发生器', 'DG1022',   2, 'B203-台4',   'MAINTENANCE', 14),
  (5, 'EQ-0005', '台式计算机', 'OptiPlex', 1, 'A101-工位5', 'AVAILABLE',   12);

-- 预约：全部经存储过程提交，初始状态为待审核
CALL sp_submit_reservation('R20270104001', 1, 4, '2027-01-04 08:00:00', '2027-01-04 10:00:00', '网络实验课程', @r1);
CALL sp_submit_reservation('R20270104002', 1, 3, '2027-01-04 10:00:00', '2027-01-04 11:30:00', '科研测试（与上一条首尾相接）', @r2);
CALL sp_submit_reservation('R20270104003', 2, 5, '2027-01-04 14:00:00', '2027-01-04 15:30:00', '交换配置练习', @r3);
CALL sp_submit_reservation('R20270105001', 3, 4, '2027-01-05 08:00:00', '2027-01-05 11:30:00', '电路测量', @r4);
CALL sp_submit_reservation('R20270105002', 5, 5, '2027-01-05 14:00:00', '2027-01-05 15:30:00', '程序调试', @r5);
CALL sp_submit_reservation('R20270106001', 5, 3, '2027-01-06 19:00:00', '2027-01-06 20:30:00', '课程设计辅导', @r6);

-- 审核、取消
CALL sp_audit_reservation(@r1, 1, 'APPROVE', '同意');
CALL sp_audit_reservation(@r3, 1, 'APPROVE', '同意');
CALL sp_audit_reservation(@r4, 2, 'REJECT',  '该时段实验室另有安排');
CALL sp_cancel_reservation(@r5, 5, NULL);          -- 申请人取消本人待审核预约，原因可不填
CALL sp_cancel_reservation(@r6, 1, '设备临时调配'); -- 管理员取消，须填原因

-- 使用登记：@r1 开始使用后结束使用
CALL sp_start_usage(@r1, 4, NOW(), 'NORMAL', NULL, 1, '演示：开始使用');
CALL sp_finish_usage(@r1, NOW(), 'NORMAL', NULL, 1, '演示：结束使用');

-- 耗材（初始库存必须为 0，通过入库形成）
INSERT INTO consumable_category (id, category_name) VALUES (1, '电子元器件'), (2, '网线与接头'), (3, '化学试剂');

INSERT INTO consumable (id, consumable_code, consumable_name, specification, unit, category_id, location, warning_threshold) VALUES
  (1, 'CM-0001', '网线',     '超五类 305m/箱', '箱', 2, 'A101-耗材柜', 2),
  (2, 'CM-0002', '水晶头',   'RJ45',          '盒', 2, 'A101-耗材柜', 3),
  (3, 'CM-0003', '面包板',   '830孔',         '块', 1, 'B203-耗材柜', 5),
  (4, 'CM-0004', '无水乙醇', '500ml/瓶',      '瓶', 3, 'B203-试剂柜', 2);

CALL sp_stock_in('IN20270101001', 1, 10, 1, '演示供应商', '初始入库（演示）', @q);
CALL sp_stock_in('IN20270101002', 2, 20, 1, '演示供应商', '初始入库（演示）', @q);
CALL sp_stock_in('IN20270101003', 3,  6, 2, '演示供应商', '初始入库（演示）', @q);
CALL sp_stock_in('IN20270101004', 4,  5, 2, '演示供应商', '初始入库（演示）', @q);

CALL sp_stock_out('OUT20270104001', 2, 18, 1, 4, '实验领用', @r1, '演示出库', @q);  -- 水晶头剩 2 <= 阈值 3，进入预警
CALL sp_stock_out('OUT20270104002', 3,  1, 2, 5, '实验领用', NULL, '演示出库', @q);

-- 冲销演示：OUT20270104002 登记错误，冲销后库存恢复
CALL sp_stock_reverse('RV20270104001', (SELECT id FROM stock_transaction WHERE txn_no = 'OUT20270104002'), 2, '领用数量登记错误（演示）', @q);
