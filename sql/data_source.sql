-- MySQL 5.7: initialize a new metadata database; use migration.sql for existing databases.
CREATE TABLE IF NOT EXISTS `datasource` (
    `id` INT(11) NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `name` VARCHAR(255) DEFAULT NULL COMMENT '数据源名称',
    `type` VARCHAR(50) DEFAULT NULL COMMENT '数据源连接模板',
    `driver_id` INT(11) DEFAULT NULL COMMENT 'JDBC驱动ID（内置驱动使用负数ID）',
    `source_type` VARCHAR(20) NOT NULL DEFAULT 'DATABASE' COMMENT '来源：DATABASE/CSV',
    `host` VARCHAR(255) DEFAULT NULL COMMENT '主机地址',
    `port` INT(11) DEFAULT NULL COMMENT '端口号',
    `database_name` VARCHAR(255) DEFAULT NULL COMMENT '数据库名称',
    `schema_name` VARCHAR(255) DEFAULT NULL COMMENT 'PostgreSQL schema名称',
    `username` VARCHAR(255) DEFAULT NULL COMMENT '用户名',
    `password` TEXT DEFAULT NULL COMMENT '密码（加密存储）',
    `connection_url` TEXT DEFAULT NULL COMMENT '连接URL（加密存储）',
    `status` VARCHAR(20) DEFAULT NULL COMMENT '状态',
    `test_status` VARCHAR(20) DEFAULT NULL COMMENT '测试状态',
    `description` TEXT DEFAULT NULL COMMENT '描述',
    `creator_id` BIGINT(20) DEFAULT NULL COMMENT '创建者ID',
    `updater_id` BIGINT(20) DEFAULT NULL COMMENT '更新者ID',
    `is_deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否已删除',
    `create_time` DATETIME DEFAULT NULL COMMENT '创建时间',
    `update_time` DATETIME DEFAULT NULL COMMENT '更新时间',
    PRIMARY KEY (`id`),
    KEY `idx_datasource_driver` (`driver_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='数据源表';

CREATE TABLE IF NOT EXISTS `jdbc_driver` (
    `id` INT(11) NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `name` VARCHAR(255) DEFAULT NULL COMMENT '驱动名称',
    `source_type` VARCHAR(20) NOT NULL DEFAULT 'MAVEN' COMMENT '来源：MAVEN/UPLOAD',
    `original_file_name` VARCHAR(500) DEFAULT NULL COMMENT '上传原始文件名',
    `group_id` VARCHAR(255) DEFAULT NULL COMMENT 'Maven groupId',
    `artifact_id` VARCHAR(255) DEFAULT NULL COMMENT 'Maven artifactId',
    `version` VARCHAR(100) DEFAULT NULL COMMENT 'Maven version',
    `repository_url` VARCHAR(500) DEFAULT NULL COMMENT '解析使用的仓库地址',
    `driver_class_name` VARCHAR(500) DEFAULT NULL COMMENT 'java.sql.Driver 实现类',
    `candidate_driver_classes` TEXT DEFAULT NULL COMMENT '候选驱动类列表（逗号分隔）',
    `status` VARCHAR(32) NOT NULL COMMENT '状态：INSTALLING/PENDING_CONFIRM/READY/FAILED',
    `error_code` VARCHAR(64) DEFAULT NULL COMMENT '安装失败错误码',
    `error_message` TEXT DEFAULT NULL COMMENT '失败原因',
    `storage_dir` VARCHAR(500) DEFAULT NULL COMMENT '驱动文件目录',
    `description` TEXT DEFAULT NULL COMMENT '描述',
    `creator_id` BIGINT(20) DEFAULT NULL COMMENT '创建者ID',
    `updater_id` BIGINT(20) DEFAULT NULL COMMENT '更新者ID',
    `is_deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否已删除',
    `create_time` DATETIME DEFAULT NULL COMMENT '创建时间',
    `update_time` DATETIME DEFAULT NULL COMMENT '更新时间',
    PRIMARY KEY (`id`),
    KEY `idx_jdbc_driver_coordinates` (`group_id`, `artifact_id`, `version`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='JDBC驱动表';

CREATE TABLE IF NOT EXISTS `jdbc_driver_artifact` (
    `id` INT(11) NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `driver_id` INT(11) NOT NULL COMMENT 'JDBC驱动ID',
    `group_id` VARCHAR(255) DEFAULT NULL COMMENT 'Maven groupId',
    `artifact_id` VARCHAR(255) DEFAULT NULL COMMENT 'Maven artifactId',
    `version` VARCHAR(100) DEFAULT NULL COMMENT 'Maven version',
    `classifier` VARCHAR(100) DEFAULT NULL COMMENT 'Maven classifier',
    `extension` VARCHAR(32) NOT NULL DEFAULT 'jar' COMMENT '文件扩展名',
    `file_name` VARCHAR(500) NOT NULL COMMENT '驱动目录内文件名',
    `sha256` VARCHAR(64) DEFAULT NULL COMMENT '文件SHA-256',
    `file_size` BIGINT(20) DEFAULT NULL COMMENT '文件大小',
    `creator_id` BIGINT(20) DEFAULT NULL COMMENT '创建者ID',
    `updater_id` BIGINT(20) DEFAULT NULL COMMENT '更新者ID',
    `is_deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否已删除',
    `create_time` DATETIME DEFAULT NULL COMMENT '创建时间',
    `update_time` DATETIME DEFAULT NULL COMMENT '更新时间',
    PRIMARY KEY (`id`),
    KEY `idx_jdbc_driver_artifact_driver` (`driver_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='JDBC驱动依赖表';

CREATE TABLE IF NOT EXISTS `table_info` (
    `id` INT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `table_name` VARCHAR(255) NOT NULL COMMENT '表或视图名',
    `object_type` VARCHAR(16) NOT NULL DEFAULT 'TABLE' COMMENT '数据库对象类型：TABLE/VIEW',
    `physical_table_description` VARCHAR(500) DEFAULT NULL COMMENT '物理表原始描述',
    `table_description` VARCHAR(500) DEFAULT NULL COMMENT '表描述',
    `data_granularity` VARCHAR(500) DEFAULT NULL COMMENT '数据粒度（一行代表的业务实体或事件）',
    `business_key_columns_json` TEXT COMMENT '管理员声明的业务唯一键字段（JSON数组，不创建物理约束）',
    `domain` VARCHAR(255) DEFAULT NULL COMMENT '领域',
    `datasource_id` INT NOT NULL COMMENT '关联数据源ID',
    `is_visible` TINYINT(1) DEFAULT 1 COMMENT '是否可见',
    `physical_status` TINYINT(1) DEFAULT 1 COMMENT '表或视图是否存在',
    `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_datasource_table` (`datasource_id`, `table_name`),
    KEY `idx_datasource_id` (`datasource_id`),
    KEY `idx_is_visible` (`is_visible`),
    KEY `idx_datasource_visible` (`datasource_id`, `is_visible`),
    KEY `idx_datasource_visible_table` (`datasource_id`, `is_visible`, `table_name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='表信息表';

CREATE TABLE IF NOT EXISTS `column_info` (
    `id` INT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `datasource_id` INT NOT NULL COMMENT '关联数据源ID',
    `table_id` INT NOT NULL COMMENT '关联表信息ID',
    `column_name` VARCHAR(255) NOT NULL COMMENT '列名',
    `physical_column_description` VARCHAR(500) DEFAULT NULL COMMENT '物理列原始描述',
    `type_name` VARCHAR(255) DEFAULT NULL COMMENT '物理列类型',
    `primary_key` TINYINT(1) DEFAULT NULL COMMENT '是否物理主键',
    `column_description` VARCHAR(500) DEFAULT NULL COMMENT '列描述',
    `semantic_type` VARCHAR(32) DEFAULT NULL COMMENT '语义类型：IDENTIFIER/DIMENSION/MEASURE/TIME/LOCATION',
    `is_visible` TINYINT(1) DEFAULT 1 COMMENT '是否可见',
    `physical_status` TINYINT(1) DEFAULT 1 COMMENT '物理列是否存在',
    `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `index_info` TEXT COMMENT 'physical index info',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_table_column` (`table_id`, `column_name`),
    KEY `idx_datasource_id` (`datasource_id`),
    CONSTRAINT `fk_column_info_table`
        FOREIGN KEY (`table_id`) REFERENCES `table_info` (`id`) ON DELETE CASCADE ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='列信息表';

CREATE TABLE IF NOT EXISTS `logical_table_relation` (
    `id` INT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `datasource_id` INT NOT NULL COMMENT '关联数据源ID',
    `source_table_id` INT NOT NULL COMMENT '源表信息ID',
    `source_column_names_json` TEXT NOT NULL COMMENT '源列名JSON',
    `target_table_id` INT NOT NULL COMMENT '目标表信息ID',
    `target_column_names_json` TEXT NOT NULL COMMENT '目标列名JSON',
    `relation_type` VARCHAR(64) NOT NULL COMMENT '关系类型',
    `description` VARCHAR(1000) DEFAULT NULL COMMENT '关系描述',
    `is_enabled` TINYINT(1) DEFAULT 1 COMMENT '是否启用',
    `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    KEY `idx_relation_source_table` (`source_table_id`),
    KEY `idx_relation_target_table` (`target_table_id`),
    KEY `idx_relation_source_enabled_id` (`datasource_id`, `source_table_id`, `is_enabled`, `id`),
    CONSTRAINT `fk_relation_source_table`
        FOREIGN KEY (`source_table_id`) REFERENCES `table_info` (`id`) ON DELETE CASCADE ON UPDATE RESTRICT,
    CONSTRAINT `fk_relation_target_table`
        FOREIGN KEY (`target_table_id`) REFERENCES `table_info` (`id`) ON DELETE CASCADE ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='逻辑表关系表';

CREATE TABLE IF NOT EXISTS `domain_info` (
    `id` INT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `name` VARCHAR(255) NOT NULL COMMENT '领域名称',
    `description` VARCHAR(500) DEFAULT NULL COMMENT '领域描述',
    `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_domain_name` (`name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='数据领域表';

INSERT INTO `domain_info` (`name`, `description`, `create_time`, `update_time`)
SELECT 'default', '默认领域', NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM `domain_info` WHERE `name` = 'default');

CREATE TABLE IF NOT EXISTS `report` (
    `id` INT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `content` LONGTEXT NOT NULL COMMENT '报告正文',
    `title` VARCHAR(500) NOT NULL COMMENT '报告标题',
    `session_id` VARCHAR(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL COMMENT '会话ID',
    `is_deleted` TINYINT(1) DEFAULT 0 COMMENT '是否删除',
    `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    KEY `idx_session_id` (`session_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='报告表';

CREATE TABLE IF NOT EXISTS `table_export` (
    `id` VARCHAR(36) NOT NULL COMMENT 'export id',
    `title` VARCHAR(255) NOT NULL COMMENT 'export title',
    `row_count` INT NOT NULL DEFAULT 0 COMMENT 'exported row count',
    `session_id` VARCHAR(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL COMMENT 'session id',
    `csv_content` LONGBLOB NOT NULL COMMENT 'csv file content',
    `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT 'create time',
    PRIMARY KEY (`id`),
    KEY `idx_session_create_time` (`session_id`, `create_time`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='table export';

CREATE TABLE IF NOT EXISTS  `agentscope_sessions` (
  `session_id` VARCHAR(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
  `state_key` varchar(255) COLLATE utf8mb4_unicode_ci NOT NULL,
  `item_index` int(11) NOT NULL DEFAULT '0',
  `state_data` longtext COLLATE utf8mb4_unicode_ci NOT NULL,
  `created_at` timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`session_id`,`state_key`,`item_index`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `session_datasource` (
    `id`            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `session_id`    VARCHAR(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL COMMENT '会话ID',
    `datasource_id` INT          NOT NULL COMMENT '本会话允许/选择的数据源ID',
    `creator_id`    BIGINT       DEFAULT NULL COMMENT '创建人ID',
    `create_time`   DATETIME     DEFAULT NULL COMMENT '创建时间',
    `updater_id`    BIGINT       DEFAULT NULL COMMENT '修改人ID',
    `update_time`   DATETIME     DEFAULT NULL COMMENT '更新时间',
    `is_deleted`    TINYINT(1)   NOT NULL DEFAULT 0 COMMENT '逻辑删除标记:0-未删除,1-已删除',
    PRIMARY KEY (`id`),
    KEY `idx_session_datasource` (`session_id`, `datasource_id`),
    KEY `idx_datasource_id` (`datasource_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='会话允许使用的数据源列表';

CREATE TABLE IF NOT EXISTS `answer_provenance` (
    `answer_id` VARCHAR(255) NOT NULL COMMENT '初始用户消息ID',
    `session_id` VARCHAR(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL COMMENT '会话ID',
    `status` VARCHAR(16) NOT NULL COMMENT '记录状态：COMPLETE/PARTIAL',
    `datasources_json` JSON NOT NULL COMMENT '使用的数据源',
    `sql_executions_json` JSON NOT NULL COMMENT '执行的SQL',
    `metric_references_json` JSON NOT NULL COMMENT '引用的指标口径',
    `python_executions_json` JSON NOT NULL COMMENT '执行的Python代码',
    `tables_json` JSON NOT NULL COMMENT '表和字段血缘',
    `warnings_json` JSON NOT NULL COMMENT '溯源警告',
    PRIMARY KEY (`answer_id`),
    KEY `idx_answer_provenance_session` (`session_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='回答数据证据';

CREATE TABLE IF NOT EXISTS `sql_feedback` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `session_id` VARCHAR(255) COLLATE utf8mb4_bin NOT NULL COMMENT '会话ID',
    `answer_id` VARCHAR(255) NOT NULL COMMENT '初始用户消息ID',
    `call_id` VARCHAR(255) COLLATE utf8mb4_bin NOT NULL COMMENT '回答内的SQL调用ID',
    `user_id` INT NOT NULL COMMENT '评价人（会话所有者）',
    `vote` VARCHAR(8) NOT NULL COMMENT 'UP 点赞，DOWN 点踩，NONE 已撤销',
    `creator_id` BIGINT DEFAULT NULL,
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `updater_id` BIGINT DEFAULT NULL,
    `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    `is_deleted` TINYINT(1) NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_sql_feedback_call` (`answer_id`, `call_id`),
    CONSTRAINT `fk_sql_feedback_answer`
        FOREIGN KEY (`answer_id`) REFERENCES `answer_provenance` (`answer_id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='单次SQL执行的最新反馈';

CREATE TABLE IF NOT EXISTS `metric_info` (
    `id` INT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `datasource_id` INT NOT NULL COMMENT '关联数据源ID',
    `metric_key` VARCHAR(255) NOT NULL COMMENT '指标稳定标识(程序化引用用),如 sales',
    `name` VARCHAR(255) NOT NULL COMMENT '指标显示名,如 销售额',
    `aliases` TEXT DEFAULT NULL COMMENT '同一指标口径的别名，用逗号分隔',
    `measure_expr` VARCHAR(500) DEFAULT NULL COMMENT '度量表达式,如 SUM(paid_amount)',
    `definition_type` VARCHAR(16) NOT NULL DEFAULT 'SQL' COMMENT 'SQL口径或FORMULA指标引用',
    `source_table_id` INT DEFAULT NULL COMMENT '依赖解析的来源表，旧SQL口径可不配置',
    `filters` TEXT DEFAULT NULL COMMENT '过滤条件,如 status=''paid'' AND is_test=0',
    `time_field` VARCHAR(255) DEFAULT NULL COMMENT '时间维度字段,如 settle_time',
    `calculation_type` VARCHAR(32) NOT NULL DEFAULT 'EXPRESSION' COMMENT '计算方式:EXPRESSION/DISTINCT_COUNT/RATIO/SNAPSHOT',
    `value_type` VARCHAR(16) DEFAULT NULL COMMENT '结果类型:NUMBER/MONEY/PERCENT,NULL表示未配置',
    `unit` VARCHAR(32) DEFAULT NULL COMMENT '标准结果单位,如元/人/次,百分比比值为1',
    `result_multiplier` DECIMAL(24,12) NOT NULL DEFAULT 1 COMMENT '标准结果=度量表达式原始结果乘以此倍率',
    `currency_code` VARCHAR(3) DEFAULT NULL COMMENT '金额币种代码,如CNY/USD',
    `description` TEXT DEFAULT NULL COMMENT '业务口径说明/规则',
    `creator_id` BIGINT DEFAULT NULL COMMENT '创建人ID',
    `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updater_id` BIGINT DEFAULT NULL COMMENT '修改人ID',
    `update_time` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `is_deleted` TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除标记:0-未删除,1-已删除',
    PRIMARY KEY (`id`),
    KEY `idx_datasource_metric_key` (`datasource_id`, `metric_key`),
    KEY `idx_datasource_name` (`datasource_id`, `name`),
    KEY `idx_datasource_aliases` (`datasource_id`, `aliases`(255))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='指标口径表';

-- 指标配置示例见 docs/semantic-layer.md，使用指标管理入口维护来源表和口径。

-- 权限管理：角色表、表级白名单、隐藏列和行范围。
CREATE TABLE IF NOT EXISTS `sys_role` (
    `id`          INT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `name`        VARCHAR(64)  NOT NULL COMMENT '角色名称',
    `description` VARCHAR(255) NULL COMMENT '角色描述',
    `force_second_factor` TINYINT(1) NOT NULL DEFAULT 1 COMMENT '是否强制二次验证:0否,1是',
    `creator_id`  BIGINT DEFAULT NULL COMMENT '创建人ID',
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updater_id`  BIGINT DEFAULT NULL COMMENT '修改人ID',
    `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `is_deleted`  TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除标记:0-未删除,1-已删除',
    PRIMARY KEY (`id`),
    KEY `idx_name` (`name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='角色';

-- 角色-表白名单：角色可见的表；缺省不可见（新表不会自动泄露）。
CREATE TABLE IF NOT EXISTS `role_table_permission` (
    `id`            INT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `role_id`       INT NOT NULL COMMENT '角色ID',
    `datasource_id` INT NOT NULL COMMENT '数据源ID',
    `table_name`    VARCHAR(255) NOT NULL COMMENT '物理表名（与 table_info.table_name 一致）',
    `scope_mode`    VARCHAR(16) NOT NULL COMMENT 'ALL 或 FILTERED',
    `conditions_json` JSON NOT NULL COMMENT '行过滤条件数组，ALL 时为空数组',
    `creator_id`    BIGINT DEFAULT NULL COMMENT '创建人ID',
    `create_time`   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updater_id`    BIGINT DEFAULT NULL COMMENT '修改人ID',
    `update_time`   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `is_deleted`    TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除标记:0-未删除,1-已删除',
    PRIMARY KEY (`id`),
    KEY `idx_role_ds_table` (`role_id`, `datasource_id`, `table_name`),
    KEY `idx_role_id` (`role_id`),
    KEY `idx_datasource_id` (`datasource_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='角色-表 白名单';

-- 角色-隐藏列（黑名单）：记录存在 = 该列对角色不可见。缺省不隐藏。
CREATE TABLE IF NOT EXISTS `role_hidden_column` (
    `id`            INT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `role_id`       INT NOT NULL COMMENT '角色ID',
    `datasource_id` INT NOT NULL COMMENT '数据源ID',
    `table_name`    VARCHAR(255) NOT NULL COMMENT '物理表名',
    `column_name`   VARCHAR(255) NOT NULL COMMENT '列名（记录存在即对角色不可见）',
    `creator_id`    BIGINT DEFAULT NULL COMMENT '创建人ID',
    `create_time`   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updater_id`    BIGINT DEFAULT NULL COMMENT '修改人ID',
    `update_time`   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `is_deleted`    TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除标记:0-未删除,1-已删除',
    PRIMARY KEY (`id`),
    KEY `idx_role_ds_table_col` (`role_id`, `datasource_id`, `table_name`, `column_name`),
    KEY `idx_role_id` (`role_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='角色-隐藏列（黑名单）';

-- 用户表：账号统一为本地账号，第三方登录通过 sys_user_identity 绑定。
CREATE TABLE IF NOT EXISTS `sys_user` (
    `id`            INT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `username`      VARCHAR(64)  NOT NULL COMMENT '登录名',
    `password_hash` VARCHAR(255) NULL COMMENT 'BCrypt 密码哈希',
    `display_name`  VARCHAR(64)  NOT NULL COMMENT '显示名',
    `role_id`       INT NOT NULL DEFAULT 0 COMMENT '角色ID；0=未分配角色（无任何表权限）',
    `is_super_admin` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否超级管理员:0否,1是',
    `status`        TINYINT NOT NULL DEFAULT 1 COMMENT '1=启用 0=禁用',
    `must_change_password` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否必须修改密码:0否,1是',
    `local_login_enabled` TINYINT(1) NOT NULL DEFAULT 1 COMMENT '是否允许本地密码登录:0否,1是',
    `require_second_factor` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '用户是否要求敏感操作二次验证:0否,1是',
    `totp_secret` TEXT NULL COMMENT 'TOTP密钥（加密存储）',
    `totp_enabled` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否启用TOTP:0否,1是',
    `totp_last_used_step` BIGINT DEFAULT NULL COMMENT '最近成功使用的TOTP时间步，用于防重放',
    `token_version` INT NOT NULL DEFAULT 0 COMMENT 'JWT会话版本，改密或重置密码时递增',
    `creator_id`    BIGINT       DEFAULT NULL COMMENT '创建人ID',
    `create_time`   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updater_id`    BIGINT       DEFAULT NULL COMMENT '修改人ID',
    `update_time`   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `is_deleted`    TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除标记:0-未删除,1-已删除',
    PRIMARY KEY (`id`),
    KEY `idx_username` (`username`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户';
-- 说明：username 用普通索引而非唯一键，本地账号的用户名唯一性由应用层保证。

-- 用户第三方身份绑定：本地账号为主身份，绑定关系使用逻辑删除，唯一性由应用层保证。
CREATE TABLE IF NOT EXISTS `sys_user_identity` (
    `id`                     INT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `user_id`                INT NOT NULL COMMENT '本地用户ID，关联 sys_user.id',
    `provider`               VARCHAR(32) NOT NULL COMMENT '第三方平台标识，对应 third_party_auth_provider.code',
    `external_user_id`       VARCHAR(255) NOT NULL COMMENT '第三方平台用户唯一标识',
    `external_display_name`  VARCHAR(128) DEFAULT NULL COMMENT '第三方显示名快照',
    `creator_id`             BIGINT DEFAULT NULL COMMENT '创建人ID',
    `create_time`            DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updater_id`             BIGINT DEFAULT NULL COMMENT '修改人ID',
    `update_time`            DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `is_deleted`             TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除标记:0-未删除,1-已删除',
    PRIMARY KEY (`id`),
    KEY `idx_identity_provider_external` (`provider`, `external_user_id`),
    KEY `idx_identity_user_provider` (`user_id`, `provider`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户第三方身份绑定';

-- 管理员配置的标准 OAuth2 登录平台；client_secret 使用 CredentialEncryptor 加密保存。
CREATE TABLE IF NOT EXISTS `third_party_auth_provider` (
    `id`                         INT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `code`                       VARCHAR(32) NOT NULL COMMENT '平台稳定标识，创建后不可修改',
    `display_name`               VARCHAR(64) NOT NULL COMMENT '平台显示名称',
    `icon_url`                   VARCHAR(512) DEFAULT NULL COMMENT '平台图标地址',
    `status`                     VARCHAR(16) NOT NULL DEFAULT 'ACTIVE' COMMENT '状态：ACTIVE/INACTIVE',
    `adapter`                    VARCHAR(32) NOT NULL DEFAULT 'STANDARD_OAUTH2' COMMENT '认证适配器类型',
    `authorization_uri`          VARCHAR(1000) NOT NULL COMMENT 'OAuth2 授权地址',
    `token_uri`                  VARCHAR(1000) NOT NULL COMMENT 'OAuth2 token 地址',
    `user_info_uri`              VARCHAR(1000) NOT NULL COMMENT '用户信息地址',
    `client_id`                  VARCHAR(255) NOT NULL COMMENT '客户端ID',
    `client_secret`              TEXT NOT NULL COMMENT '客户端密钥（加密存储）',
    `scopes`                     VARCHAR(1000) DEFAULT NULL COMMENT '请求 scope，空格或逗号分隔',
    `token_request_format`       VARCHAR(16) NOT NULL DEFAULT 'FORM' COMMENT 'token 请求格式：FORM/JSON',
    `token_auth_method`          VARCHAR(32) NOT NULL DEFAULT 'CLIENT_SECRET_POST' COMMENT '客户端认证方式：CLIENT_SECRET_POST/CLIENT_SECRET_BASIC',
    `token_client_id_param`      VARCHAR(64) NOT NULL DEFAULT 'client_id' COMMENT 'token 请求中的 client_id 参数名',
    `token_client_secret_param`  VARCHAR(64) NOT NULL DEFAULT 'client_secret' COMMENT 'token 请求中的 client_secret 参数名',
    `token_grant_type_param`     VARCHAR(64) NOT NULL DEFAULT 'grant_type' COMMENT 'token 请求中的 grant_type 参数名',
    `token_redirect_uri_param`   VARCHAR(64) NOT NULL DEFAULT 'redirect_uri' COMMENT 'token 请求中的 redirect_uri 参数名；留空不发送',
    `token_access_token_field`   VARCHAR(255) NOT NULL DEFAULT 'access_token' COMMENT 'token 响应中 access_token 字段路径',
    `user_info_token_header`     VARCHAR(128) NOT NULL DEFAULT 'Authorization' COMMENT 'userinfo 请求的 token header 名称',
    `user_info_token_prefix`     VARCHAR(32) NOT NULL DEFAULT 'Bearer' COMMENT 'userinfo token 前缀；留空不加前缀',
    `subject_fields`             VARCHAR(500) NOT NULL COMMENT '第三方用户唯一标识字段路径，逗号或空格分隔',
    `display_name_fields`        VARCHAR(500) DEFAULT NULL COMMENT '第三方显示名字段路径，按顺序取首个非空值',
    `description`                VARCHAR(500) DEFAULT NULL COMMENT '描述',
    `creator_id`                 BIGINT DEFAULT NULL COMMENT '创建人ID',
    `create_time`                DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updater_id`                 BIGINT DEFAULT NULL COMMENT '修改人ID',
    `update_time`                DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `is_deleted`                 TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除标记:0-未删除,1-已删除',
    PRIMARY KEY (`id`),
    KEY `idx_third_party_auth_provider_code` (`code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='第三方 OAuth2 登录平台配置';

CREATE TABLE IF NOT EXISTS `user_session` (
    `user_id`    INT          NOT NULL COMMENT '用户ID，关联 sys_user.id',
    `session_id` VARCHAR(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL COMMENT '会话ID（对应 agentscope_sessions.session_id）',
    `title`      VARCHAR(30) DEFAULT NULL COMMENT '首条用户消息摘要',
    `model_config_id` INT DEFAULT NULL COMMENT '会话绑定模型配置ID；创建后不可切换',
    `create_time` DATETIME    DEFAULT CURRENT_TIMESTAMP,
    `last_active_at` DATETIME DEFAULT NULL COMMENT '最近一次消息保存时间；空表示尚无消息',
    PRIMARY KEY (`user_id`, `session_id`),
    UNIQUE KEY `uk_session_id` (`session_id`),
    KEY `idx_user_session_activity` (`user_id`, `last_active_at`, `session_id`),
    KEY `idx_session_activity` (`last_active_at`, `session_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户-会话归属表';

CREATE TABLE IF NOT EXISTS `mcp_server` (
    `id` INT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `name` VARCHAR(255) NOT NULL COMMENT 'MCP Server 名称',
    `transport_type` VARCHAR(32) DEFAULT NULL COMMENT '传输类型',
    `client_type` VARCHAR(32) DEFAULT NULL COMMENT '客户端类型',
    `command` VARCHAR(500) DEFAULT NULL COMMENT '启动命令',
    `args` TEXT DEFAULT NULL COMMENT '启动参数',
    `env` TEXT DEFAULT NULL COMMENT '环境变量',
    `url` VARCHAR(1000) DEFAULT NULL COMMENT '服务 URL',
    `headers` TEXT DEFAULT NULL COMMENT '请求头',
    `query_params` TEXT DEFAULT NULL COMMENT '查询参数',
    `timeout` BIGINT DEFAULT NULL COMMENT '超时时间',
    `initialization_timeout` BIGINT DEFAULT NULL COMMENT '初始化超时时间',
    `enable_elicitation` TINYINT(1) DEFAULT NULL COMMENT '是否启用 elicitation',
    `http_version` VARCHAR(32) DEFAULT NULL COMMENT 'HTTP 版本',
    `connect_timeout` BIGINT DEFAULT NULL COMMENT '连接超时时间',
    `redirect_policy` VARCHAR(32) DEFAULT NULL COMMENT '重定向策略',
    `status` VARCHAR(32) DEFAULT NULL COMMENT '状态',
    `description` TEXT DEFAULT NULL COMMENT '描述',
    `creator_id` BIGINT DEFAULT NULL COMMENT '创建者ID',
    `create_time` DATETIME DEFAULT NULL COMMENT '创建时间',
    `update_time` DATETIME DEFAULT NULL COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_mcp_server_name` (`name`),
    KEY `idx_mcp_server_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='MCP Server 配置表';

CREATE TABLE IF NOT EXISTS `model_endpoint` (
    `id` INT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `name` VARCHAR(128) NOT NULL COMMENT '接入点展示名称',
    `provider` VARCHAR(64) NOT NULL COMMENT '模型提供商标识',
    `base_url` VARCHAR(500) DEFAULT NULL COMMENT '接入地址；空表示使用Provider默认地址',
    `status` VARCHAR(32) NOT NULL DEFAULT 'ACTIVE' COMMENT '状态：ACTIVE/INACTIVE',
    `description` VARCHAR(500) DEFAULT NULL COMMENT '描述',
    `creator_id` BIGINT DEFAULT NULL COMMENT '创建人ID',
    `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updater_id` BIGINT DEFAULT NULL COMMENT '修改人ID',
    `update_time` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `is_deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除标记',
    PRIMARY KEY (`id`),
    KEY `idx_model_endpoint_name` (`name`),
    KEY `idx_model_endpoint_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='模型接入点白名单';

CREATE TABLE IF NOT EXISTS `model_config` (
    `id` INT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `name` VARCHAR(128) NOT NULL COMMENT '配置展示名称',
    `owner_user_id` INT NOT NULL DEFAULT 0 COMMENT '所有者用户ID；0表示全局共享配置',
    `endpoint_id` INT NOT NULL COMMENT '模型接入点ID',
    `model_name` VARCHAR(128) NOT NULL COMMENT '模型名称',
    `api_key` TEXT DEFAULT NULL COMMENT 'API密钥（加密存储）',
    `thinking_enabled` TINYINT(1) DEFAULT NULL COMMENT '思考开关；仅支持该能力的Provider使用',
    `status` VARCHAR(32) NOT NULL DEFAULT 'ACTIVE' COMMENT '状态：ACTIVE/INACTIVE',
    `description` VARCHAR(500) DEFAULT NULL COMMENT '描述',
    `creator_id` BIGINT DEFAULT NULL COMMENT '创建人ID',
    `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updater_id` BIGINT DEFAULT NULL COMMENT '修改人ID',
    `update_time` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `is_deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除标记',
    PRIMARY KEY (`id`),
    KEY `idx_model_config_owner_name` (`owner_user_id`, `name`),
    KEY `idx_model_config_owner_status` (`owner_user_id`, `status`),
    KEY `idx_model_config_endpoint` (`endpoint_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='模型配置';

CREATE TABLE IF NOT EXISTS `sys_role_permission` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `role_id` INT NOT NULL COMMENT '角色ID',
    `permission_code` VARCHAR(100) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '功能权限编码',
    `creator_id` BIGINT DEFAULT NULL COMMENT '创建人ID',
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updater_id` BIGINT DEFAULT NULL COMMENT '修改人ID',
    `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `is_deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除标记:0-未删除,1-已删除',
    PRIMARY KEY (`id`),
    KEY `idx_role_permission` (`role_id`, `permission_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='角色功能权限';

CREATE TABLE IF NOT EXISTS `role_capability_log` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `role_id` INT NOT NULL COMMENT '角色ID',
    `operator_name` VARCHAR(64) DEFAULT NULL COMMENT '操作人名称快照',
    `before_codes` JSON NOT NULL COMMENT '修改前权限点',
    `after_codes` JSON NOT NULL COMMENT '修改后权限点',
    `creator_id` BIGINT DEFAULT NULL COMMENT '操作人ID',
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '操作时间',
    `updater_id` BIGINT DEFAULT NULL,
    `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    `is_deleted` TINYINT(1) NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_role_capability_log_role_time` (`role_id`, `create_time`, `id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='角色功能权限变更日志';

-- CSV import registry (MySQL 5.7). Physical CSV tables live in a separate database.
CREATE TABLE IF NOT EXISTS `csv_import` (
    `id` CHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    `datasource_id` INT NOT NULL,
    `display_name` VARCHAR(200) NOT NULL,
    `description` VARCHAR(400) DEFAULT NULL,
    `original_filename` VARCHAR(255) NOT NULL,
    `file_sha256` CHAR(64) NOT NULL,
    `file_size` BIGINT NOT NULL,
    `physical_table_name` VARCHAR(64) NOT NULL,
    `attempt_id` CHAR(32) NOT NULL DEFAULT '' COMMENT '执行批次标识',
    `submitted_by` INT DEFAULT NULL COMMENT '本次提交执行的用户ID',
    `parse_options_json` JSON NOT NULL,
    `columns_json` JSON NOT NULL,
    `status` VARCHAR(20) NOT NULL,
    `processed_rows` BIGINT NOT NULL DEFAULT 0,
    `row_count` BIGINT NOT NULL DEFAULT 0,
    `error_message` VARCHAR(500) DEFAULT NULL,
    `expires_at` DATETIME DEFAULT NULL,
    `creator_id` BIGINT DEFAULT NULL,
    `updater_id` BIGINT DEFAULT NULL,
    `create_time` DATETIME DEFAULT NULL,
    `update_time` DATETIME DEFAULT NULL,
    `is_deleted` TINYINT(1) NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_csv_datasource_table` (`datasource_id`, `physical_table_name`),
    KEY `idx_csv_status_time` (`status`, `update_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='CSV 导入任务与托管表';

-- 用户个人访问令牌（PAT）：只保存哈希，明文仅在创建时返回一次。
CREATE TABLE IF NOT EXISTS `user_pat` (
    `id`            BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `user_id`       INT NOT NULL COMMENT '用户ID，关联 sys_user.id',
    `name`          VARCHAR(64) NOT NULL COMMENT '令牌名称',
    `token_prefix`  VARCHAR(16) NOT NULL COMMENT '令牌前缀，用于列表展示',
    `token_hash`    CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT 'SHA-256 十六进制哈希',
    `scope`         INT NOT NULL DEFAULT 1 COMMENT '能力位掩码:1问数,2语义层维护',
    `expires_at`    DATETIME NOT NULL COMMENT '过期时间',
    `last_used_at`  DATETIME NULL COMMENT '最后使用时间',
    `revoked_at`    DATETIME NULL COMMENT '吊销时间；NULL 表示未吊销',
    `creator_id`    BIGINT DEFAULT NULL COMMENT '创建人ID',
    `create_time`   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updater_id`    BIGINT DEFAULT NULL COMMENT '修改人ID',
    `update_time`   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `is_deleted`    TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除标记:0-未删除,1-已删除',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_user_pat_token_hash` (`token_hash`),
    KEY `idx_user_pat_user_id` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户个人访问令牌';

-- Metric ambiguity is server-owned state shared by chat and external sessions.
CREATE TABLE IF NOT EXISTS `metric_clarification` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `user_id` INT NOT NULL,
    `session_id` VARCHAR(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
    `datasource_id` INT NOT NULL DEFAULT 0,
    `candidates_json` JSON NOT NULL,
    `resolved_metrics_json` JSON NULL COMMENT '当前会话按数据源记录的已读取指标版本',
    `confirmed_metric_key` VARCHAR(255) NOT NULL DEFAULT '',
    `question_tool_call_id` VARCHAR(255) NOT NULL DEFAULT '',
    `creator_id` BIGINT DEFAULT NULL,
    `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP,
    `updater_id` BIGINT DEFAULT NULL,
    `update_time` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    `is_deleted` TINYINT NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_metric_choice_user_session` (`user_id`, `session_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Pending metric choices';

-- 注册邀请码：按角色限制使用次数和有效期，code 明文保存供管理员查看。
CREATE TABLE IF NOT EXISTS `sys_invite_code` (
    `id`          INT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `code`        VARCHAR(64) NOT NULL COMMENT '邀请码明文',
    `role_id`     INT NOT NULL COMMENT '关联角色ID',
    `max_uses`    INT NOT NULL DEFAULT 1 COMMENT '最大使用次数，0=不限',
    `used_count`  INT NOT NULL DEFAULT 0 COMMENT '已使用次数',
    `expire_time` DATETIME NULL COMMENT '过期时间，NULL=不过期',
    `status`      TINYINT NOT NULL DEFAULT 1 COMMENT '状态：1=启用，0=禁用',
    `creator_id`  BIGINT DEFAULT NULL COMMENT '创建人ID',
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updater_id`  BIGINT DEFAULT NULL COMMENT '修改人ID',
    `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `is_deleted`  TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除标记:0-未删除,1-已删除',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_invite_code` (`code`),
    KEY `idx_invite_role_status` (`role_id`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='注册邀请码';

-- 用户 Passkey 凭证；一个用户可绑定多个凭证。
CREATE TABLE IF NOT EXISTS `sys_user_passkey` (
    `id`              BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `user_id`         INT NOT NULL COMMENT '用户ID，关联 sys_user.id',
    `credential_id`   VARBINARY(512) NOT NULL COMMENT 'WebAuthn凭证ID',
    `public_key`      VARBINARY(2048) NOT NULL COMMENT 'COSE公钥',
    `sign_count`      BIGINT NOT NULL DEFAULT 0 COMMENT '签名计数器',
    `name`            VARCHAR(64) NOT NULL COMMENT '凭证名称',
    `transports`      VARCHAR(64) DEFAULT NULL COMMENT '传输方式',
    `aaguid`          VARCHAR(64) DEFAULT NULL COMMENT '认证器AAGUID',
    `backup_eligible` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否支持备份',
    `backup_state`    TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否已备份',
    `last_used_at`    DATETIME DEFAULT NULL COMMENT '最近使用时间',
    `creator_id`      BIGINT DEFAULT NULL,
    `create_time`     DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `updater_id`      BIGINT DEFAULT NULL,
    `update_time`     DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    `is_deleted`      TINYINT(1) NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_user_passkey_credential` (`credential_id`),
    KEY `idx_user_passkey_user` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户Passkey凭证';

-- 一次性恢复码：只保存哈希，明文仅在生成时返回一次。
CREATE TABLE IF NOT EXISTS `sys_user_recovery_code` (
    `id`          BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `user_id`     INT NOT NULL COMMENT '用户ID，关联 sys_user.id',
    `code_hash`   CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT 'SHA-256哈希',
    `used_at`     DATETIME DEFAULT NULL COMMENT '使用时间；NULL表示未使用',
    `creator_id`  BIGINT DEFAULT NULL,
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `updater_id`  BIGINT DEFAULT NULL,
    `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    `is_deleted`  TINYINT(1) NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_user_recovery_user` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户一次性恢复码';

-- CLI/外部 Agent 浏览器二次验证会话。
CREATE TABLE IF NOT EXISTS `second_factor_verification` (
    `id`                BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `verification_id`   CHAR(32) NOT NULL COMMENT '验证会话ID',
    `user_id`           INT NOT NULL COMMENT '用户ID',
    `pat_id`            BIGINT NOT NULL COMMENT '发起验证的PAT ID',
    `poll_secret_hash`  CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '轮询密钥哈希',
    `user_code`         VARCHAR(16) NOT NULL COMMENT '用户码',
    `status`            VARCHAR(16) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/APPROVED/CANCELLED/EXPIRED/CONSUMED',
    `expires_at`        DATETIME NOT NULL COMMENT '过期时间',
    `approved_at`       DATETIME DEFAULT NULL COMMENT '批准时间',
    `consumed_at`       DATETIME DEFAULT NULL COMMENT '消费时间',
    `creator_id`        BIGINT DEFAULT NULL,
    `create_time`       DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `updater_id`        BIGINT DEFAULT NULL,
    `update_time`       DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    `is_deleted`        TINYINT(1) NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_second_factor_verification_id` (`verification_id`),
    KEY `idx_second_factor_verification_expiry` (`status`, `expires_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='二次验证会话';
