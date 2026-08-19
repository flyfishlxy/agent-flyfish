-- ============================================================================
-- 1. platform_user  用户表
-- 用途: 存储用户信息（与统一认证系统对齐）
-- 引用: UserService
-- ============================================================================
CREATE TABLE IF NOT EXISTS `platform_user` (
    `pk_id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '自增主键',
    `id`             BIGINT UNSIGNED NOT NULL COMMENT '业务主键',
    `user_id`        VARCHAR(64)  NOT NULL COMMENT '用户ID（登录账号）',
    `user_name`      VARCHAR(128) NOT NULL COMMENT '用户姓名',
    `password`       VARCHAR(256) NOT NULL COMMENT '登录密码（BCrypt加密）',
    `login_id`       VARCHAR(50)  DEFAULT NULL COMMENT '登录id（手机号）',
    `role_code`      VARCHAR(32)  NOT NULL COMMENT '角色编码: leader/auditor/reporter',
    `org_id`         BIGINT UNSIGNED DEFAULT NULL COMMENT '机构ID',
    `org_name`       VARCHAR(256) NOT NULL COMMENT '机构名称',
    `status`         TINYINT      NOT NULL DEFAULT 1 COMMENT '状态: 0-停用 1-启用',
    `last_login_at`  DATETIME     DEFAULT NULL COMMENT '最后登录时间',
    `gmt_created`    DATETIME     NOT NULL COMMENT '创建时间',
    `gmt_modified`   DATETIME     NOT NULL COMMENT '修改时间',
    `gmt_deleted`    DATETIME     NOT NULL DEFAULT '9999-12-31 23:59:59' COMMENT '逻辑删除时间',
    `is_deleted`     TINYINT      NOT NULL DEFAULT 0 COMMENT '1=已删除 0=未删除',
    PRIMARY KEY (`pk_id`),
    UNIQUE KEY `uk_id` (`id`),
    UNIQUE KEY `uk_user_id` (`user_id`, `is_deleted`),
    KEY `idx_user_role` (`role_code`, `is_deleted`),
    KEY `idx_user_org` (`org_id`, `is_deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户表';

-- ============================================================================
-- 2. platform_conversation  对话会话表
-- 用途: 管理用户与AI智能体的对话上下文
-- 引用: ChatPersistenceService
-- ============================================================================
CREATE TABLE IF NOT EXISTS `platform_conversation` (
    `pk_id`           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '自增主键',
    `id`              BIGINT UNSIGNED NOT NULL COMMENT '业务主键',
    `user_id`         VARCHAR(64)  NOT NULL COMMENT '所属用户ID',
    `agent_code`      VARCHAR(32)  DEFAULT NULL COMMENT '关联智能体编码',
    `title`           VARCHAR(256) DEFAULT NULL COMMENT '会话标题（取首条消息摘要或用户自定义）',
    `thread_id`       VARCHAR(128) DEFAULT NULL COMMENT 'SSE通道/线程ID',
    `status`          VARCHAR(16)  NOT NULL DEFAULT 'active' COMMENT '会话状态: active/closed/archived',
    `last_message_at` DATETIME     DEFAULT NULL COMMENT '最后一条消息时间',
    `message_count`   INT          NOT NULL DEFAULT 0 COMMENT '消息数量',
    `workspace_id`    BIGINT UNSIGNED DEFAULT NULL COMMENT '关联工作空间ID',
    `gmt_created`     DATETIME     NOT NULL COMMENT '创建时间',
    `gmt_modified`    DATETIME     NOT NULL COMMENT '修改时间',
    `gmt_deleted`     DATETIME     NOT NULL DEFAULT '9999-12-31 23:59:59' COMMENT '逻辑删除时间',
    `is_deleted`      TINYINT      NOT NULL DEFAULT 0 COMMENT '1=已删除 0=未删除',
    PRIMARY KEY (`pk_id`),
    UNIQUE KEY `uk_conversation_id` (`id`),
    KEY `idx_conv_user_status` (`user_id`, `status`, `is_deleted`),
    KEY `idx_conv_last_msg` (`last_message_at`),
    KEY `idx_conv_thread` (`thread_id`),
    KEY `idx_conv_agent_code` (`agent_code`, `is_deleted`),
    KEY `idx_conversation_workspace` (`workspace_id`, `is_deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='对话会话表';

-- ============================================================================
-- 3. platform_message  消息表
-- 用途: 存储对话中的每条消息（用户输入/AI回复）
-- 引用: ChatPersistenceService
-- ============================================================================
CREATE TABLE IF NOT EXISTS `platform_message` (
    `pk_id`           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '自增主键',
    `id`              BIGINT UNSIGNED NOT NULL COMMENT '业务主键',
    `conversation_id` BIGINT UNSIGNED NOT NULL COMMENT '所属会话ID',
    `role`            VARCHAR(16)  NOT NULL COMMENT '角色: user/bot/system',
    `content`         LONGTEXT     NOT NULL COMMENT '消息内容（纯文本或Markdown）',
    `message_type`    VARCHAR(16)  NOT NULL DEFAULT 'text' COMMENT '消息类型: text/image/file/tool_call/think/output',
    `token_usage`     INT          DEFAULT 0 COMMENT 'Token消耗量',
    `file_ids`        VARCHAR(512) DEFAULT NULL COMMENT '关联文件ID列表(逗号分隔)',
    `model_name`      VARCHAR(64)  DEFAULT NULL COMMENT '使用的模型名称',
    `metadata_json`   TEXT         DEFAULT NULL COMMENT '扩展元数据JSON(tool_calls等)',
    `sort_order`      INT          NOT NULL DEFAULT 0 COMMENT '排序序号（同一会话内递增）',
    `gmt_created`     DATETIME     NOT NULL COMMENT '创建时间',
    `gmt_modified`    DATETIME     NOT NULL COMMENT '修改时间',
    `gmt_deleted`     DATETIME     NOT NULL DEFAULT '9999-12-31 23:59:59' COMMENT '逻辑删除时间',
    `is_deleted`      TINYINT      NOT NULL DEFAULT 0 COMMENT '1=已删除 0=未删除',
    PRIMARY KEY (`pk_id`),
    UNIQUE KEY `uk_message_id` (`id`),
    KEY `idx_msg_conversation_sort` (`conversation_id`, `sort_order`, `is_deleted`),
    KEY `msg_role` (`role`, `is_deleted`),
    KEY `idx_msg_created` (`gmt_created`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='消息表';

-- ============================================================================
-- 4. skill_call_stats  Skill调用统计表
-- 用途: 统计各Skill被各智能体调用的次数
-- 引用: SkillStatisticsHook
-- ============================================================================
CREATE TABLE IF NOT EXISTS `skill_call_stats` (
    `pk_id`         BIGINT       NOT NULL AUTO_INCREMENT COMMENT '物理主键',
    `skill_id`      VARCHAR(128) NOT NULL COMMENT 'Skill唯一标识(skillId)',
    `agent_name`    VARCHAR(128) NOT NULL COMMENT '智能体名称',
    `total_calls`   BIGINT       NOT NULL DEFAULT 0 COMMENT '总调用次数',
    `success_calls` BIGINT       NOT NULL DEFAULT 0 COMMENT '成功调用次数',
    `last_called_at` DATETIME    DEFAULT NULL COMMENT '最近调用时间',
    `gmt_created`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `gmt_modified`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`pk_id`),
    UNIQUE KEY `uk_skill_agent` (`skill_id`, `agent_name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Skill调用统计表';

-- ============================================================================
-- 5. agent_trace_span  OTel Span导出表
-- 用途: 自定义MySqlSpanExporter将OpenTelemetry Span写入MySQL
-- 引用: MySqlSpanExporterConfig
-- ============================================================================
CREATE TABLE IF NOT EXISTS `agent_trace_span` (
    `id`                     BIGINT       NOT NULL AUTO_INCREMENT COMMENT 'PK',
    `trace_id`               VARCHAR(64)  NOT NULL COMMENT 'OTel trace id',
    `span_id`                VARCHAR(32)  NOT NULL COMMENT 'OTel span id',
    `parent_span_id`         VARCHAR(32)  DEFAULT NULL COMMENT 'Parent span id',
    `name`                   VARCHAR(255) NOT NULL COMMENT 'Span name',
    `kind`                   VARCHAR(32)  DEFAULT NULL COMMENT 'Span kind',
    `start_time_unix_nano`   BIGINT       NOT NULL COMMENT 'Start epoch nanos',
    `end_time_unix_nano`     BIGINT       NOT NULL COMMENT 'End epoch nanos',
    `duration_ms`            BIGINT       NOT NULL COMMENT 'Duration in ms',
    `status_code`            VARCHAR(32)  DEFAULT NULL COMMENT 'Span status code',
    `status_message`         VARCHAR(1024) DEFAULT NULL COMMENT 'Status description',
    `service_name`           VARCHAR(255) DEFAULT NULL COMMENT 'Resource service.name',
    `instrumentation_scope`  VARCHAR(255) DEFAULT NULL COMMENT 'Instrumentation scope',
    `attributes_json`        LONGTEXT     COMMENT 'Span attributes json',
    `events_json`            LONGTEXT     COMMENT 'Span events json',
    `resource_json`          LONGTEXT     COMMENT 'Resource attributes json',
    `created_at`             DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT 'Create time',
    PRIMARY KEY (`id`),
    KEY `idx_name_created_at` (`name`, `created_at`),
    KEY `idx_service_created_at` (`service_name`, `created_at`),
    KEY `idx_trace_id` (`trace_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='OTel spans exported by custom MySQL exporter';

-- ============================================================================
-- 6. agentscope_sessions  AgentScope会话持久化表
-- 用途: AgentScope框架自动管理，存储会话状态
-- 引用: AgentScopeMemoryConfig (MysqlSession)
-- 注意: 此表由AgentScope框架自动创建和维护，无需手动管理
-- ============================================================================
CREATE TABLE IF NOT EXISTS `agentscope_sessions` (
    `session_id`  VARCHAR(255) NOT NULL,
    `state_key`   VARCHAR(255) NOT NULL,
    `item_index`  INT          NOT NULL DEFAULT 0,
    `state_data`  LONGTEXT     NOT NULL,
    `created_at`  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `updated_at`  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`session_id`, `state_key`, `item_index`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ============================================================================
-- 7. platform_workspace  工作空间表
-- 用途: 管理用户工作空间（会话分组容器）
-- 引用: WorkspaceService, WorkspaceController
-- ============================================================================
CREATE TABLE IF NOT EXISTS `platform_workspace` (
    `pk_id`        BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '自增主键',
    `id`           BIGINT UNSIGNED NOT NULL COMMENT '业务主键',
    `user_id`      VARCHAR(64)  NOT NULL COMMENT '所属用户ID',
    `name`         VARCHAR(128) NOT NULL COMMENT '工作空间名称',
    `path`         VARCHAR(512) DEFAULT NULL COMMENT '工作空间路径/描述',
    `icon`         VARCHAR(32)  DEFAULT '📁' COMMENT '图标（emoji 或图标名）',
    `color`        VARCHAR(16)  DEFAULT '#3B82F6' COMMENT '颜色标识',
    `description`  TEXT         DEFAULT NULL COMMENT '描述',
    `sort_order`   INT          NOT NULL DEFAULT 0 COMMENT '排序权重',
    `gmt_created`  DATETIME     NOT NULL COMMENT '创建时间',
    `gmt_modified` DATETIME     NOT NULL COMMENT '修改时间',
    `gmt_deleted`  DATETIME     NOT NULL DEFAULT '9999-12-31 23:59:59' COMMENT '逻辑删除时间',
    `is_deleted`   TINYINT      NOT NULL DEFAULT 0 COMMENT '1=已删除 0=未删除',
    PRIMARY KEY (`pk_id`),
    UNIQUE KEY `uk_id` (`id`),
    KEY `idx_workspace_user` (`user_id`, `is_deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='工作空间表';

-- ============================================================================
-- 8. automation_task  自动化任务表
-- 用途: 管理定时/周期自动化任务
-- 引用: AutomationStoreService, AutomationController
-- ============================================================================
CREATE TABLE IF NOT EXISTS `automation_task` (
    `pk_id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '自增主键',
    `id`             VARCHAR(64)  NOT NULL COMMENT '业务主键（ULID）',
    `user_id`        VARCHAR(64)  NOT NULL COMMENT '所属用户ID',
    `name`           VARCHAR(128) NOT NULL COMMENT '任务名称',
    `description`    TEXT         DEFAULT NULL COMMENT '任务描述',
    `type`           VARCHAR(32)  NOT NULL DEFAULT 'standalone' COMMENT 'standalone=独立自动化 / conversation=对话自动化',
    `schedule`       VARCHAR(64)  NOT NULL COMMENT 'cron 表达式',
    `schedule_label` VARCHAR(128) DEFAULT NULL COMMENT '调度描述',
    `prompt`         TEXT         NOT NULL COMMENT '任务提示词',
    `status`         VARCHAR(16)  NOT NULL DEFAULT 'active' COMMENT 'active / paused',
    `total_runs`     INT          NOT NULL DEFAULT 0 COMMENT '总执行次数',
    `success_runs`   INT          NOT NULL DEFAULT 0 COMMENT '成功次数',
    `failed_runs`    INT          NOT NULL DEFAULT 0 COMMENT '失败次数',
    `last_run_at`    DATETIME     DEFAULT NULL COMMENT '最近执行时间',
    `gmt_created`    DATETIME     NOT NULL COMMENT '创建时间',
    `gmt_modified`   DATETIME     NOT NULL COMMENT '修改时间',
    `is_deleted`     TINYINT      NOT NULL DEFAULT 0 COMMENT '1=已删除 0=未删除',
    PRIMARY KEY (`pk_id`),
    UNIQUE KEY `uk_id` (`id`),
    KEY `idx_user` (`user_id`, `is_deleted`),
    KEY `idx_status` (`status`, `is_deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='自动化任务表';

-- ============================================================================
-- 9. automation_run  自动化运行记录表
-- 用途: 记录自动化任务每次执行的详情与结果
-- 引用: AutomationStoreService, AutomationController
-- ============================================================================
CREATE TABLE IF NOT EXISTS `automation_run` (
    `pk_id`         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '自增主键',
    `id`            VARCHAR(64)  NOT NULL COMMENT '业务主键（ULID）',
    `task_id`       VARCHAR(64)  NOT NULL COMMENT '所属任务ID',
    `user_id`       VARCHAR(64)  NOT NULL COMMENT '所属用户ID',
    `status`        VARCHAR(16)  NOT NULL DEFAULT 'running' COMMENT 'running / completed / failed',
    `output`        LONGTEXT     DEFAULT NULL COMMENT '智能体完整回复',
    `result`        TEXT         DEFAULT NULL COMMENT '执行摘要',
    `error`         TEXT         DEFAULT NULL COMMENT '失败错误信息',
    `trigger_type`  VARCHAR(16)  NOT NULL DEFAULT 'manual' COMMENT 'manual / scheduled',
    `thread_id`     VARCHAR(128) DEFAULT NULL COMMENT '关联会话 threadId',
    `agent_id`      VARCHAR(64)  DEFAULT NULL COMMENT '执行的智能体ID',
    `started_at`    DATETIME     DEFAULT NULL COMMENT '开始时间',
    `completed_at`  DATETIME     DEFAULT NULL COMMENT '完成时间',
    `duration_ms`   BIGINT       DEFAULT NULL COMMENT '耗时（毫秒）',
    `gmt_created`   DATETIME     NOT NULL COMMENT '创建时间',
    PRIMARY KEY (`pk_id`),
    UNIQUE KEY `uk_id` (`id`),
    KEY `idx_task_started` (`task_id`, `started_at`),
    KEY `idx_user` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='自动化运行记录表';
