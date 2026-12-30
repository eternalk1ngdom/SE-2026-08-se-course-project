-- =====================================================================
-- 面向银发群体的复诊事项协同办理智能体 - 数据库初始化与模拟演示数据
-- 数据库版本：MySQL 8.0+
-- 说明：本脚本可重复执行（幂等重建库表），含 8 张核心业务表及演示数据
-- =====================================================================

CREATE DATABASE IF NOT EXISTS `silver_followup`
  DEFAULT CHARACTER SET utf8mb4
  DEFAULT COLLATE utf8mb4_0900_ai_ci;

USE `silver_followup`;

SET FOREIGN_KEY_CHECKS = 0;

DROP TABLE IF EXISTS `family_notification`;
DROP TABLE IF EXISTS `user_schedule`;
DROP TABLE IF EXISTS `followup_task`;
DROP TABLE IF EXISTS `appointment_slot`;
DROP TABLE IF EXISTS `hospital_alias`;
DROP TABLE IF EXISTS `hospital_dept`;
DROP TABLE IF EXISTS `family_auth`;
DROP TABLE IF EXISTS `sys_user`;

SET FOREIGN_KEY_CHECKS = 1;

-- 1. 用户表（老人与家属）
CREATE TABLE `sys_user` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '用户主键ID',
  `username` VARCHAR(64) NOT NULL COMMENT '登录账号（唯一）',
  `password_hash` VARCHAR(128) NOT NULL COMMENT '密码摘要（演示环境支持明文或哈希校验）',
  `role` ENUM('ELDER', 'FAMILY') NOT NULL COMMENT '角色：ELDER-老年用户，FAMILY-家属用户',
  `real_name` VARCHAR(64) NOT NULL COMMENT '真实姓名',
  `phone` VARCHAR(32) DEFAULT NULL COMMENT '模拟联系电话',
  `home_address` VARCHAR(255) DEFAULT NULL COMMENT '老人模拟家庭住址（用于出行规划）',
  `default_transport` VARCHAR(32) DEFAULT '打车' COMMENT '常用交通方式：打车/公交/地铁/步行',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_sys_user_username` (`username`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='系统用户表（老年用户与家属）';

-- 2. 老人-家属授权关系表（支撑模板 FR-01 / TC-01 与权限安全验证）
CREATE TABLE `family_auth` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '授权记录主键ID',
  `elder_id` BIGINT NOT NULL COMMENT '老年用户ID',
  `family_id` BIGINT NOT NULL COMMENT '家属用户ID',
  `relation` VARCHAR(32) NOT NULL COMMENT '亲属关系（如：女儿、儿子）',
  `auth_status` ENUM('ACTIVE', 'REVOKED') NOT NULL DEFAULT 'ACTIVE' COMMENT '授权状态：ACTIVE-已授权，REVOKED-已撤销',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_elder_family` (`elder_id`, `family_id`),
  CONSTRAINT `fk_family_auth_elder` FOREIGN KEY (`elder_id`) REFERENCES `sys_user` (`id`),
  CONSTRAINT `fk_family_auth_family` FOREIGN KEY (`family_id`) REFERENCES `sys_user` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='老人对家属的查看与协同授权表';

