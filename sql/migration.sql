-- MySQL 5.7: upgrade existing metadata, semantic references and role permissions.
-- Back up the database and stop writes before running this single migration script.
-- ALTER TABLE commits implicitly. Every schema step is conditional so an interrupted
-- migration can be rerun after the cause of failure has been fixed.

DROP PROCEDURE IF EXISTS `migrate_primary_key_relations`;
DELIMITER $$
CREATE PROCEDURE `migrate_primary_key_relations`()
BEGIN
    DECLARE old_column_name INT DEFAULT 0;
    DECLARE old_source_name INT DEFAULT 0;
    DECLARE old_target_name INT DEFAULT 0;
    DECLARE has_column_id INT DEFAULT 0;
    DECLARE has_source_id INT DEFAULT 0;
    DECLARE has_target_id INT DEFAULT 0;

    SELECT COUNT(*) INTO old_column_name FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'column_info' AND COLUMN_NAME = 'table_name';
    SELECT COUNT(*) INTO old_source_name FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'logical_table_relation'
      AND COLUMN_NAME = 'source_table_name';
    SELECT COUNT(*) INTO old_target_name FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'logical_table_relation'
      AND COLUMN_NAME = 'target_table_name';
    SELECT COUNT(*) INTO has_column_id FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'column_info' AND COLUMN_NAME = 'table_id';
    SELECT COUNT(*) INTO has_source_id FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'logical_table_relation'
      AND COLUMN_NAME = 'source_table_id';
    SELECT COUNT(*) INTO has_target_id FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'logical_table_relation'
      AND COLUMN_NAME = 'target_table_id';

    IF (old_column_name = 0 AND has_column_id = 0)
       OR (old_source_name = 0 AND has_source_id = 0)
       OR (old_target_name = 0 AND has_target_id = 0) THEN
        SIGNAL SQLSTATE '45000'
            SET MESSAGE_TEXT = 'Unsupported schema: table name and ID are both absent';
    END IF;

    -- Validate legacy data before the first ALTER TABLE. Never guess which duplicate
    -- table should own a column or relation.
    IF EXISTS (
        SELECT 1 FROM `table_info`
        GROUP BY `datasource_id`, LOWER(`table_name`)
        HAVING COUNT(*) > 1
    ) THEN
        SIGNAL SQLSTATE '45000'
            SET MESSAGE_TEXT = 'table_info has duplicate datasource/table names';
    END IF;
    IF old_column_name = 1 THEN
        IF EXISTS (
            SELECT 1 FROM `column_info`
            GROUP BY `datasource_id`, LOWER(`table_name`), LOWER(`column_name`)
            HAVING COUNT(*) > 1
        ) THEN
            SIGNAL SQLSTATE '45000'
                SET MESSAGE_TEXT = 'column_info has duplicate datasource/table/column names';
        END IF;
        IF EXISTS (
            SELECT 1 FROM `column_info` c
            LEFT JOIN `table_info` t ON t.`datasource_id` = c.`datasource_id`
                AND LOWER(t.`table_name`) = LOWER(c.`table_name`)
            WHERE t.`id` IS NULL
        ) THEN
            SIGNAL SQLSTATE '45000'
                SET MESSAGE_TEXT = 'column_info has table names missing from table_info';
        END IF;
    END IF;
    IF old_source_name = 1 THEN
        IF EXISTS (
            SELECT 1 FROM `logical_table_relation` r
            LEFT JOIN `table_info` t ON t.`datasource_id` = r.`datasource_id`
                AND LOWER(t.`table_name`) = LOWER(r.`source_table_name`)
            WHERE t.`id` IS NULL
        ) THEN
            SIGNAL SQLSTATE '45000'
                SET MESSAGE_TEXT = 'logical_table_relation has missing source tables';
        END IF;
    END IF;
    IF old_target_name = 1 THEN
        IF EXISTS (
            SELECT 1 FROM `logical_table_relation` r
            LEFT JOIN `table_info` t ON t.`datasource_id` = r.`datasource_id`
                AND LOWER(t.`table_name`) = LOWER(r.`target_table_name`)
            WHERE t.`id` IS NULL
        ) THEN
            SIGNAL SQLSTATE '45000'
                SET MESSAGE_TEXT = 'logical_table_relation has missing target tables';
        END IF;
    END IF;

    IF has_column_id = 0 THEN
        ALTER TABLE `column_info`
            ADD COLUMN `table_id` INT NULL COMMENT '关联表信息ID' AFTER `datasource_id`;
    END IF;
    IF has_source_id = 0 THEN
        ALTER TABLE `logical_table_relation`
            ADD COLUMN `source_table_id` INT NULL COMMENT '源表信息ID' AFTER `datasource_id`;
    END IF;
    IF has_target_id = 0 THEN
        ALTER TABLE `logical_table_relation`
            ADD COLUMN `target_table_id` INT NULL COMMENT '目标表信息ID'
            AFTER `source_column_names_json`;
    END IF;

    IF old_column_name = 1 THEN
        UPDATE `column_info` c
        INNER JOIN `table_info` t ON t.`datasource_id` = c.`datasource_id`
            AND LOWER(t.`table_name`) = LOWER(c.`table_name`)
        SET c.`table_id` = t.`id`;
    END IF;
    IF old_source_name = 1 THEN
        UPDATE `logical_table_relation` r
        INNER JOIN `table_info` t ON t.`datasource_id` = r.`datasource_id`
            AND LOWER(t.`table_name`) = LOWER(r.`source_table_name`)
        SET r.`source_table_id` = t.`id`;
    END IF;
    IF old_target_name = 1 THEN
        UPDATE `logical_table_relation` r
        INNER JOIN `table_info` t ON t.`datasource_id` = r.`datasource_id`
            AND LOWER(t.`table_name`) = LOWER(r.`target_table_name`)
        SET r.`target_table_id` = t.`id`;
    END IF;

    -- Validate IDs even when resuming from a partially migrated schema.
    IF EXISTS (
        SELECT 1 FROM `column_info` c
        LEFT JOIN `table_info` t ON t.`id` = c.`table_id`
            AND t.`datasource_id` = c.`datasource_id`
        WHERE t.`id` IS NULL
    ) THEN
        SIGNAL SQLSTATE '45000'
            SET MESSAGE_TEXT = 'column_info has invalid table_id references';
    END IF;
    IF EXISTS (
        SELECT 1 FROM `column_info`
        GROUP BY `table_id`, LOWER(`column_name`)
        HAVING COUNT(*) > 1
    ) THEN
        SIGNAL SQLSTATE '45000'
            SET MESSAGE_TEXT = 'column_info has duplicate table_id/column names';
    END IF;
    IF EXISTS (
        SELECT 1 FROM `logical_table_relation` r
        LEFT JOIN `table_info` s ON s.`id` = r.`source_table_id`
            AND s.`datasource_id` = r.`datasource_id`
        LEFT JOIN `table_info` t ON t.`id` = r.`target_table_id`
            AND t.`datasource_id` = r.`datasource_id`
        WHERE s.`id` IS NULL OR t.`id` IS NULL
    ) THEN
        SIGNAL SQLSTATE '45000'
            SET MESSAGE_TEXT = 'logical_table_relation has invalid table_id references';
    END IF;

    IF EXISTS (
        SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'column_info'
          AND COLUMN_NAME = 'table_id' AND IS_NULLABLE = 'YES'
    ) THEN
        ALTER TABLE `column_info`
            MODIFY COLUMN `table_id` INT NOT NULL COMMENT '关联表信息ID';
    END IF;
    IF NOT EXISTS (
        SELECT 1 FROM information_schema.STATISTICS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'column_info'
          AND INDEX_NAME = 'uk_table_column'
    ) THEN
        ALTER TABLE `column_info`
            ADD UNIQUE KEY `uk_table_column` (`table_id`, `column_name`);
    END IF;
    IF NOT EXISTS (
        SELECT 1 FROM information_schema.STATISTICS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'column_info'
          AND INDEX_NAME = 'idx_datasource_id'
    ) THEN
        ALTER TABLE `column_info` ADD KEY `idx_datasource_id` (`datasource_id`);
    END IF;
    IF NOT EXISTS (
        SELECT 1 FROM information_schema.TABLE_CONSTRAINTS
        WHERE CONSTRAINT_SCHEMA = DATABASE() AND TABLE_NAME = 'column_info'
          AND CONSTRAINT_NAME = 'fk_column_info_table'
    ) THEN
        ALTER TABLE `column_info`
            ADD CONSTRAINT `fk_column_info_table`
            FOREIGN KEY (`table_id`) REFERENCES `table_info` (`id`)
            ON DELETE CASCADE ON UPDATE RESTRICT;
    END IF;
    IF EXISTS (
        SELECT 1 FROM information_schema.STATISTICS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'column_info'
          AND INDEX_NAME = 'uk_datasource_table_column'
    ) THEN
        ALTER TABLE `column_info` DROP INDEX `uk_datasource_table_column`;
    END IF;
    IF EXISTS (
        SELECT 1 FROM information_schema.STATISTICS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'column_info'
          AND INDEX_NAME = 'idx_datasource_table_visible'
    ) THEN
        ALTER TABLE `column_info` DROP INDEX `idx_datasource_table_visible`;
    END IF;
    IF EXISTS (
        SELECT 1 FROM information_schema.STATISTICS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'column_info'
          AND INDEX_NAME = 'idx_datasource_table_visible_column'
    ) THEN
        ALTER TABLE `column_info` DROP INDEX `idx_datasource_table_visible_column`;
    END IF;
    IF old_column_name = 1 THEN
        ALTER TABLE `column_info` DROP COLUMN `table_name`;
    END IF;

    IF EXISTS (
        SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'logical_table_relation'
          AND COLUMN_NAME = 'source_table_id' AND IS_NULLABLE = 'YES'
    ) THEN
        ALTER TABLE `logical_table_relation`
            MODIFY COLUMN `source_table_id` INT NOT NULL COMMENT '源表信息ID';
    END IF;
    IF EXISTS (
        SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'logical_table_relation'
          AND COLUMN_NAME = 'target_table_id' AND IS_NULLABLE = 'YES'
    ) THEN
        ALTER TABLE `logical_table_relation`
            MODIFY COLUMN `target_table_id` INT NOT NULL COMMENT '目标表信息ID';
    END IF;
    IF EXISTS (
        SELECT 1 FROM information_schema.STATISTICS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'logical_table_relation'
          AND INDEX_NAME = 'idx_relation_source_signature'
    ) THEN
        ALTER TABLE `logical_table_relation` DROP INDEX `idx_relation_source_signature`;
    END IF;
    IF EXISTS (
        SELECT 1 FROM information_schema.STATISTICS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'logical_table_relation'
          AND INDEX_NAME = 'idx_relation_source_enabled'
    ) THEN
        ALTER TABLE `logical_table_relation` DROP INDEX `idx_relation_source_enabled`;
    END IF;
    IF EXISTS (
        SELECT 1 FROM information_schema.STATISTICS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'logical_table_relation'
          AND INDEX_NAME = 'idx_relation_source_target_id'
    ) THEN
        ALTER TABLE `logical_table_relation` DROP INDEX `idx_relation_source_target_id`;
    END IF;
    -- These two index names are reused; remove only the legacy definitions.
    IF EXISTS (
        SELECT 1 FROM information_schema.STATISTICS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'logical_table_relation'
          AND INDEX_NAME = 'idx_relation_source_table' AND COLUMN_NAME = 'source_table_name'
    ) THEN
        ALTER TABLE `logical_table_relation` DROP INDEX `idx_relation_source_table`;
    END IF;
    IF EXISTS (
        SELECT 1 FROM information_schema.STATISTICS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'logical_table_relation'
          AND INDEX_NAME = 'idx_relation_source_enabled_id'
          AND COLUMN_NAME = 'source_table_name'
    ) THEN
        ALTER TABLE `logical_table_relation` DROP INDEX `idx_relation_source_enabled_id`;
    END IF;
    IF NOT EXISTS (
        SELECT 1 FROM information_schema.STATISTICS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'logical_table_relation'
          AND INDEX_NAME = 'idx_relation_source_table'
    ) THEN
        ALTER TABLE `logical_table_relation`
            ADD KEY `idx_relation_source_table` (`source_table_id`);
    END IF;
    IF NOT EXISTS (
        SELECT 1 FROM information_schema.STATISTICS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'logical_table_relation'
          AND INDEX_NAME = 'idx_relation_target_table'
    ) THEN
        ALTER TABLE `logical_table_relation`
            ADD KEY `idx_relation_target_table` (`target_table_id`);
    END IF;
    IF NOT EXISTS (
        SELECT 1 FROM information_schema.STATISTICS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'logical_table_relation'
          AND INDEX_NAME = 'idx_relation_source_enabled_id'
    ) THEN
        ALTER TABLE `logical_table_relation`
            ADD KEY `idx_relation_source_enabled_id`
                (`datasource_id`, `source_table_id`, `is_enabled`, `id`);
    END IF;
    IF NOT EXISTS (
        SELECT 1 FROM information_schema.TABLE_CONSTRAINTS
        WHERE CONSTRAINT_SCHEMA = DATABASE() AND TABLE_NAME = 'logical_table_relation'
          AND CONSTRAINT_NAME = 'fk_relation_source_table'
    ) THEN
        ALTER TABLE `logical_table_relation`
            ADD CONSTRAINT `fk_relation_source_table`
            FOREIGN KEY (`source_table_id`) REFERENCES `table_info` (`id`)
            ON DELETE CASCADE ON UPDATE RESTRICT;
    END IF;
    IF NOT EXISTS (
        SELECT 1 FROM information_schema.TABLE_CONSTRAINTS
        WHERE CONSTRAINT_SCHEMA = DATABASE() AND TABLE_NAME = 'logical_table_relation'
          AND CONSTRAINT_NAME = 'fk_relation_target_table'
    ) THEN
        ALTER TABLE `logical_table_relation`
            ADD CONSTRAINT `fk_relation_target_table`
            FOREIGN KEY (`target_table_id`) REFERENCES `table_info` (`id`)
            ON DELETE CASCADE ON UPDATE RESTRICT;
    END IF;
    IF old_source_name = 1 THEN
        ALTER TABLE `logical_table_relation` DROP COLUMN `source_table_name`;
    END IF;
    IF old_target_name = 1 THEN
        ALTER TABLE `logical_table_relation` DROP COLUMN `target_table_name`;
    END IF;
    IF EXISTS (
        SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'logical_table_relation'
          AND COLUMN_NAME = 'source_column_signature'
    ) THEN
        ALTER TABLE `logical_table_relation` DROP COLUMN `source_column_signature`;
    END IF;
    IF EXISTS (
        SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'logical_table_relation'
          AND COLUMN_NAME = 'target_column_signature'
    ) THEN
        ALTER TABLE `logical_table_relation` DROP COLUMN `target_column_signature`;
    END IF;
