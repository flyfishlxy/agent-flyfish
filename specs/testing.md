# 测试策略与命令

## 现状

项目当前**无自动化测试**（零测试文件），所有验证依赖手动测试。

## 测试框架（推荐引入）

由于项目使用 Spring Boot 3.4.5 + Java 17，应使用：

- **JUnit 5**（Jupiter）——**不是** JUnit 4
- **Mockito** —— Mock 依赖
- Spring Boot 3.x 已内置 JUnit 5 支持

## 运行测试

```bash
# 全量测试
mvn test

# 单个测试类
mvn test -Dtest=ClassName

# 单个测试方法
mvn test -Dtest=ClassName#methodName

# 跳过测试打包
mvn clean package -DskipTests
```

## 测试写法规范

```java
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SchemaServiceImplTest {
    @Mock
    private ClassDefinitionMapper classDefinitionMapper;
    
    @InjectMocks
    private SchemaServiceImpl schemaService;

    @Test
    void shouldReturnClassWhenExistsByNameAndNamespace() {
        // given
        ClassDefinitionPO po = ClassDefinitionPO.builder()
            .id("01JX")
            .className("血压")
            .namespaceId("ns1")
            .build();
        when(classDefinitionMapper.selectByClassNameAndNamespaceId("血压", "ns1"))
            .thenReturn(po);

        // when
        ClassDefinitionPO result = schemaService.findByClassNameAndNamespace("血压", "ns1");

        // then
        assertNotNull(result);
        assertEquals("血压", result.getClassName());
        verify(classDefinitionMapper).selectByClassNameAndNamespaceId("血压", "ns1");
    }
}
```

### JUnit 5 vs JUnit 4 关键差异

| 项目 | JUnit 4（旧） | JUnit 5（本项目使用） |
|------|--------------|---------------------|
| 测试注解 | `@Test` (org.junit) | `@Test` (org.junit.jupiter) |
| 初始化 | `@Before` | `@BeforeEach` |
| Mock 初始化 | `MockitoAnnotations.initMocks(this)` | `@ExtendWith(MockitoExtension.class)` 自动 |
| 断言 | `Assert.assertNotNull()` | `Assertions.assertNotNull()`（可静态导入） |
| 假设 | `Assume.assumeTrue()` | `Assumptions.assumeTrue()` |

**不要**使用 JUnit 4 的 `@Before`、`@RunWith`、`MockitoAnnotations.initMocks(this)` 等 API。

## 关键约定

- 测试类位置：与被测类同包，放在 `src/test/java` 下
- 命名：`XxxImplTest` 或 `XxxTest`
- Mock 初始化：使用 `@ExtendWith(MockitoExtension.class)` + `@Mock` + `@InjectMocks`
- 测试不需要启动 Spring 容器，纯 Mockito mock 即可
- 断言应有实际意义，不要写 `assertEquals(null, result)` 这种无意义断言

## 建议优先补充测试的模块

1. **Mapper 层**：核心 SQL 查询逻辑（如 `TaskMapper`、`SysDictMapper`、`LongTermMemoryMapper`）
2. **Service/Facade 层**：业务编排逻辑（如任务管理、长期记忆）
3. **Controller 层**：接口切片测试（`@WebMvcTest`）
4. **Agent 组件**：Tool 类逻辑、Hook 逻辑
5. **前端**：Vitest + React Testing Library 组件测试
