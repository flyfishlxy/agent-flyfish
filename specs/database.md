# 数据库迁移与查询规范

## 数据库

- **MySQL**
- ORM：**MyBatis 3.0.3**（原生 MyBatis，**不是** MyBatis-Plus）
- 数据库驱动：`mysql-connector-j`
- 驼峰转下划线映射：`mybatis.configuration.map-underscore-to-camel-case=true`

> **注意**：项目**不使用 MyBatis-Plus**，不要引入 `@TableName`、`@TableId`、`@TableField`、`@EnumSimpleValue`、`BaseMapper<DO>` 等 MyBatis-Plus 特有注解和类。

## 当前数据库表一览

| 表名 | 说明 | 引用模块 |
|------|------|----------|
| `platform_agent` | 智能体配置表 | — |
| `platform_user` | 用户表 | — |
| `platform_conversation` | 对话会话表 | web（ChatPersistenceService） |
| `platform_message` | 消息表 | web（ChatPersistenceService） |
| `platform_notification` | 通知消息表 | — |
| `platform_file` | 文件记录表 | — |
| `platform_task` | 任务表 | — |
| `platform_schedule_timer` | 定时任务表 | — |
| `platform_schedule_normal` | 人工日程表 | — |
| `platform_skill` | Skill配置表 | — |
| `skill_call_stats` | Skill调用统计表 | agent（SkillStatisticsHook） |
| `agent_trace_span` | OTel Span导出表 | web（MySqlSpanExporter） |
| `agentscope_sessions` | AgentScope会话表 | agent（AgentScopeMemoryConfig） |

> 建表语句详见 `docs/schema.sql`。

## PO 类规范

PO 类命名以 `PO` 结尾（如 `ConversationPO`、`MessagePO`），位于 `biz/dal/common/model/po/` 包下。

项目**没有**公共基类（如 `BaseDO`/`BaseIdDO`），每个 PO 独立定义字段。

### 标准字段

| 字段 | 类型 | 说明 |
|------|------|------|
| `pkId` | `Long` | 物理自增主键 |
| `id` | `Long` | 业务ID（基于时间戳生成，有序可排序） |
| `gmtCreated` | `LocalDateTime` | 创建时间 |
| `gmtModified` | `LocalDateTime` | 修改时间 |
| `gmtDeleted` | `LocalDateTime` | 逻辑删除时间（默认 `9999-12-31 23:59:59`，非此值 = 已删除） |
| `isDeleted` | `Integer` | 删除标记（0=未删除，1=已删除） |

**命名规范**：
- Java 字段：小驼峰（`agentCode`、`threadId`）
- 数据库列：下划线（`agent_code`、`thread_id`）
- 自动映射：MyBatis 驼峰转下划线配置

**逻辑删除方式**：通过 `is_deleted = 0` 判断未删除，`gmt_deleted` 记录删除时间。

### PO 类示例

```java
@Data
public class ConversationPO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 物理主键 */
    private Long pkId;

    /** 业务主键 */
    private Long id;

    /** 所属用户ID */
    private String userId;

    /** 关联智能体编码 */
    private String agentCode;

    /** 会话标题 */
    private String title;

    /** SSE通道/线程ID */
    private String threadId;

    /** 会话状态: active/closed/archived */
    private String status;

    /** 最后一条消息时间 */
    private LocalDateTime lastMessageAt;

    /** 消息数量 */
    private Integer messageCount;

    /** 创建时间 */
    private LocalDateTime gmtCreated;

    /** 更新时间 */
    private LocalDateTime gmtModified;

    /** 逻辑删除时间 */
    private LocalDateTime gmtDeleted;

    /** 1=已删除 0=未删除 */
    private Integer isDeleted;
}
```

## Mapper 接口规范

使用原生 MyBatis `@Mapper` 注解，配合 XML 定义 SQL：

```java
@Mapper
public interface ConversationMapper {
    int insert(ConversationPO record);
    ConversationPO selectByThreadId(@Param("threadId") String threadId);
    int updateById(ConversationPO record);
}
```

**分页**：项目无统一分页基类，分页查询在 XML 中手写 `LIMIT ... OFFSET ...`。

## 手写 XML Mapper 规范

XML 文件与 Mapper 接口同目录，放在 `biz/dal/common/mapper/` 包下。

```xml
<resultMap id="BaseResultMap" type="com.flyfish.agent.biz.dal.common.model.po.ConversationPO">
    <result property="pkId" column="pk_id"/>
    <result property="id" column="id"/>
    <result property="userId" column="user_id"/>
    <result property="agentCode" column="agent_code"/>
    <result property="threadId" column="thread_id"/>
    <result property="gmtCreated" column="gmt_created"/>
    <result property="gmtModified" column="gmt_modified"/>
    <result property="gmtDeleted" column="gmt_deleted"/>
    <result property="isDeleted" column="is_deleted"/>
</resultMap>

<!-- 根据 threadId 查询未删除的会话 -->
<select id="selectByThreadId" resultMap="BaseResultMap">
    SELECT pk_id, id, user_id, agent_code, title, thread_id, status,
           last_message_at, message_count, gmt_created, gmt_modified, gmt_deleted, is_deleted
    FROM platform_conversation
    WHERE thread_id = #{threadId} AND is_deleted = 0
    LIMIT 1
</select>

<!-- 更新会话 -->
<update id="updateById">
    UPDATE platform_conversation
    SET title          = #{title},
        last_message_at = #{lastMessageAt},
        message_count  = #{messageCount},
        gmt_modified   = #{gmtModified}
    WHERE id = #{id} AND is_deleted = 0
</update>
```

### 手写 XML 关键陷阱

- **逻辑删除不会自动生效**：必须手动加 `is_deleted = 0` 条件
- **时间戳不会自动填充**：INSERT 需手动设 `gmtCreated = NOW()`，UPDATE 需手动设 `gmtModified = NOW()`
- 比较符转义：`>=` 用 `<![CDATA[ >= ]]>`，`<=` 用 `<![CDATA[ <= ]]>`
- MySQL 语法：分页用 `LIMIT #{pageSize} OFFSET #{offset}`
