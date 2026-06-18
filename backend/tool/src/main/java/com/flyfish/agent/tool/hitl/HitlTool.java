package com.flyfish.agent.tool.hitl;

import io.agentscope.core.model.ToolSchema;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 人机协同（HITL）工具 Schema 常量。
 *
 * <p>三类 SchemaOnlyTool，由 AgentScope Core 的 ToolSuspendException 机制驱动：
 * 模型调用时框架自动挂起，前端收到 TOOL_CALL_* 事件渲染对应 UI，
 * 用户作答后以 role=tool 消息回填 toolCallId，agent 续跑。
 *
 * <ul>
 *   <li>{@link #ASK_USER}：追问/纯文本/选项/日期时间/URL 五种交互形态</li>
 *   <li>{@link #APPROVE_ACTION}：授权审批</li>
 *   <li>{@link #CLARIFY_REQUIREMENT}：需求澄清</li>
 * </ul>
 */
public final class HitlTool {

    private HitlTool() {}

    /**
     * 追问用户。
     * <p>前端按 {@code interactive_type} 渲染：select / multiSelect / dateTime / url。
     */
    public static final ToolSchema ASK_USER = ToolSchema.builder()
            .name("ask_user")
            .description("""
                    当你不确定用户意图或缺少关键信息时，使用本工具向用户发起追问。
                    支持两种问法：
                      1) 单个问题：填 question（必填）与 interactive_type（text/select/multiSelect/dateTime/url，缺省 text）。
                      2) 多字段表单：填 question 作为整体提示语，并在 fields 里列出要收集的每一项（label+type+可选 options/unit/placeholder 等）。
                         前端会按顺序渲染多个输入框/选择器，用户在同一表单里一次性填完再提交。
                         适用于一次需要用户补齐多个信息（例如身高+体重+年龄等）。
                    """.strip())
            .parameters(buildAskUserParams())
            .build();

    /**
     * 请求用户授权。
     * <p>前端渲染审批卡片，展示 action/payload/reason，用户点击同意或拒绝。
     */
    public static final ToolSchema APPROVE_ACTION = ToolSchema.builder()
            .name("approve_action")
            .description("""
                    当需要执行一个影响较大、需要用户明确授权的操作时，使用本工具向用户发起审批请求。
                    前端会渲染审批卡片，展示操作名称、数据详情和原因，用户点击同意或拒绝。
                    """.strip())
            .parameters(buildApproveActionParams())
            .build();

    /**
     * 澄清需求。
     * <p>前端渲染追问组件，可附带候选选项辅助用户回答。
     */
    public static final ToolSchema CLARIFY_REQUIREMENT = ToolSchema.builder()
            .name("clarify_requirement")
            .description("""
                    当用户需求描述模糊或存在多种理解方式时，使用本工具向用户澄清需求。
                    可附带候选选项辅助用户回答，用户可以选择其中一项或自由输入。
                    """.strip())
            .parameters(buildClarifyRequirementParams())
            .build();

    // -------------------------------------------------------------------------
    // 参数 Schema 构建
    // -------------------------------------------------------------------------

    private static Map<String, Object> buildAskUserParams() {
        Map<String, Object> questionProp = Map.of(
                "type", "string",
                "description", "要向用户呈现的提示文案；多字段表单时作为整体的引导语");

        Map<String, Object> interactiveTypeProp = Map.of(
                "type", "string",
                "description", "单问题场景的交互组件类型: text(纯文本，默认) | select(单选) | multiSelect(多选) | dateTime(日期时间) | url(链接跳转)。多字段场景下用 fields 描述，本字段可忽略。",
                "enum", List.of("text", "select", "multiSelect", "dateTime", "url"));

        Map<String, Object> optionItem = Map.of(
                "type", "object",
                "properties", Map.of(
                        "label", Map.of("type", "string", "description", "选项显示文本/链接跳转提示"),
                        "value", Map.of("type", "string", "description", "选项值/链接跳转具体地址")),
                "required", List.of("label", "value"));

        Map<String, Object> optionsProp = Map.of(
                "type", "array",
                "description", "选项列表，select/multiSelect/url 类型时填写；text/dateTime 不需要",
                "items", optionItem);

        Map<String, Object> dateTimeTypeProp = Map.of(
                "type", "string",
                "description", "dateTime 组件子类型: date(仅日期) | time(仅时间) | datetime(日期+时间)",
                "enum", List.of("date", "time", "datetime"));

        Map<String, Object> defaultValueProp = Map.of(
                "type", "string",
                "description", "dateTime 组件的默认值（可选，ISO 格式）");

        Map<String, Object> fieldsProp = Map.of(
                "type", "array",
                "description", "多字段表单：一次收集多个信息时使用；用户会在同一张表单里依次填写、一起提交。",
                "items", buildFieldItemSchema(optionItem));

        Map<String, Object> properties = new HashMap<>();
        properties.put("question", questionProp);
        properties.put("interactive_type", interactiveTypeProp);
        properties.put("options", optionsProp);
        properties.put("date_time_type", dateTimeTypeProp);
        properties.put("default_value", defaultValueProp);
        properties.put("fields", fieldsProp);

        Map<String, Object> params = new HashMap<>();
        params.put("type", "object");
        params.put("properties", properties);
        params.put("required", List.of("question"));
        return params;
    }

    /**
     * 单个字段的 schema，用于 fields 数组。
     */
    private static Map<String, Object> buildFieldItemSchema(Map<String, Object> optionItem) {
        Map<String, Object> fieldProps = new HashMap<>();
        fieldProps.put("name", Map.of(
                "type", "string",
                "description", "字段标识（蛇形命名，例如 height_cm、weight_kg）"));
        fieldProps.put("label", Map.of(
                "type", "string",
                "description", "展示给用户的问题/字段名，例如 身高、体重"));
        fieldProps.put("type", Map.of(
                "type", "string",
                "description", "字段输入组件类型: text(单行文本，默认) | number(数字) | select | multiSelect | dateTime | url",
                "enum", List.of("text", "number", "select", "multiSelect", "dateTime", "url")));
        fieldProps.put("placeholder", Map.of(
                "type", "string",
                "description", "输入框占位提示（可选），例如 \"请输入厘米数\""));
        fieldProps.put("unit", Map.of(
                "type", "string",
                "description", "单位后缀（可选），例如 cm、kg、岁"));
        fieldProps.put("required", Map.of(
                "type", "boolean",
                "description", "是否必填，默认 true"));
        fieldProps.put("options", Map.of(
                "type", "array",
                "description", "仅 select/multiSelect 时填写；候选项列表",
                "items", optionItem));
        fieldProps.put("date_time_type", Map.of(
                "type", "string",
                "description", "仅 dateTime 时填写",
                "enum", List.of("date", "time", "datetime")));
        fieldProps.put("default_value", Map.of(
                "type", "string",
                "description", "预填默认值（可选）"));

        Map<String, Object> item = new HashMap<>();
        item.put("type", "object");
        item.put("properties", fieldProps);
        item.put("required", List.of("name", "label"));
        return item;
    }

    private static Map<String, Object> buildApproveActionParams() {
        Map<String, Object> actionProp = Map.of(
                "type", "string",
                "description", "待审批的操作名称，例如：删除患者档案、提交治疗方案");

        Map<String, Object> payloadProp = Map.of(
                "type", "object",
                "description", "操作的详细数据，key-value 格式，展示给用户审阅");

        Map<String, Object> reasonProp = Map.of(
                "type", "string",
                "description", "发起此操作的原因说明，帮助用户理解背景");

        Map<String, Object> params = new HashMap<>();
        params.put("type", "object");
        params.put("properties", Map.of(
                "action", actionProp,
                "payload", payloadProp,
                "reason", reasonProp));
        params.put("required", List.of("action", "payload"));
        return params;
    }

    private static Map<String, Object> buildClarifyRequirementParams() {
        Map<String, Object> questionProp = Map.of(
                "type", "string",
                "description", "需要澄清的具体问题");

        Map<String, Object> optionsProp = Map.of(
                "type", "array",
                "description", "可选的候选答案列表（可为空，用户也可自由输入）",
                "items", Map.of("type", "string"));

        Map<String, Object> params = new HashMap<>();
        params.put("type", "object");
        params.put("properties", Map.of(
                "question", questionProp,
                "options", optionsProp));
        params.put("required", List.of("question"));
        return params;
    }
}
