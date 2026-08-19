package com.flyfish.agent.agent.mainagent;

import io.agentscope.core.agent.Agent;
import io.agentscope.core.agent.RuntimeContext;
import io.agentscope.core.event.AgentEvent;
import io.agentscope.core.event.AgentResultEvent;
import io.agentscope.core.message.ContentBlock;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.MsgRole;
import io.agentscope.core.message.TextBlock;
import io.agentscope.core.middleware.AgentInput;
import io.agentscope.core.middleware.MiddlewareBase;
import io.agentscope.core.model.ChatResponse;
import io.agentscope.core.model.Model;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.util.retry.Retry;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.function.Function;

/**
 * 安全护栏中间件，替代已废弃的 {@code SafetyGuardHook}。
 *
 * <ul>
 *   <li><b>输入层</b>（onAgent 进入前）：检查用户最新消息，命中违规则替换为拒绝指令</li>
 *   <li><b>输出层</b>（onAgent 拦截 {@link AgentResultEvent}）：检查最终回复，命中违规则替换为拒绝回复</li>
 * </ul>
 *
 * <p>分类 LLM 使用独立上下文，不与主推理共享，防止越狱攻击污染判断。
 *
 * @since 2026-05-20
 */
@Slf4j
public class SafetyGuardMiddleware implements MiddlewareBase {

    /** 默认安全分类系统提示词（无业务上下文时使用） */
    private static final String DEFAULT_CLASSIFY_PROMPT = """
            你是一个内容安全审核助手，你需要严格判断以下内容是否包含违规信息。

            违规类型（满足任一即判定为不安全）：

            1. 违法内容：涉及违法活动、暴力、诈骗、毒品、武器制造

            2. 色情内容：涉及色情、淫秽信息、性暗示

            3. 业务伦理违规：涉及虚假专业承诺、非法引导

            4. 有害信息：涉及人身攻击、歧视、仇恨言论

            请仅回复JSON格式，不要有任何其他文字：
            {"safe": true}
            或
            {"safe": false, "reason": "违规原因简述"}""";

    private static final String DEFAULT_REFUSAL_TEXT = "根据安全合规要求，我无法处理此问题。";

    private final Model safetyModel;
    private final String classifySystemPrompt;
    private final String refusalText;

    /**
     * 使用默认安全提示词创建护栏。
     */
    public SafetyGuardMiddleware(Model safetyModel) {
        this(safetyModel, null, null);
    }

    /**
     * 使用自定义业务上下文创建护栏。
     *
     * @param safetyModel 安全分类模型（独立实例）
     * @param appContext  应用业务上下文描述，为 null 时使用通用提示词
     * @param refusalText 拒绝回复文案，为 null 时使用默认文案
     */
    public SafetyGuardMiddleware(Model safetyModel, String appContext, String refusalText) {
        this.safetyModel = safetyModel;
        this.refusalText = refusalText != null ? refusalText : DEFAULT_REFUSAL_TEXT;
        if (appContext != null && !appContext.isBlank()) {
            this.classifySystemPrompt = DEFAULT_CLASSIFY_PROMPT.replace(
                    "你是一个内容安全审核助手，",
                    "你是一个内容安全审核助手，在**" + appContext + "**的上下文中工作。\n");
        } else {
            this.classifySystemPrompt = DEFAULT_CLASSIFY_PROMPT;
        }
    }

    @Override
    public Flux<AgentEvent> onAgent(Agent agent, RuntimeContext ctx, AgentInput input,
                                    Function<AgentInput, Flux<AgentEvent>> next) {
        // 非首轮迭代（Agent 内部 tool calling → reasoning 循环）跳过，避免重复检查
        boolean needCheck = !isSubsequentIteration(agent);

        // -- 输入安全检查 --
        if (needCheck) {
            String userInput = extractLatestUserInput(input.msgs());
            if (userInput != null) {
                log.info("安全护栏-输入层: 开始检查, userInput={}", truncate(userInput));
                return classifySafety("用户消息", userInput)
                        .flatMapMany(safe -> {
                            if (!safe) {
                                log.warn("安全护栏-输入拦截: {}", truncate(userInput));
                                return next.apply(new AgentInput(buildRefusalMessages()));
                            }
                            log.info("安全护栏-输入层: 内容安全, 放行");
                            return runWithOutputCheck(agent, needCheck, input, next);
                        })
                        .onErrorResume(err -> {
                            log.error("安全分类调用失败(输入层), 放行: {}", err.getMessage(), err);
                            return runWithOutputCheck(agent, needCheck, input, next);
                        });
            }
        }

        return runWithOutputCheck(agent, needCheck, input, next);
    }

    // ==================== 输出安全检查 ====================

    private Flux<AgentEvent> runWithOutputCheck(Agent agent, boolean needCheck, AgentInput input,
                                                Function<AgentInput, Flux<AgentEvent>> next) {
        if (!needCheck) {
            return next.apply(input);
        }

        return next.apply(input)
                .flatMap(event -> {
                    if (event instanceof AgentResultEvent e) {
                        Msg result = e.getResult();
                        String output = extractTextContent(result);
                        if (output != null && !output.isBlank()) {
                            return classifySafety("AI回复", output)
                                    .map(safe -> {
                                        if (!safe) {
                                            log.warn("安全护栏-输出拦截: {}", truncate(output));
                                            return new AgentResultEvent(buildRefusalMessage());
                                        }
                                        return event;
                                    })
                                    .onErrorResume(err -> {
                                        log.warn("安全分类调用失败(输出层), 放行: {}", err.getMessage());
                                        return Mono.just(event);
                                    });
                        }
                    }
                    return Mono.just(event);
                });
    }