-- 3. 模拟医院与科室字典表
CREATE TABLE `hospital_dept` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '医院科室组合ID',
  `hospital_name` VARCHAR(128) NOT NULL COMMENT '标准医院名称',
  `dept_name` VARCHAR(64) NOT NULL COMMENT '标准科室名称',
  `hospital_address` VARCHAR(255) NOT NULL COMMENT '医院模拟地址',
  `required_materials` JSON NOT NULL COMMENT '该科室复诊必备材料清单（JSON数组）',
  `travel_base_min` INT NOT NULL DEFAULT 30 COMMENT '模拟基础车程（分钟）',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_hospital_dept` (`hospital_name`, `dept_name`),
  CONSTRAINT `chk_travel_base_min` CHECK (`travel_base_min` > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='模拟医院科室与复诊材料字典表';

-- 4. 口语别名与常见症状映射表（解决用户输入与数据库不完全匹配问题）
CREATE TABLE `hospital_alias` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '别名映射主键ID',
  `keyword` VARCHAR(64) NOT NULL COMMENT '老人常用口语词（如：一院、看心脏、查血压）',
  `target_type` ENUM('HOSPITAL', 'DEPT') NOT NULL COMMENT '映射目标类型：HOSPITAL-医院，DEPT-科室',
  `standard_name` VARCHAR(128) NOT NULL COMMENT '对应的标准医院名或标准科室名',
  PRIMARY KEY (`id`),
  KEY `idx_alias_keyword` (`keyword`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='口语别名与症状到标准医院/科室的映射表';

-- 5. 模拟医院号源排班表
CREATE TABLE `appointment_slot` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '号源时段主键ID',
  `hospital_dept_id` BIGINT NOT NULL COMMENT '所属医院科室ID',
  `slot_date` DATE NOT NULL COMMENT '可预约日期',
  `time_period` ENUM('MORNING', 'AFTERNOON') NOT NULL COMMENT '时段：MORNING-上午(09:00)，AFTERNOON-下午(14:30)',
  `visit_time_label` VARCHAR(32) NOT NULL COMMENT '具体就诊时间展示（如 09:00-09:30）',
  `remaining_count` INT NOT NULL DEFAULT 5 COMMENT '剩余号源数',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_dept_date_period` (`hospital_dept_id`, `slot_date`, `time_period`),
  CONSTRAINT `chk_remaining_non_negative` CHECK (`remaining_count` >= 0),
  CONSTRAINT `fk_slot_hospital_dept` FOREIGN KEY (`hospital_dept_id`) REFERENCES `hospital_dept` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='模拟医院复诊号源排班表';

-- 6. 复诊协同任务主表
CREATE TABLE `followup_task` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '复诊任务主键ID',
  `session_id` VARCHAR(64) NOT NULL COMMENT '智能体对话会话ID',
  `elder_id` BIGINT NOT NULL COMMENT '老年用户ID',
  `hospital_dept_id` BIGINT DEFAULT NULL COMMENT '目标医院科室ID',
  `slot_id` BIGINT DEFAULT NULL COMMENT '选定的号源时段ID',
  `expected_date` DATE DEFAULT NULL COMMENT '老人期望复诊日期',
  `accept_other_date` TINYINT(1) DEFAULT NULL COMMENT '是否接受其他日期：1-是，0-否',
  `need_accompany` TINYINT(1) DEFAULT NULL COMMENT '是否需要家属陪同：1-是，0-否',
  `need_travel_remind` TINYINT(1) DEFAULT NULL COMMENT '是否需要出行提醒：1-是，0-否',
  `need_notify_family` TINYINT(1) DEFAULT NULL COMMENT '是否需要通知家属：1-是，0-否',
  `suggested_depart_time` VARCHAR(64) DEFAULT NULL COMMENT '出行规划生成的建议出发时间',
  `materials_snapshot` JSON DEFAULT NULL COMMENT '生成的复诊材料清单快照',
  `status` ENUM('COLLECTING', 'PENDING_CONFIRM', 'CONFIRMED', 'CANCELLED') NOT NULL DEFAULT 'COLLECTING' COMMENT '任务状态',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  KEY `idx_task_elder_status` (`elder_id`, `status`),
  CONSTRAINT `fk_task_elder` FOREIGN KEY (`elder_id`) REFERENCES `sys_user` (`id`),
  CONSTRAINT `fk_task_dept` FOREIGN KEY (`hospital_dept_id`) REFERENCES `hospital_dept` (`id`),
  CONSTRAINT `fk_task_slot` FOREIGN KEY (`slot_id`) REFERENCES `appointment_slot` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='银发群体复诊事项协同任务表';