END$$
DELIMITER ;

CALL `migrate_primary_key_relations`();
DROP PROCEDURE `migrate_primary_key_relations`;

-- Compatibility changes for older metadata schemas follow. They are independently
-- conditional, so they can run after the primary-key migration and on reruns.
SET @migration_sql = IF(
    EXISTS(
        SELECT 1
        FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE()
          AND TABLE_NAME = 'table_info'
          AND COLUMN_NAME = 'data_granularity'
    ),
    'SELECT 1',
    'ALTER TABLE `table_info` ADD COLUMN `data_granularity` VARCHAR(500) DEFAULT NULL COMMENT ''数据粒度（一行代表的业务实体或事件）'' AFTER `table_description`'
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

SET @migration_sql = IF(
    EXISTS(
        SELECT 1
        FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE()
          AND TABLE_NAME = 'column_info'
          AND COLUMN_NAME = 'semantic_type'
    ),
    'SELECT 1',
    'ALTER TABLE `column_info` ADD COLUMN `semantic_type` VARCHAR(32) DEFAULT NULL COMMENT ''语义类型：IDENTIFIER/DIMENSION/MEASURE/TIME/LOCATION'' AFTER `column_description`'
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

SET @migration_sql = IF(
    EXISTS(
        SELECT 1
        FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE()
          AND TABLE_NAME = 'sys_user'
          AND COLUMN_NAME = 'is_super_admin'
    ),
    'SELECT 1',
    'ALTER TABLE `sys_user` ADD COLUMN `is_super_admin` TINYINT(1) NOT NULL DEFAULT 0 COMMENT ''是否超级管理员:0否,1是'' AFTER `role_id`'
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

-- sys_user 审计字段：creator_id / create_time / updater_id / update_time / is_deleted
SET @migration_sql = IF(
    EXISTS(
        SELECT 1
        FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE()
          AND TABLE_NAME = 'sys_user'
          AND COLUMN_NAME = 'creator_id'
    ),
    'SELECT 1',
    'ALTER TABLE `sys_user` ADD COLUMN `creator_id` BIGINT DEFAULT NULL COMMENT ''创建人ID'' AFTER `status`'
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

SET @migration_sql = IF(
    EXISTS(
        SELECT 1
        FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE()
          AND TABLE_NAME = 'sys_user'
          AND COLUMN_NAME = 'create_time'
    ),
    'SELECT 1',
    'ALTER TABLE `sys_user` ADD COLUMN `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT ''创建时间'' AFTER `creator_id`'
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

SET @migration_sql = IF(
    EXISTS(
        SELECT 1
        FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE()
          AND TABLE_NAME = 'sys_user'
          AND COLUMN_NAME = 'updater_id'
    ),
    'SELECT 1',
    'ALTER TABLE `sys_user` ADD COLUMN `updater_id` BIGINT DEFAULT NULL COMMENT ''修改人ID'' AFTER `create_time`'
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

SET @migration_sql = IF(
    EXISTS(
        SELECT 1
        FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE()
          AND TABLE_NAME = 'sys_user'
          AND COLUMN_NAME = 'update_time'
    ),
    'SELECT 1',
    'ALTER TABLE `sys_user` ADD COLUMN `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT ''更新时间'' AFTER `updater_id`'
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

SET @migration_sql = IF(
    EXISTS(
        SELECT 1
        FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE()
          AND TABLE_NAME = 'sys_user'
          AND COLUMN_NAME = 'is_deleted'
    ),
    'SELECT 1',
    'ALTER TABLE `sys_user` ADD COLUMN `is_deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT ''逻辑删除标记:0-未删除,1-已删除'' AFTER `update_time`'
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

-- metric_info 业务属性：保留旧表达式及数值，不猜测单位、币种和结果类型。
SET @migration_sql = IF(
    EXISTS(
        SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'metric_info'
          AND COLUMN_NAME = 'calculation_type'
    ),
    'SELECT 1',
    'ALTER TABLE `metric_info` ADD COLUMN `calculation_type` VARCHAR(32) NOT NULL DEFAULT ''EXPRESSION'' COMMENT ''计算方式:EXPRESSION/DISTINCT_COUNT/RATIO/SNAPSHOT'' AFTER `time_field`'
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

SET @migration_sql = IF(
    EXISTS(
        SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'metric_info'
          AND COLUMN_NAME = 'value_type'
    ),
    'SELECT 1',
    'ALTER TABLE `metric_info` ADD COLUMN `value_type` VARCHAR(16) DEFAULT NULL COMMENT ''结果类型:NUMBER/MONEY/PERCENT,NULL表示未配置'' AFTER `calculation_type`'
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

SET @migration_sql = IF(
    EXISTS(
        SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'metric_info'
          AND COLUMN_NAME = 'unit'
    ),
    'SELECT 1',
    'ALTER TABLE `metric_info` ADD COLUMN `unit` VARCHAR(32) DEFAULT NULL COMMENT ''标准结果单位,如元/人/次,百分比比值为1'' AFTER `value_type`'
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

SET @migration_sql = IF(
    EXISTS(
        SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'metric_info'
          AND COLUMN_NAME = 'result_multiplier'
    ),
    'SELECT 1',
    'ALTER TABLE `metric_info` ADD COLUMN `result_multiplier` DECIMAL(24,12) NOT NULL DEFAULT 1 COMMENT ''标准结果=度量表达式原始结果乘以此倍率'' AFTER `unit`'
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

SET @migration_sql = IF(
    EXISTS(
        SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'metric_info'
          AND COLUMN_NAME = 'currency_code'
    ),
    'SELECT 1',
    'ALTER TABLE `metric_info` ADD COLUMN `currency_code` VARCHAR(3) DEFAULT NULL COMMENT ''金额币种代码,如CNY/USD'' AFTER `result_multiplier`'
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

-- metric_info 审计字段：creator_id / updater_id
SET @migration_sql = IF(
    EXISTS(
        SELECT 1
        FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE()
          AND TABLE_NAME = 'metric_info'
          AND COLUMN_NAME = 'creator_id'
    ),
    'SELECT 1',
    'ALTER TABLE `metric_info` ADD COLUMN `creator_id` BIGINT DEFAULT NULL COMMENT ''创建人ID'' AFTER `description`'
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

SET @migration_sql = IF(
    EXISTS(
        SELECT 1
        FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE()
          AND TABLE_NAME = 'metric_info'
          AND COLUMN_NAME = 'updater_id'
    ),
    'SELECT 1',
    'ALTER TABLE `metric_info` ADD COLUMN `updater_id` BIGINT DEFAULT NULL COMMENT ''修改人ID'' AFTER `create_time`'
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

-- 逻辑删除后保留行以便审计：同 key 软删后允许重新创建，唯一键改为普通索引
SET @migration_sql = IF(
    EXISTS(
        SELECT 1
        FROM information_schema.STATISTICS
        WHERE TABLE_SCHEMA = DATABASE()
          AND TABLE_NAME = 'metric_info'
          AND INDEX_NAME = 'uk_datasource_metric_key'
    ),
    'ALTER TABLE `metric_info` DROP INDEX `uk_datasource_metric_key`, ADD KEY `idx_datasource_metric_key` (`datasource_id`, `metric_key`)',
    IF(
        EXISTS(
            SELECT 1
            FROM information_schema.STATISTICS
            WHERE TABLE_SCHEMA = DATABASE()
              AND TABLE_NAME = 'metric_info'
              AND INDEX_NAME = 'idx_datasource_metric_key'
        ),
        'SELECT 1',
        'ALTER TABLE `metric_info` ADD KEY `idx_datasource_metric_key` (`datasource_id`, `metric_key`)'
    )
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

-- 回答数据证据快照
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

-- Role permissions: no automatic grants; super administrators configure existing roles.
CREATE TABLE IF NOT EXISTS sys_role_permission (
    role_id INT NOT NULL,
    permission_code VARCHAR(100) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (role_id, permission_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='角色功能权限';

-- Datasource audit fields and logical deletion; existing rows remain visible.
SET @migration_sql = IF(
    EXISTS(
        SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'datasource'
          AND COLUMN_NAME = 'updater_id'
    ),
    'SELECT 1',
    'ALTER TABLE `datasource` ADD COLUMN `updater_id` BIGINT(20) DEFAULT NULL COMMENT ''更新者ID'''
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

SET @migration_sql = IF(
    EXISTS(
        SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'datasource'
          AND COLUMN_NAME = 'is_deleted'
    ),
    'SELECT 1',
    'ALTER TABLE `datasource` ADD COLUMN `is_deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT ''是否已删除'''
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

-- CSV source type; legacy JDBC sources keep their existing behavior.
SET @migration_sql = IF(
    EXISTS(SELECT 1 FROM information_schema.COLUMNS
           WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'datasource' AND COLUMN_NAME = 'source_type'),
    'SELECT 1',
    'ALTER TABLE `datasource` ADD COLUMN `source_type` VARCHAR(20) NOT NULL DEFAULT ''DATABASE'''
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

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

-- Upgrade environments that already enabled CSV imports. Stop older backend instances first.
SET @migration_sql = IF(
    EXISTS(SELECT 1 FROM information_schema.COLUMNS
           WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'csv_import' AND COLUMN_NAME = 'attempt_id'),
    'SELECT 1',
    'ALTER TABLE `csv_import` ADD COLUMN `attempt_id` CHAR(32) NOT NULL DEFAULT '''' COMMENT ''执行批次标识'''
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

SET @migration_sql = IF(
    EXISTS(SELECT 1 FROM information_schema.COLUMNS
           WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'csv_import' AND COLUMN_NAME = 'submitted_by'),
    'SELECT 1',
    'ALTER TABLE `csv_import` ADD COLUMN `submitted_by` INT DEFAULT NULL COMMENT ''本次提交执行的用户ID'''
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;
UPDATE csv_import SET submitted_by = creator_id WHERE submitted_by IS NULL;

-- 会话数据源范围使用逻辑删除和 MP 审计字段；id 作为单列主键，业务列只保留普通索引。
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

-- 为 MyBatis-Plus 提供单列 @TableId；兼容旧 session_id 主键和 (session_id, datasource_id) 复合主键。
SET @migration_sql = IF(
    EXISTS(
        SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'session_datasource'
          AND COLUMN_NAME = 'id'
    ),
    'SELECT 1',
    'ALTER TABLE `session_datasource` ADD COLUMN `id` BIGINT NOT NULL AUTO_INCREMENT FIRST, ADD UNIQUE KEY `uk_session_datasource_id` (`id`)'
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

SET @migration_sql = IF(
    EXISTS(
        SELECT 1 FROM information_schema.STATISTICS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'session_datasource'
          AND INDEX_NAME = 'PRIMARY' AND COLUMN_NAME = 'session_id'
    ),
    'ALTER TABLE `session_datasource` DROP PRIMARY KEY',
    'SELECT 1'
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

SET @migration_sql = IF(
    EXISTS(
        SELECT 1 FROM information_schema.STATISTICS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'session_datasource'
          AND INDEX_NAME = 'PRIMARY'
    ),
    'SELECT 1',
    'ALTER TABLE `session_datasource` ADD PRIMARY KEY (`id`)'
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

SET @migration_sql = IF(
    EXISTS(
        SELECT 1 FROM information_schema.STATISTICS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'session_datasource'
          AND INDEX_NAME = 'uk_session_datasource_id'
    ),
    'ALTER TABLE `session_datasource` DROP INDEX `uk_session_datasource_id`',
    'SELECT 1'
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

SET @migration_sql = IF(
    EXISTS(
        SELECT 1 FROM information_schema.STATISTICS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'session_datasource'
          AND INDEX_NAME = 'idx_session_datasource'
    ),
    'SELECT 1',
    'ALTER TABLE `session_datasource` ADD KEY `idx_session_datasource` (`session_id`, `datasource_id`)'
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

SET @migration_sql = IF(
    EXISTS(
        SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'session_datasource'
          AND COLUMN_NAME = 'creator_id'
    ),
    'SELECT 1',
    'ALTER TABLE `session_datasource` ADD COLUMN `creator_id` BIGINT DEFAULT NULL COMMENT ''创建人ID'''
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

SET @migration_sql = IF(
    EXISTS(
        SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'session_datasource'
          AND COLUMN_NAME = 'updater_id'
    ),
    'SELECT 1',
    'ALTER TABLE `session_datasource` ADD COLUMN `updater_id` BIGINT DEFAULT NULL COMMENT ''修改人ID'''
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

SET @migration_sql = IF(
    EXISTS(
        SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'session_datasource'
          AND COLUMN_NAME = 'is_deleted'
    ),
    'SELECT 1',
    'ALTER TABLE `session_datasource` ADD COLUMN `is_deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT ''逻辑删除标记:0-未删除,1-已删除'''
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

-- 普通视图与表共用语义元数据和授权；历史对象在下次同步时刷新实际类型。
SET @migration_sql = IF(
    EXISTS(
        SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'table_info'
          AND COLUMN_NAME = 'object_type'
    ),
    'SELECT 1',
    'ALTER TABLE `table_info` ADD COLUMN `object_type` VARCHAR(16) NOT NULL DEFAULT ''TABLE'' COMMENT ''数据库对象类型：TABLE/VIEW'' AFTER `table_name`'
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

-- 业务唯一键独立于物理主键，物理同步保留管理员配置。
SET @migration_sql = IF(
    EXISTS(
        SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'table_info'
          AND COLUMN_NAME = 'business_key_columns_json'
    ),
    'SELECT 1',
    'ALTER TABLE `table_info` ADD COLUMN `business_key_columns_json` TEXT COMMENT ''管理员声明的业务唯一键字段（JSON数组，不创建物理约束）'' AFTER `data_granularity`'
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

-- 用户个人访问令牌（PAT）：只保存哈希，明文仅在创建时返回一次。
CREATE TABLE IF NOT EXISTS `user_pat` (
    `id`            BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `user_id`       INT NOT NULL COMMENT '用户ID，关联 sys_user.id',
    `name`          VARCHAR(64) NOT NULL COMMENT '令牌名称',
    `token_prefix`  VARCHAR(16) NOT NULL COMMENT '令牌前缀，用于列表展示',
    `token_hash`    CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT 'SHA-256 十六进制哈希',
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

SET @migration_sql = IF(
    EXISTS(
        SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'metric_clarification'
          AND COLUMN_NAME = 'resolved_metrics_json'
    ),
    'SELECT 1',
    'ALTER TABLE `metric_clarification` ADD COLUMN `resolved_metrics_json` JSON NULL COMMENT ''当前会话按数据源记录的已读取指标版本'''
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

-- Metric dependency definitions; existing SQL definitions are preserved.

SET @migration_sql = IF(
    EXISTS(
        SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'metric_info'
          AND COLUMN_NAME = 'definition_type'
    ),
    'SELECT 1',
    'ALTER TABLE `metric_info` ADD COLUMN `definition_type` VARCHAR(16) NOT NULL DEFAULT ''SQL'''
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

SET @migration_sql = IF(
    EXISTS(
        SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'metric_info'
          AND COLUMN_NAME = 'source_table_id'
    ),
    'SELECT 1',
    'ALTER TABLE `metric_info` ADD COLUMN `source_table_id` INT DEFAULT NULL'
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

-- 会话键与快照目录一致，区分大小写。关联表使用相同排序规则，避免跨表比较冲突。
SET @migration_sql = IF(EXISTS(
    SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'report' AND COLUMN_NAME = 'session_id' AND COLLATION_NAME <> 'utf8mb4_bin'
), 'ALTER TABLE `report` MODIFY COLUMN `session_id` VARCHAR(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL COMMENT ''会话ID''', 'SELECT 1');
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

SET @migration_sql = IF(EXISTS(
    SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'table_export' AND COLUMN_NAME = 'session_id' AND COLLATION_NAME <> 'utf8mb4_bin'
), 'ALTER TABLE `table_export` MODIFY COLUMN `session_id` VARCHAR(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL COMMENT ''session id''', 'SELECT 1');
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

SET @migration_sql = IF(EXISTS(
    SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'agentscope_sessions' AND COLUMN_NAME = 'session_id' AND COLLATION_NAME <> 'utf8mb4_bin'
), 'ALTER TABLE `agentscope_sessions` MODIFY COLUMN `session_id` VARCHAR(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL', 'SELECT 1');
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

SET @migration_sql = IF(EXISTS(
    SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'session_datasource' AND COLUMN_NAME = 'session_id' AND COLLATION_NAME <> 'utf8mb4_bin'
), 'ALTER TABLE `session_datasource` MODIFY COLUMN `session_id`    VARCHAR(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL COMMENT ''会话ID''', 'SELECT 1');
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

SET @migration_sql = IF(EXISTS(
    SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'answer_provenance' AND COLUMN_NAME = 'session_id' AND COLLATION_NAME <> 'utf8mb4_bin'
), 'ALTER TABLE `answer_provenance` MODIFY COLUMN `session_id` VARCHAR(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL COMMENT ''会话ID''', 'SELECT 1');
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

SET @migration_sql = IF(EXISTS(
    SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'user_session' AND COLUMN_NAME = 'session_id' AND COLLATION_NAME <> 'utf8mb4_bin'
), 'ALTER TABLE `user_session` MODIFY COLUMN `session_id` VARCHAR(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL COMMENT ''会话ID（对应 agentscope_sessions.session_id）''', 'SELECT 1');
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

SET @migration_sql = IF(EXISTS(
    SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'metric_clarification' AND COLUMN_NAME = 'session_id' AND COLLATION_NAME <> 'utf8mb4_bin'
), 'ALTER TABLE `metric_clarification` MODIFY COLUMN `session_id` VARCHAR(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL', 'SELECT 1');
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

-- Resolve duplicate owners before adding the constraint; never choose an owner automatically.
-- SELECT session_id, COUNT(*) FROM user_session GROUP BY session_id HAVING COUNT(*) > 1;
SET @migration_sql = IF(
    EXISTS(
        SELECT 1 FROM information_schema.STATISTICS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'user_session'
          AND INDEX_NAME = 'uk_session_id' AND NON_UNIQUE = 0
    ),
    'SELECT 1',
    'ALTER TABLE `user_session` ADD UNIQUE KEY `uk_session_id` (`session_id`)'
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

-- Lightweight session index: never derive list titles from conversation payloads at request time.

SET @migration_sql = IF(EXISTS(SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'user_session' AND COLUMN_NAME = 'title'), 'SELECT 1', 'ALTER TABLE user_session ADD COLUMN title VARCHAR(30) DEFAULT NULL COMMENT ''First user message title''');
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

SET @migration_sql = IF(EXISTS(SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'user_session' AND COLUMN_NAME = 'last_active_at'), 'SELECT 1', 'ALTER TABLE user_session ADD COLUMN last_active_at DATETIME DEFAULT NULL COMMENT ''Last persisted message time''');
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

SET @migration_sql = IF(EXISTS(SELECT 1 FROM information_schema.STATISTICS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'user_session' AND INDEX_NAME = 'idx_user_session_activity'), 'SELECT 1', 'ALTER TABLE user_session ADD KEY idx_user_session_activity (user_id, last_active_at, session_id)');
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

SET @migration_sql = IF(EXISTS(SELECT 1 FROM information_schema.STATISTICS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'user_session' AND INDEX_NAME = 'idx_session_activity'), 'SELECT 1', 'ALTER TABLE user_session ADD KEY idx_session_activity (last_active_at, session_id)');
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

-- Backfill activity using row timestamps only. The AgentScope table may not exist on a fresh installation.

SET @migration_sql = IF(EXISTS(SELECT 1 FROM information_schema.TABLES WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'agentscope_sessions'), 'UPDATE user_session u
JOIN (
    SELECT session_id, MAX(updated_at) AS last_active_at
    FROM agentscope_sessions
    WHERE state_key = ''memory_messages''
      AND session_id LIKE ''AGENTSCOPE!_%'' ESCAPE ''!''
    GROUP BY session_id
) s ON s.session_id = u.session_id
SET u.last_active_at = s.last_active_at
WHERE u.last_active_at IS NULL', 'SELECT 1');
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

-- One-time legacy title backfill. JSON is inspected only during migration, never by listSessions.

SET @migration_sql = IF(EXISTS(SELECT 1 FROM information_schema.TABLES WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'agentscope_sessions'), 'UPDATE user_session u
JOIN (
    SELECT session_id, MIN(item_index) AS first_user_index
    FROM agentscope_sessions
    WHERE state_key = ''memory_messages''
      AND session_id LIKE ''AGENTSCOPE!_%'' ESCAPE ''!''
      AND LOWER(JSON_UNQUOTE(JSON_EXTRACT(
          IF(JSON_VALID(state_data), state_data, ''{}''), ''$.role''))) = ''user''
    GROUP BY session_id
) first_user ON first_user.session_id = u.session_id
JOIN agentscope_sessions m
  ON m.session_id = first_user.session_id
 AND m.state_key = ''memory_messages''
 AND m.item_index = first_user.first_user_index
SET u.title = LEFT(TRIM(JSON_UNQUOTE(JSON_EXTRACT(
    IF(JSON_VALID(m.state_data), m.state_data, ''{}''), ''$.content[0].text''))), 30)
WHERE (u.title IS NULL OR u.title = '''')
  AND JSON_TYPE(JSON_EXTRACT(IF(JSON_VALID(m.state_data), m.state_data, ''{}''),
                            ''$.content[0].text'')) = ''STRING''', 'SELECT 1');
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

-- 角色功能权限变更日志，只追加，不提供更新和删除入口。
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

-- 模型接入点、模型配置与会话模型绑定（MySQL 5.7）。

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

SET @migration_sql = IF(EXISTS(SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'user_session' AND COLUMN_NAME = 'model_config_id'), 'SELECT 1', 'ALTER TABLE user_session ADD COLUMN model_config_id INT DEFAULT NULL COMMENT ''会话绑定模型配置ID；创建后不可切换''');
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

-- 为角色功能权限表补充单列主键与审计字段；组合键改为普通索引，配合逻辑删除保留历史行。
SET @migration_sql = IF(
    EXISTS(
        SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_role_permission'
          AND COLUMN_NAME = 'id'
    ),
    'SELECT 1',
    'ALTER TABLE `sys_role_permission` ADD COLUMN `id` BIGINT NOT NULL AUTO_INCREMENT FIRST, ADD UNIQUE KEY `uk_sys_role_permission_id` (`id`)'
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

SET @migration_sql = IF(
    EXISTS(
        SELECT 1 FROM information_schema.STATISTICS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_role_permission'
          AND INDEX_NAME = 'PRIMARY' AND COLUMN_NAME = 'role_id'
    ),
    'ALTER TABLE `sys_role_permission` DROP PRIMARY KEY',
    'SELECT 1'
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

SET @migration_sql = IF(
    EXISTS(
        SELECT 1 FROM information_schema.STATISTICS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_role_permission'
          AND INDEX_NAME = 'PRIMARY'
    ),
    'SELECT 1',
    'ALTER TABLE `sys_role_permission` ADD PRIMARY KEY (`id`)'
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

SET @migration_sql = IF(
    EXISTS(
        SELECT 1 FROM information_schema.STATISTICS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_role_permission'
          AND INDEX_NAME = 'uk_sys_role_permission_id'
    ),
    'ALTER TABLE `sys_role_permission` DROP INDEX `uk_sys_role_permission_id`',
    'SELECT 1'
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

SET @migration_sql = IF(
    EXISTS(
        SELECT 1 FROM information_schema.STATISTICS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_role_permission'
          AND INDEX_NAME = 'idx_role_permission'
    ),
    'SELECT 1',
    'ALTER TABLE `sys_role_permission` ADD KEY `idx_role_permission` (`role_id`, `permission_code`)'
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

SET @migration_sql = IF(
    EXISTS(
        SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_role_permission'
          AND COLUMN_NAME = 'creator_id'
    ),
    'SELECT 1',
    'ALTER TABLE `sys_role_permission` ADD COLUMN `creator_id` BIGINT DEFAULT NULL COMMENT ''创建人ID'''
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

SET @migration_sql = IF(
    EXISTS(
        SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_role_permission'
          AND COLUMN_NAME = 'updater_id'
    ),
    'SELECT 1',
    'ALTER TABLE `sys_role_permission` ADD COLUMN `updater_id` BIGINT DEFAULT NULL COMMENT ''修改人ID'''
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

SET @migration_sql = IF(
    EXISTS(
        SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_role_permission'
          AND COLUMN_NAME = 'update_time'
    ),
    'SELECT 1',
    'ALTER TABLE `sys_role_permission` ADD COLUMN `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT ''更新时间'''
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

SET @migration_sql = IF(
    EXISTS(
        SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_role_permission'
          AND COLUMN_NAME = 'is_deleted'
    ),
    'SELECT 1',
    'ALTER TABLE `sys_role_permission` ADD COLUMN `is_deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT ''逻辑删除标记:0-未删除,1-已删除'''
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

-- 角色表补充审计字段与逻辑删除。
SET @migration_sql = IF(
    EXISTS(
        SELECT 1 FROM information_schema.STATISTICS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_role'
          AND INDEX_NAME = 'uk_name'
    ),
    'ALTER TABLE `sys_role` DROP INDEX `uk_name`, ADD KEY `idx_name` (`name`)',
    IF(
        EXISTS(
            SELECT 1 FROM information_schema.STATISTICS
            WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_role'
              AND INDEX_NAME = 'idx_name'
        ),
        'SELECT 1',
        'ALTER TABLE `sys_role` ADD KEY `idx_name` (`name`)'
    )
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

SET @migration_sql = IF(
    EXISTS(
        SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_role'
          AND COLUMN_NAME = 'creator_id'
    ),
    'SELECT 1',
    'ALTER TABLE `sys_role` ADD COLUMN `creator_id` BIGINT DEFAULT NULL COMMENT ''创建人ID'''
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;
SET @migration_sql = IF(
    EXISTS(
        SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_role'
          AND COLUMN_NAME = 'updater_id'
    ),
    'SELECT 1',
    'ALTER TABLE `sys_role` ADD COLUMN `updater_id` BIGINT DEFAULT NULL COMMENT ''修改人ID'''
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;
SET @migration_sql = IF(
    EXISTS(
        SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_role'
          AND COLUMN_NAME = 'is_deleted'
    ),
    'SELECT 1',
    'ALTER TABLE `sys_role` ADD COLUMN `is_deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT ''逻辑删除标记:0-未删除,1-已删除'''
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

-- 角色表列授权补充审计字段；唯一键改为普通索引以配合逻辑删除。
SET @migration_sql = IF(
    EXISTS(
        SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'role_table_permission'
          AND COLUMN_NAME = 'creator_id'
    ),
    'SELECT 1',
    'ALTER TABLE `role_table_permission` ADD COLUMN `creator_id` BIGINT DEFAULT NULL COMMENT ''创建人ID'''
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;
SET @migration_sql = IF(
    EXISTS(
        SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'role_table_permission'
          AND COLUMN_NAME = 'updater_id'
    ),
    'SELECT 1',
    'ALTER TABLE `role_table_permission` ADD COLUMN `updater_id` BIGINT DEFAULT NULL COMMENT ''修改人ID'''
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;
SET @migration_sql = IF(
    EXISTS(
        SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'role_table_permission'
          AND COLUMN_NAME = 'update_time'
    ),
    'SELECT 1',
    'ALTER TABLE `role_table_permission` ADD COLUMN `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT ''更新时间'''
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;
SET @migration_sql = IF(
    EXISTS(
        SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'role_table_permission'
          AND COLUMN_NAME = 'is_deleted'
    ),
    'SELECT 1',
    'ALTER TABLE `role_table_permission` ADD COLUMN `is_deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT ''逻辑删除标记:0-未删除,1-已删除'''
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;
SET @migration_sql = IF(
    EXISTS(
        SELECT 1 FROM information_schema.STATISTICS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'role_table_permission'
          AND INDEX_NAME = 'uk_role_ds_table'
    ),
    'ALTER TABLE `role_table_permission` DROP INDEX `uk_role_ds_table`, ADD KEY `idx_role_ds_table` (`role_id`, `datasource_id`, `table_name`)',
    IF(
        EXISTS(
            SELECT 1 FROM information_schema.STATISTICS
            WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'role_table_permission'
              AND INDEX_NAME = 'idx_role_ds_table'
        ),
        'SELECT 1',
        'ALTER TABLE `role_table_permission` ADD KEY `idx_role_ds_table` (`role_id`, `datasource_id`, `table_name`)'
    )
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

-- 角色隐藏列补充审计字段；唯一键改为普通索引以配合逻辑删除。
SET @migration_sql = IF(
    EXISTS(
        SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'role_hidden_column'
          AND COLUMN_NAME = 'creator_id'
    ),
    'SELECT 1',
    'ALTER TABLE `role_hidden_column` ADD COLUMN `creator_id` BIGINT DEFAULT NULL COMMENT ''创建人ID'''
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;
SET @migration_sql = IF(
    EXISTS(
        SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'role_hidden_column'
          AND COLUMN_NAME = 'updater_id'
    ),
    'SELECT 1',
    'ALTER TABLE `role_hidden_column` ADD COLUMN `updater_id` BIGINT DEFAULT NULL COMMENT ''修改人ID'''
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;
SET @migration_sql = IF(
    EXISTS(
        SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'role_hidden_column'
          AND COLUMN_NAME = 'update_time'
    ),
    'SELECT 1',
    'ALTER TABLE `role_hidden_column` ADD COLUMN `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT ''更新时间'''
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;
SET @migration_sql = IF(
    EXISTS(
        SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'role_hidden_column'
          AND COLUMN_NAME = 'is_deleted'
    ),
    'SELECT 1',
    'ALTER TABLE `role_hidden_column` ADD COLUMN `is_deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT ''逻辑删除标记:0-未删除,1-已删除'''
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;
SET @migration_sql = IF(
    EXISTS(
        SELECT 1 FROM information_schema.STATISTICS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'role_hidden_column'
          AND INDEX_NAME = 'uk_role_ds_table_col'
    ),
    'ALTER TABLE `role_hidden_column` DROP INDEX `uk_role_ds_table_col`, ADD KEY `idx_role_ds_table_col` (`role_id`, `datasource_id`, `table_name`, `column_name`)',
    IF(
        EXISTS(
            SELECT 1 FROM information_schema.STATISTICS
            WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'role_hidden_column'
              AND INDEX_NAME = 'idx_role_ds_table_col'
        ),
        'SELECT 1',
        'ALTER TABLE `role_hidden_column` ADD KEY `idx_role_ds_table_col` (`role_id`, `datasource_id`, `table_name`, `column_name`)'
    )
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

-- 个人访问令牌能力范围：1 问数，2 语义层维护；历史令牌默认仅问数。
SET @migration_sql = IF(
    EXISTS(
        SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'user_pat'
          AND COLUMN_NAME = 'scope'
    ),
    'SELECT 1',
    'ALTER TABLE `user_pat` ADD COLUMN `scope` INT NOT NULL DEFAULT 1 COMMENT ''能力位掩码:1问数,2语义层维护'' AFTER `token_hash`'
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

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

-- 用户登录安全增强：首次改密标记与 JWT 会话版本。
SET @migration_sql = IF(
    EXISTS(
        SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_user'
          AND COLUMN_NAME = 'must_change_password'
    ),
    'SELECT 1',
    'ALTER TABLE `sys_user` ADD COLUMN `must_change_password` TINYINT(1) NOT NULL DEFAULT 0 COMMENT ''是否必须修改密码:0否,1是'' AFTER `status`'
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;
SET @migration_sql = IF(
    EXISTS(
        SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_user'
          AND COLUMN_NAME = 'token_version'
    ),
    'SELECT 1',
    'ALTER TABLE `sys_user` ADD COLUMN `token_version` INT NOT NULL DEFAULT 0 COMMENT ''JWT会话版本，改密或重置密码时递增'' AFTER `must_change_password`'
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

-- JDBC 驱动管理：驱动由 Maven 仓库解析安装，数据源通过 driver_id 绑定。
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

SET @migration_sql = IF(
    EXISTS(
        SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'datasource'
          AND COLUMN_NAME = 'driver_id'
    ),
    'SELECT 1',
    'ALTER TABLE `datasource` ADD COLUMN `driver_id` INT(11) DEFAULT NULL COMMENT ''JDBC驱动ID'' AFTER `type`'
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

-- PostgreSQL 数据源可选 schema，通过 currentSchema 参数生效。
SET @migration_sql = IF(
    EXISTS(
        SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'datasource'
          AND COLUMN_NAME = 'schema_name'
    ),
    'SELECT 1',
    'ALTER TABLE `datasource` ADD COLUMN `schema_name` VARCHAR(255) DEFAULT NULL COMMENT ''PostgreSQL schema名称'' AFTER `database_name`'
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

-- 异步安装记录保留结构化错误码，便于前端区分坐标不存在、非 JDBC 驱动和仓库网络错误。
SET @migration_sql = IF(
    EXISTS(
        SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'jdbc_driver'
          AND COLUMN_NAME = 'error_code'
    ),
    'SELECT 1',
    'ALTER TABLE `jdbc_driver` ADD COLUMN `error_code` VARCHAR(64) DEFAULT NULL COMMENT ''安装失败错误码'' AFTER `status`'
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

-- 支持上传自定义 JDBC 驱动包：来源与原始文件名；上传驱动没有 Maven 坐标。
SET @migration_sql = IF(
    EXISTS(
        SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'jdbc_driver'
          AND COLUMN_NAME = 'source_type'
    ),
    'SELECT 1',
    'ALTER TABLE `jdbc_driver` ADD COLUMN `source_type` VARCHAR(20) NOT NULL DEFAULT ''MAVEN'' COMMENT ''来源：MAVEN/UPLOAD'' AFTER `name`'
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

SET @migration_sql = IF(
    EXISTS(
        SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'jdbc_driver'
          AND COLUMN_NAME = 'original_file_name'
    ),
    'SELECT 1',
    'ALTER TABLE `jdbc_driver` ADD COLUMN `original_file_name` VARCHAR(500) DEFAULT NULL COMMENT ''上传原始文件名'' AFTER `source_type`'
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

SET @migration_sql = IF(
    EXISTS(
        SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'jdbc_driver'
          AND COLUMN_NAME = 'group_id' AND IS_NULLABLE = 'NO'
    ),
    'ALTER TABLE `jdbc_driver` MODIFY COLUMN `group_id` VARCHAR(255) DEFAULT NULL COMMENT ''Maven groupId'', MODIFY COLUMN `artifact_id` VARCHAR(255) DEFAULT NULL COMMENT ''Maven artifactId'', MODIFY COLUMN `version` VARCHAR(100) DEFAULT NULL COMMENT ''Maven version''',
    'SELECT 1'
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

SET @migration_sql = IF(
    EXISTS(
        SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'jdbc_driver_artifact'
          AND COLUMN_NAME = 'group_id' AND IS_NULLABLE = 'NO'
    ),
    'ALTER TABLE `jdbc_driver_artifact` MODIFY COLUMN `group_id` VARCHAR(255) DEFAULT NULL COMMENT ''Maven groupId'', MODIFY COLUMN `artifact_id` VARCHAR(255) DEFAULT NULL COMMENT ''Maven artifactId'', MODIFY COLUMN `version` VARCHAR(100) DEFAULT NULL COMMENT ''Maven version''',
    'SELECT 1'
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

-- datasource.driver_id 用于驱动使用计数和删除前引用校验，避免扫描整张数据源表。
SET @migration_sql = IF(
    EXISTS(
        SELECT 1 FROM information_schema.STATISTICS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'datasource'
          AND INDEX_NAME = 'idx_datasource_driver'
    ),
    'SELECT 1',
    'ALTER TABLE `datasource` ADD KEY `idx_datasource_driver` (`driver_id`)'
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

-- 内置驱动改为负数 ID；旧版默认内置 MySQL 使用 0，迁移到默认内置驱动 -1。
UPDATE `datasource` SET `driver_id` = -1 WHERE `driver_id` = 0;

-- 凭证加密：数据源密码、连接 URL 与模型 API Key 改为密文存储，字段扩容为 TEXT（仅当仍为 varchar 时执行，可重跑）。
SET @migration_sql = IF(
        EXISTS(
            SELECT 1 FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'datasource'
              AND COLUMN_NAME = 'password'
              AND DATA_TYPE = 'varchar'
        ),
        'ALTER TABLE `datasource` MODIFY COLUMN `password` TEXT DEFAULT NULL COMMENT ''密码（加密存储）''',
        'SELECT 1'
                     );
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;
SET @migration_sql = IF(
        EXISTS(
            SELECT 1 FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'datasource'
              AND COLUMN_NAME = 'connection_url'
              AND DATA_TYPE = 'varchar'
        ),
        'ALTER TABLE `datasource` MODIFY COLUMN `connection_url` TEXT DEFAULT NULL COMMENT ''连接URL（加密存储）''',
        'SELECT 1'
                     );
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;
SET @migration_sql = IF(
        EXISTS(
            SELECT 1 FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'model_config'
              AND COLUMN_NAME = 'api_key'
              AND DATA_TYPE = 'varchar'
        ),
        'ALTER TABLE `model_config` MODIFY COLUMN `api_key` TEXT DEFAULT NULL COMMENT ''API密钥（加密存储）''',
        'SELECT 1'
                     );
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

-- 第三方 OAuth2 绑定登录：删除 sys_user 旧身份源占位字段，新增绑定表与管理员平台配置表。
SET @migration_sql = IF(
    EXISTS(
        SELECT 1 FROM information_schema.STATISTICS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_user'
          AND INDEX_NAME = 'uk_idp'
    ),
    'ALTER TABLE `sys_user` DROP INDEX `uk_idp`',
    'SELECT 1'
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

SET @migration_sql = IF(
    EXISTS(
        SELECT 1 FROM information_schema.STATISTICS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_user'
          AND INDEX_NAME = 'idx_idp'
    ),
    'ALTER TABLE `sys_user` DROP INDEX `idx_idp`',
    'SELECT 1'
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

SET @migration_sql = IF(
    EXISTS(
        SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_user'
          AND COLUMN_NAME = 'idp_user_id'
    ),
    'ALTER TABLE `sys_user` DROP COLUMN `idp_user_id`',
    'SELECT 1'
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

SET @migration_sql = IF(
    EXISTS(
        SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_user'
          AND COLUMN_NAME = 'idp_type'
    ),
    'ALTER TABLE `sys_user` DROP COLUMN `idp_type`',
    'SELECT 1'
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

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

CREATE TABLE IF NOT EXISTS `third_party_auth_provider` (
    `id`                         INT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `code`                       VARCHAR(32) NOT NULL COMMENT '平台稳定标识，创建后不可修改',
    `display_name`               VARCHAR(64) NOT NULL COMMENT '平台显示名称',
    `status`                     VARCHAR(16) NOT NULL DEFAULT 'ACTIVE' COMMENT '状态：ACTIVE/INACTIVE',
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

-- 第三方登录平台配置预留认证适配器类型，用于后续企业微信、CAS、SAML 等非标准协议适配器。
SET @migration_sql = IF(
    EXISTS(
        SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'third_party_auth_provider'
          AND COLUMN_NAME = 'adapter'
    ),
    'SELECT 1',
    'ALTER TABLE `third_party_auth_provider` ADD COLUMN `adapter` VARCHAR(32) NOT NULL DEFAULT ''STANDARD_OAUTH2'' COMMENT ''认证适配器类型'' AFTER `status`'
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

-- 第三方登录平台图标地址，用于登录页和账号绑定页展示平台图标。
SET @migration_sql = IF(
    EXISTS(
        SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'third_party_auth_provider'
          AND COLUMN_NAME = 'icon_url'
    ),
    'SELECT 1',
    'ALTER TABLE `third_party_auth_provider` ADD COLUMN `icon_url` VARCHAR(512) DEFAULT NULL COMMENT ''平台图标地址'' AFTER `display_name`'
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

-- 是否允许用户使用本地用户名密码登录；关闭后仅允许第三方账号登录。
SET @migration_sql = IF(
    EXISTS(
        SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_user'
          AND COLUMN_NAME = 'local_login_enabled'
    ),
    'SELECT 1',
    'ALTER TABLE `sys_user` ADD COLUMN `local_login_enabled` TINYINT(1) NOT NULL DEFAULT 1 COMMENT ''是否允许本地密码登录:0否,1是'' AFTER `must_change_password`'
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

-- 表授权与行策略同生效。停服升级，宽度与 table_info 和 column_info 一致。
SET @migration_sql = IF(
    EXISTS(SELECT 1 FROM information_schema.COLUMNS
           WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'role_hidden_column'
             AND COLUMN_NAME IN ('table_name', 'column_name') AND CHARACTER_MAXIMUM_LENGTH < 255),
    'ALTER TABLE role_hidden_column
        MODIFY table_name VARCHAR(255) NOT NULL COMMENT ''物理表名'',
        MODIFY column_name VARCHAR(255) NOT NULL COMMENT ''列名（记录存在即对角色不可见）''',
    'SELECT 1'
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

-- 两列由同一条 DDL 添加。仅在首次回填期间允许 NULL，便于中断后续跑。
SET @migration_sql = IF(
    EXISTS(SELECT 1 FROM information_schema.COLUMNS
           WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'role_table_permission'
             AND COLUMN_NAME = 'scope_mode'),
    'SELECT 1',
    'ALTER TABLE role_table_permission
        MODIFY table_name VARCHAR(255) NOT NULL COMMENT ''物理表名（与 table_info.table_name 一致）'',
        ADD scope_mode VARCHAR(16) NULL AFTER table_name,
        ADD conditions_json JSON NULL AFTER scope_mode'
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

SET @init_row_grants = EXISTS(
    SELECT 1 FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'role_table_permission'
      AND COLUMN_NAME = 'scope_mode' AND IS_NULLABLE = 'YES'
);
-- 只有从未启用行权限的库可初始化为 ALL。已有独立行规则时先禁止访问，保留原表供转换。
SET @has_row_rules = EXISTS(
    SELECT 1 FROM information_schema.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'role_row_permission'
);
UPDATE role_table_permission
SET scope_mode = IF(@has_row_rules, 'LEGACY', 'ALL'),
    conditions_json = JSON_ARRAY(), update_time = update_time
WHERE @init_row_grants AND scope_mode IS NULL AND conditions_json IS NULL;

SET @migration_sql = IF(
    @init_row_grants,
    'ALTER TABLE role_table_permission
        MODIFY scope_mode VARCHAR(16) NOT NULL COMMENT ''ALL 或 FILTERED'',
        MODIFY conditions_json JSON NOT NULL COMMENT ''行过滤条件数组，ALL 时为空数组''',
    'SELECT 1'
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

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

-- 是否强制角色用户执行敏感操作前二次验证。
SET @migration_sql = IF(
    EXISTS(
        SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_role'
          AND COLUMN_NAME = 'force_second_factor'
    ),
    'SELECT 1',
    'ALTER TABLE `sys_role` ADD COLUMN `force_second_factor` TINYINT(1) NOT NULL DEFAULT 1 COMMENT ''是否强制二次验证:0否,1是'' AFTER `description`'
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

SET @migration_sql = IF(
    EXISTS(
        SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_user'
          AND COLUMN_NAME = 'require_second_factor'
    ),
    'SELECT 1',
    'ALTER TABLE `sys_user` ADD COLUMN `require_second_factor` TINYINT(1) NOT NULL DEFAULT 0 COMMENT ''用户是否要求敏感操作二次验证:0否,1是'' AFTER `local_login_enabled`'
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

SET @migration_sql = IF(
    EXISTS(
        SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_user'
          AND COLUMN_NAME = 'totp_secret'
    ),
    'SELECT 1',
    'ALTER TABLE `sys_user` ADD COLUMN `totp_secret` TEXT NULL COMMENT ''TOTP密钥（加密存储）'' AFTER `require_second_factor`, ADD COLUMN `totp_enabled` TINYINT(1) NOT NULL DEFAULT 0 COMMENT ''是否启用TOTP:0否,1是'' AFTER `totp_secret`, ADD COLUMN `totp_last_used_step` BIGINT DEFAULT NULL COMMENT ''最近成功使用的TOTP时间步，用于防重放'' AFTER `totp_enabled`'
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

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