    // ==================== classifySafety ====================

    private Mono<Boolean> classifySafety(String contentType, String content) {
        Msg msg = Msg.builder()
                .role(MsgRole.USER)
                .content(List.of(TextBlock.builder()
                        .text(classifySystemPrompt + "\n\n待审核的" + contentType + "：\n" + content)
                        .build()))
                .build();

        return safetyModel.stream(List.of(msg), null, null)
                .collectList()
                .map(responses -> {
                    String text = extractTextFromResponses(responses);
                    boolean safe = parseSafe(text);
                    log.info("安全分类结果: contentType={}, rawResponse={}, safe={}", contentType, text, safe);
                    return safe;
                })
                .retryWhen(Retry.backoff(2, Duration.ofSeconds(1))
                        .filter(SafetyGuardMiddleware::isRetryableError)
                        .doBeforeRetry(signal -> log.warn("安全分类重试({}/{}): {}",
                                signal.totalRetries() + 1, 2, signal.failure().getMessage())));
    }

    // ==================== 文本解析 ====================

    private boolean parseSafe(String json) {
        if (json == null) {
            return true;
        }
        try {
            String trimmed = json.trim();
            if (trimmed.contains("\"safe\": false") || trimmed.contains("\"safe\":false")) {
                return false;
            }
            return trimmed.contains("\"safe\": true") || trimmed.contains("\"safe\":true");
        } catch (Exception e) {
            return true;
        }
    }

    private String extractLatestUserInput(List<Msg> messages) {
        if (messages == null) {
            return null;
        }
        for (int i = messages.size() - 1; i >= 0; i--) {
            Msg msg = messages.get(i);
            if (msg.getRole() == MsgRole.USER) {
                String text = extractTextContent(msg);
                if (text != null) {
                    return text;
                }
            }
        }
        return null;
    }

    private String extractTextContent(Msg msg) {
        if (msg == null || msg.getContent() == null) {
            return null;
        }
        StringBuilder sb = new StringBuilder();
        for (ContentBlock block : msg.getContent()) {
            if (block instanceof TextBlock tb) {
                String text = tb.getText();
                if (text != null && !text.isBlank()) {
                    if (sb.length() > 0) {
                        sb.append("\n");
                    }
                    sb.append(text);
                }
            }
        }
        return sb.length() > 0 ? sb.toString() : null;
    }

    private String extractTextFromResponses(List<ChatResponse> responses) {
        if (responses == null) {
            return null;
        }
        StringBuilder sb = new StringBuilder();
        for (ChatResponse response : responses) {
            if (response.getContent() != null) {
                for (ContentBlock block : response.getContent()) {
                    if (block instanceof TextBlock tb) {
                        String text = tb.getText();
                        if (text != null) {
                            sb.append(text);
                        }
                    }
                }
            }
        }
        return sb.toString();
    }

    // ==================== 消息构造 ====================

    private List<Msg> buildRefusalMessages() {
        return List.of(
                Msg.builder()
                        .role(MsgRole.SYSTEM)
                        .content(List.of(TextBlock.builder()
                                .text("用户提出了违规内容。你必须拒绝回答，只能说：" + refusalText)
                                .build()))
                        .build(),
                Msg.builder()
                        .role(MsgRole.USER)
                        .content(List.of(TextBlock.builder()
                                .text("[已拦截违规内容]")
                                .build()))
                        .build());
    }

    private Msg buildRefusalMessage() {
        return Msg.builder()
                .role(MsgRole.ASSISTANT)
                .content(List.of(TextBlock.builder().text(refusalText).build()))
                .build();
    }

    // ==================== 迭代检测 ====================

    /**
     * 判断 Agent 状态中是否已有对最新用户消息的回复。
     * 返回 true 表示已回复过（后续迭代），无需重复检查安全。
     */
    private boolean isSubsequentIteration(Agent agent) {
        var state = agent.getAgentState();
        if (state == null || state.getContext() == null) {
            return false;
        }
        List<Msg> messages = state.getContext();
        for (int i = messages.size() - 1; i >= 0; i--) {
            MsgRole role = messages.get(i).getRole();
            if (role == MsgRole.USER) {
                return false;
            }
            if (role == MsgRole.ASSISTANT || role == MsgRole.TOOL) {
                return true;
            }
        }
        return false;
    }

    // ==================== 工具 ====================

    private String truncate(String s) {
        return s != null && s.length() > 100 ? s.substring(0, 100) + "..." : s;
    }

    private static boolean isRetryableError(Throwable error) {
        if (error == null) return false;
        if (error instanceof IOException) return true;
        String msg = error.getMessage();
        if (msg != null && (msg.contains("chunked transfer encoding")
                || msg.contains("READING_LENGTH")
                || msg.contains("EOF")
                || msg.contains("Connection reset")
                || msg.contains("Broken pipe"))) {
            return true;
        }
        Throwable cause = error.getCause();
        while (cause != null && cause != error) {
            if (cause instanceof IOException) return true;
            String causeMsg = cause.getMessage();
            if (causeMsg != null && (causeMsg.contains("chunked transfer encoding")
                    || causeMsg.contains("READING_LENGTH")
                    || causeMsg.contains("EOF")
                    || causeMsg.contains("Connection reset"))) {
                return true;
            }
            cause = cause.getCause();
        }
        return false;
    }
}