-- 7. 老人日程与提醒表
CREATE TABLE `user_schedule` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '日程主键ID',
  `user_id` BIGINT NOT NULL COMMENT '所属老年用户ID',
  `task_id` BIGINT DEFAULT NULL COMMENT '关联复诊任务ID（既有个人日程可为空）',
  `title` VARCHAR(128) NOT NULL COMMENT '日程标题',
  `schedule_date` DATE NOT NULL COMMENT '日程日期',
  `time_period` ENUM('MORNING', 'AFTERNOON') NOT NULL COMMENT '时段：MORNING/AFTERNOON',
  `remind_time` VARCHAR(64) DEFAULT NULL COMMENT '提醒时间说明',
  `source_type` ENUM('EXISTING', 'FOLLOWUP', 'DEPART') NOT NULL DEFAULT 'EXISTING' COMMENT '来源：EXISTING-已有日程，FOLLOWUP-复诊提醒，DEPART-出发提醒',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_schedule_user_date` (`user_id`, `schedule_date`, `time_period`),
  CONSTRAINT `fk_schedule_user` FOREIGN KEY (`user_id`) REFERENCES `sys_user` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户已有日程与系统创建的复诊/出发提醒表';

-- 8. 模拟家属通知记录表
CREATE TABLE `family_notification` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '通知主键ID',
  `task_id` BIGINT NOT NULL COMMENT '关联复诊任务ID',
  `elder_id` BIGINT NOT NULL COMMENT '发起老人ID',
  `family_id` BIGINT NOT NULL COMMENT '接收家属ID',
  `content` VARCHAR(512) NOT NULL COMMENT '通知正文（含医院科室、时间、陪同需求）',
  `confirmed_by_elder` TINYINT(1) NOT NULL DEFAULT 1 COMMENT '是否经老人明确确认后发送（硬性约束必须为1）',
  `send_status` ENUM('SENT', 'READ') NOT NULL DEFAULT 'SENT' COMMENT '通知状态',
  `sent_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '发送时间',
  PRIMARY KEY (`id`),
  CONSTRAINT `chk_confirmed_by_elder` CHECK (`confirmed_by_elder` = 1),
  CONSTRAINT `fk_notify_task` FOREIGN KEY (`task_id`) REFERENCES `followup_task` (`id`),
  CONSTRAINT `fk_notify_elder` FOREIGN KEY (`elder_id`) REFERENCES `sys_user` (`id`),
  CONSTRAINT `fk_notify_family` FOREIGN KEY (`family_id`) REFERENCES `sys_user` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='经用户确认后发送的模拟家属通知记录表';

-- =====================================================================
-- 预置演示与测试数据
-- =====================================================================

-- 1. 预置 3 个测试账号（演示密码统一为 123456）
INSERT INTO `sys_user` (`id`, `username`, `password_hash`, `role`, `real_name`, `phone`, `home_address`, `default_transport`) VALUES
(1, 'elder_wang', '123456', 'ELDER', '王建国', '13800001001', '阳光花园小区3栋2单元', '打车'),
(2, 'family_li', '123456', 'FAMILY', '李敏', '13800002001', NULL, NULL),
(3, 'family_stranger', '123456', 'FAMILY', '张路人', '13800009999', NULL, NULL);

-- 2. 预置授权：王建国已授权女儿李敏查看与协同办理；张路人未获授权（用于 403 安全测试）
INSERT INTO `family_auth` (`elder_id`, `family_id`, `relation`, `auth_status`) VALUES
(1, 2, '女儿', 'ACTIVE');

-- 3. 预置 5 个典型银发复诊医院科室及材料清单
INSERT INTO `hospital_dept` (`id`, `hospital_name`, `dept_name`, `hospital_address`, `required_materials`, `travel_base_min`) VALUES
(1, '市第一人民医院', '心血管内科', '人民中路88号', '["医保卡/身份证", "既往门诊病历本", "近3个月血压记录本", "正在服用的降压药药盒"]', 25),
(2, '市第一人民医院', '内分泌科', '人民中路88号', '["医保卡/身份证", "既往门诊病历本", "近期空腹血糖监测记录", "胰岛素或降糖药清单"]', 25),
(3, '市第一人民医院', '骨科', '人民中路88号', '["医保卡/身份证", "既往X光片/CT影像胶片", "门诊病历本"]', 25),
(4, '市中心医院', '呼吸内科', '建设大道166号', '["医保卡/身份证", "既往肺部CT报告单", "常用吸入剂或止咳药清单"]', 35),
(5, '市中心医院', '神经内科', '建设大道166号', '["医保卡/身份证", "既往头颅MRI/CT报告", "门诊病历本", "常用药清单"]', 35);

