# 代码注释规范

基于项目现有代码风格整理，规范新代码的注释标准。

---

## 1. 通用原则

- 注释语言：**中文**
- 解释**为什么**，而非**是什么**
- 修改代码时同步更新注释，避免注释与代码不一致

---

## 2. 类注释

### 标准格式

```java
/**
 * 类定义 Mapper
 *
 * @author zhangsan
 * @since 2025-10-04
 */
```

**标签说明**：

| 标签 | 必须 | 说明 |
|------|------|------|
| `@author` | 是 | 使用姓名或工号，不用 `System` / `hcare-agent` |
| `@since` | 是 | 格式 `yyyy-MM-dd`，创建日期 |

> **注意**：项目中存在 `@date` 和 `@since` 混用的情况，新代码统一使用 `@since`。已有的 `@date` 在修改时顺手替换为 `@since`。

### 各层类注释示例

```java
/**
 * 类定义 Controller
 *
 * @author zhangsan
 * @since 2025-10-04
 */
@RestController
@RequestMapping("/hmscheme/class")
public class ClassDefinitionController { }

/**
 * 类定义 Mapper
 *
 * @author zhangsan
 * @since 2025-10-04
 */
@Mapper
public interface ClassDefinitionMapper { }

/**
 * 知识图谱 Schema 服务实现
 *
 * @author zhangsan
 * @since 2025-10-04
 */
@Slf4j
@Service
public class SchemaServiceImpl implements SchemaService { }
```

---

## 3. 方法注释

### 标准格式

```java
/**
 * 根据类名和命名空间ID查询
 *
 * @param className   类名
 * @param namespaceId 命名空间ID
 * @return 类定义PO，不存在返回null
 */
ClassDefinitionPO selectByClassNameAndNamespaceId(@Param("className") String className, 
                                                   @Param("namespaceId") String namespaceId);
```

**各层方法注释要求**：

| 层级 | 注释要求 | 说明 |
|------|---------|------|
| Controller | **必须** | 每个接口方法必须有 Javadoc，描述接口用途 |
| Service | 推荐 | 公共方法应有注释，特别是领域逻辑 |
| Mapper | 推荐 | 自定义方法建议加注释，通用 CRUD 可省略 |

### Mapper 方法注释示例

```java
/**
 * 插入类定义
 */
int insert(ClassDefinitionPO po);

/**
 * 根据ID逻辑删除
 *
 * @param id        业务ID
 * @param gmtDeleted 删除时间
 */
int deleteById(@Param("id") String id, @Param("gmtDeleted") LocalDateTime gmtDeleted);
```

### 注意

- `@return` 不要留空，必须写返回值说明；如果返回 `Result<Void>` 写 `@return 无`
- `@param` 写参数含义，不要只抄参数名
- MyBatis Mapper 方法中用 `@Param` 标注参数，注释中说明参数含义

---

## 4. 字段注释

PO 类字段**必须有 Javadoc 注释**：

```java
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ClassDefinitionPO {

    /**
     * 物理主键ID
     */
    private Long pkId;
    
    /**
     * 业务ID
     */
    private String id;
    
    /**
     * 命名空间ID
     */
    private String namespaceId;
    
    /**
     * 类名（如"年龄"、"疾病"）
     */
    private String className;
    
    /**
     * 是否是范围值类
     */
    private Boolean isScope;
    
    /**
     * 逻辑删除时间（非null表示已删除）
     */
    private LocalDateTime gmtDeleted;
}
```

**要点**：
- 每个字段都用 `/** ... */` 格式，不用 `//` 行内注释
- 枚举/状态字段需说明各值的含义
- Lombok `@Data` + `@Builder` 替代 getter/setter/builder，但不替代字段注释
- 项目使用原生 MyBatis，PO 类无 `@TableName`/`@TableId` 等注解
- 逻辑删除通过 `gmtDeleted` 字段判断（非null = 已删除），不是布尔 `isDeleted`

---

## 5. 行内注释

使用 `//` 中文行内注释：

```java
// 调用量
Long invokeCount = ...

// 触发率 = 触发量 / 调用量
BigDecimal triggerRate = ...

// 由于需要计算周环比，往前多查一周
LocalDateTime queryStart = start.minusWeeks(1);
```

**要点**：
- 注释与代码之间保持一致，代码修改时注释也要更新
- 避免无意义的注释（如 `// 赋值` `// 判断`）
- 复杂逻辑在上方用多行注释说明步骤（详见第 6 节）

---

## 6. 关键复杂逻辑注释

复杂业务逻辑**必须有注释**。以下情况必须加注释：

### 6.1 必须注释的场景

