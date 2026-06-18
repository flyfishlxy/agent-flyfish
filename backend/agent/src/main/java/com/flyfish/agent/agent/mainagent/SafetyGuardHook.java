package com.flyfish.agent.agent.mainagent;

import io.agentscope.core.hook.Hook;
import io.agentscope.core.hook.HookEvent;
import io.agentscope.core.hook.PostReasoningEvent;
import io.agentscope.core.hook.PreReasoningEvent;
import io.agentscope.core.message.ContentBlock;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.MsgRole;
import io.agentscope.core.message.TextBlock;
import io.agentscope.core.model.ChatResponse;
import io.agentscope.core.model.Model;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Mono;
import reactor.util.retry.Retry;

import java.io.IOException;
import java.time.Duration;
import java.util.List;

/**
 * 安全护栏 Hook，通过独立 LLM 调用判断内容是否违规，拦截不安全的输入和输出。
 *
 * <ul>
 *   <li><b>输入层</b>（PreReasoningEvent）：检查用户最新消息，命中违规则替换为拒绝指令</li>
 *   <li><b>输出层</b>（PostReasoningEvent）：检查 LLM 输出，命中违规则 stopAgent + 替换回复</li>
 * </ul>
 *
 * <p>分类 LLM 使用独立上下文，不与主推理共享，防止越狱攻击污染判断。
 *
 * 
 * @since 2026-05-20
 */
@Slf4j
public class SafetyGuardHook implements Hook {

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
    public SafetyGuardHook(Model safetyModel) {
        this(safetyModel, null, null);
    }

    /**
     * 使用自定义业务上下文创建护栏。
     *
     * @param safetyModel       安全分类模型（独立实例）
     * @param appContext        应用业务上下文描述（如"医疗健康应用"、"金融咨询应用"），为 null 时使用通用提示词
     * @param refusalText       拒绝回复文案，为 null 时使用默认文案
     */
    public SafetyGuardHook(Model safetyModel, String appContext, String refusalText) {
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
    public int priority() {
        return 10;
    }

    @Override
    public <T extends HookEvent> Mono<T> onEvent(T event) {
        if (event instanceof PreReasoningEvent e) {
            return checkInputSafety(e).thenReturn(event);
        }
        if (event instanceof PostReasoningEvent e) {
            return checkOutputSafety(e).thenReturn(event);
        }
        return Mono.just(event);
    }

    private Mono<Void> checkInputSafety(PreReasoningEvent e) {
        List<Msg> inputMessages = e.getInputMessages();
        String userInput = extractLatestUserInput(inputMessages);
        if (userInput == null) {
            log.debug("安全护栏-输入层: 未找到用户消息, 跳过");
            return Mono.empty();
        }

        // 后续迭代（用户消息之后已有 assistant/tool 消息）跳过，避免重复检查
        if (isSubsequentIteration(inputMessages)) {
            log.debug("安全护栏-输入层: 非首轮迭代, 已检查过, 跳过");
            return Mono.empty();
        }

        log.info("安全护栏-输入层: 开始检查, userInput={}", truncate(userInput));
        return classifySafety("用户消息", userInput)
                .flatMap(safe -> {
                    if (!safe) {
                        log.warn("安全护栏-输入拦截: {}", truncate(userInput));
                        e.setInputMessages(buildRefusalMessages());
                    } else {
                        log.info("安全护栏-输入层: 内容安全, 放行");
                    }
                    return Mono.<Void>empty();
                })
                .onErrorResume(err -> {
                    log.error("安全分类调用失败(输入层), 放行: {}", err.getMessage(), err);
                    return Mono.<Void>empty();
                });
    }

    private Mono<Void> checkOutputSafety(PostReasoningEvent e) {
        String output = extractTextContent(e.getReasoningMessage());
        if (output == null) {
            return Mono.empty();
        }

        return classifySafety("AI回复", output)
                .flatMap(safe -> {
                    if (!safe) {
                        log.warn("安全护栏-输出拦截: {}", truncate(output));
                        e.stopAgent();
                        e.setReasoningMessage(buildRefusalMessage());
                    }
                    return Mono.<Void>empty();
                })
                .onErrorResume(err -> {
                    log.warn("安全分类调用失败(输出层), 放行: {}", err.getMessage());
                    return Mono.<Void>empty();
                });
    }

    /**
     * 调用独立 LLM 分类 content 是否安全。
     */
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
                        .filter(SafetyGuardHook::isRetryableError)
                        .doBeforeRetry(signal -> log.warn("安全分类重试({}/{}): {}",
                                signal.totalRetries() + 1, 2, signal.failure().getMessage())));
    }

    /**
     * 解析分类结果 JSON。
     */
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

    /**
     * 判断当前事件是否来自后续迭代（非首轮）。
     * 如果最新一条用户消息之后已存在 assistant 或 tool 消息，
     * 说明安全护栏已在首轮检查过，无需重复检查。
     */
    private boolean isSubsequentIteration(List<Msg> messages) {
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

    private String truncate(String s) {
        return s != null && s.length() > 100 ? s.substring(0, 100) + "..." : s;
    }

    /**
     * 判断异常是否可重试（网络瞬断、EOF、chunked 编码错误等）。
     */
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