-- 4. 预置口语别名与症状映射词典
INSERT INTO `hospital_alias` (`keyword`, `target_type`, `standard_name`) VALUES
('一院', 'HOSPITAL', '市第一人民医院'),
('市一', 'HOSPITAL', '市第一人民医院'),
('市一院', 'HOSPITAL', '市第一人民医院'),
('第一医院', 'HOSPITAL', '市第一人民医院'),
('中心医院', 'HOSPITAL', '市中心医院'),
('市中心', 'HOSPITAL', '市中心医院'),
('心脏', 'DEPT', '心血管内科'),
('心脏科', 'DEPT', '心血管内科'),
('心内科', 'DEPT', '心血管内科'),
('血压', 'DEPT', '心血管内科'),
('高血压', 'DEPT', '心血管内科'),
('血糖', 'DEPT', '内分泌科'),
('糖尿病', 'DEPT', '内分泌科'),
('腿疼', 'DEPT', '骨科'),
('腰疼', 'DEPT', '骨科'),
('关节', 'DEPT', '骨科'),
('咳嗽', 'DEPT', '呼吸内科'),
('哮喘', 'DEPT', '呼吸内科'),
('头晕', 'DEPT', '神经内科');

-- 5. 预置号源排班（动态使用当前日期后 1~10 天，确保随时演示都有效！）
-- 特点：CURDATE() + 3 天上午特意设为 remaining_count = 0（测“指定日期无号源并推荐备选时段”）
INSERT INTO `appointment_slot` (`hospital_dept_id`, `slot_date`, `time_period`, `visit_time_label`, `remaining_count`) VALUES
(1, DATE_ADD(CURDATE(), INTERVAL 1 DAY), 'MORNING',   '09:00-09:30', 6),
(1, DATE_ADD(CURDATE(), INTERVAL 1 DAY), 'AFTERNOON', '14:30-15:00', 4),
(1, DATE_ADD(CURDATE(), INTERVAL 2 DAY), 'MORNING',   '09:00-09:30', 5),
(1, DATE_ADD(CURDATE(), INTERVAL 2 DAY), 'AFTERNOON', '14:30-15:00', 3),
(1, DATE_ADD(CURDATE(), INTERVAL 3 DAY), 'MORNING',   '09:00-09:30', 0),
(1, DATE_ADD(CURDATE(), INTERVAL 3 DAY), 'AFTERNOON', '14:30-15:00', 0),
(1, DATE_ADD(CURDATE(), INTERVAL 4 DAY), 'MORNING',   '09:30-10:00', 8),
(1, DATE_ADD(CURDATE(), INTERVAL 5 DAY), 'AFTERNOON', '15:00-15:30', 6),
(2, DATE_ADD(CURDATE(), INTERVAL 2 DAY), 'MORNING',   '09:00-09:30', 5),
(2, DATE_ADD(CURDATE(), INTERVAL 4 DAY), 'AFTERNOON', '14:30-15:00', 7),
(3, DATE_ADD(CURDATE(), INTERVAL 2 DAY), 'MORNING',   '10:00-10:30', 4),
(4, DATE_ADD(CURDATE(), INTERVAL 2 DAY), 'AFTERNOON', '14:30-15:00', 5),
(5, DATE_ADD(CURDATE(), INTERVAL 3 DAY), 'MORNING',   '09:00-09:30', 4);

-- 6. 预置王大爷的已有日程（CURDATE() + 2 天上午已有社区体检，用于测“复诊时间与已有日程冲突”）
INSERT INTO `user_schedule` (`user_id`, `task_id`, `title`, `schedule_date`, `time_period`, `remind_time`, `source_type`) VALUES
(1, NULL, '社区老人健康体检', DATE_ADD(CURDATE(), INTERVAL 2 DAY), 'MORNING', '提前30分钟提醒', 'EXISTING');