| 场景 | 说明 |
|------|------|
| 多步骤业务编排 | Service/Manager 中超过 3 步的操作流程 |
| 条件分支含义不直观 | `if/else` 的条件不是简单的空判断或状态判断 |
| 算法或计算公式 | 比率计算、加权逻辑、统计口径 |
| 补偿/兜底逻辑 | 异常降级、重试、回滚策略 |
| 隐式依赖 | 依赖其他服务返回的特定状态、依赖数据初始化顺序 |
| 业务规则硬编码 | 状态码、阈值、过期时间等魔法值 |
| 性能优化 | 缓存策略、批量操作、延迟加载等非显而易见的优化 |

### 6.2 注释风格：步骤注释

```java
public void processSchemaDefinition(ClassDefinitionPO definition) {
    // 1. 校验类名是否重复（同命名空间内）
    boolean exists = classDefinitionMapper.existsByClassNameAndNamespaceId(
        definition.getClassName(), definition.getNamespaceId());
    if (exists) {
        throw AgentFlyfishExceptionCode.COMMON_BIZ_EXP.failure("类名已存在");
    }

    // 2. 生成业务ID并插入
    definition.setId(UlidCreator.getMonotonicUlid().toLowerCase());
    classDefinitionMapper.insert(definition);

    // 3. 如果是范围值类，自动触发范围值实例生成
    if (Boolean.TRUE.equals(definition.getIsScope())) {
        instanceService.generateScopeInstances(definition);
    }
}
```

### 6.3 注释风格：决策注释

```java
// 使用 ULID 而非 UUID 作为业务主键，ULID 有序且可排序，方便调试和索引
definition.setId(UlidCreator.getMonotonicUlid().toLowerCase());

// 逻辑删除通过 gmtDeleted 时间戳判断，而非布尔字段，可以知道删除时间
classDefinitionMapper.deleteById(id, LocalDateTime.now());
```

### 6.4 反面示例

```java
// ❌ 无意义的注释
int count = list.size(); // 获取大小
if (status == 1) { // 判断状态

// ❌ 只描述做了什么，没有说明为什么
result.setIsScope(true);

// ✅ 说明决策原因
// 标记为范围值类，因为血压值需要按范围分级生成实例（正常/偏高/高血压）
result.setIsScope(true);
```

---

## 7. Mapper XML 注释

使用 XML 注释 `<!-- -->`，**中文**：

```xml
<!-- 用于 select 查询公用抽取的列 -->
<sql id="allFields">
    pk_id, id, namespace_id, class_name, description, is_scope, 
    special_prompt, color, gmt_created, gmt_modified, gmt_deleted
</sql>

<!-- 根据类名和命名空间ID查询（未删除） -->
<select id="selectByClassNameAndNamespaceId" resultType="...ClassDefinitionPO">
    SELECT <include refid="allFields"/>
    FROM class_definition
    WHERE class_name = #{className}
      AND namespace_id = #{namespaceId}
      AND gmt_deleted IS NULL  <!-- 逻辑删除过滤 -->
</select>

<!-- 逻辑删除（设置删除时间） -->
<update id="deleteById">
    UPDATE class_definition
    SET gmt_deleted = #{gmtDeleted}
    WHERE id = #{id} AND gmt_deleted IS NULL
</update>
```

**要点**：
- 每个 `<select>`/`<insert>`/`<update>`/`<delete>` 标签上方加 `<!-- 操作说明 -->`
- 公共 SQL 片段 `<sql>` 加注释说明用途
- 逻辑删除条件：`gmt_deleted IS NULL`（不是 `is_deleted = 0`）
- MySQL 语法：分页用 `LIMIT #{pageSize} OFFSET #{offset}`

---

## 8. TODO/FIXME 标注

```java
// TODO: 后续支持批量导入
// FIXME: 修复分页查询偶发空指针问题
// HACK: 临时兼容旧接口格式，v2.0 后移除
// NOTE: 此处逻辑与知识图谱引擎耦合，修改需谨慎
```

---

## 9. 注释检查清单

### 必须有注释

- [ ] Controller 每个接口方法
- [ ] PO 类每个字段
- [ ] 复杂业务逻辑（Schema 生成、知识图谱流程等）
- [ ] 多步骤编排流程（步骤注释 `// 1. // 2. // 3.`）
- [ ] 非直观的条件分支（说明为什么这样判断）
- [ ] 算法/计算公式/统计口径
- [ ] 补偿/兜底/降级逻辑
- [ ] 隐式依赖和架构决策
- [ ] 业务规则硬编码的魔法值（状态码、阈值、过期时间）
- [ ] 性能优化手段（缓存策略、批量操作）
- [ ] 临时方案（TODO/FIXME/HACK）
- [ ] 手写 XML Mapper 的 SQL 块

### 无需注释

- [ ] Lombok 生成的 getter/setter/builder
- [ ] 自解释的方法名和变量名
- [ ] MyBatis 通用 Mapper 的简单 CRUD
