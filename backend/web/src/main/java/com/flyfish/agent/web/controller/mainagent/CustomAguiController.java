package com.flyfish.agent.web.controller.mainagent;

import com.flyfish.agent.agent.SubAgentRegistry;
import com.flyfish.agent.agent.common.longterm.core.MemoryRequestContext;
import com.flyfish.agent.agent.common.longterm.core.MemoryRequestContextHolder;
import com.flyfish.agent.agent.common.service.MessageConversionService;
import com.flyfish.agent.biz.dal.common.model.dto.PersistMessageRequest;
import com.flyfish.agent.biz.dal.common.service.ChatPersistenceService;
import com.flyfish.agent.agent.agui.AgentStreamContent;
import com.flyfish.agent.agent.agui.MyAguiRequestProcessor;
import com.flyfish.agent.agent.mcp.McpToolkitFactory;
import com.flyfish.agent.infrastructure.domain.Result;
import com.flyfish.agent.infrastructure.exception.AgentFlyfishExceptionCode;
import io.agentscope.core.agent.Agent;
import io.agentscope.core.agui.AguiException;
import io.agentscope.core.agui.encoder.AguiEventEncoder;
import io.agentscope.core.agui.event.AguiEvent;
import io.agentscope.core.agui.model.RunAgentInput;
import io.agentscope.core.message.Msg;
import io.agentscope.core.skill.AgentSkill;
import io.agentscope.core.skill.SkillBox;
import io.agentscope.spring.boot.agui.common.AguiProperties;
import io.modelcontextprotocol.spec.McpSchema;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;

/**
 * AG-UI Controller，提供 SSE 流式对话接口。
 *
 * 
 * @since 2026-05-20
 */
@RestController
@RequestMapping("/api/ai/agui")
public class CustomAguiController {

    private static final Logger log = LoggerFactory.getLogger(CustomAguiController.class);

    private final MyAguiRequestProcessor aguiRequestProcessor;
    private final ChatPersistenceService chatPersistenceService;
    private final MessageConversionService messageConversionService;
    private final SubAgentRegistry subAgentRegistry;
    private final McpToolkitFactory mcpToolkitFactory;
    private final SkillBox skillBox;
    private final AguiEventEncoder aguiEventEncoder = new AguiEventEncoder();
    private final ExecutorService executorService = Executors.newCachedThreadPool();
    private final long sseTimeout;
    private static final long SLOW_SEND_WARN_MS = 200;

    public CustomAguiController(MyAguiRequestProcessor aguiRequestProcessor,
                                ChatPersistenceService chatPersistenceService,
                                MessageConversionService messageConversionService,
                                SubAgentRegistry subAgentRegistry,
                                McpToolkitFactory mcpToolkitFactory,
                                SkillBox skillBox,
                                AguiProperties aguiProperties) {
        this.aguiRequestProcessor = aguiRequestProcessor;
        this.chatPersistenceService = chatPersistenceService;
        this.messageConversionService = messageConversionService;
        this.subAgentRegistry = subAgentRegistry;
        this.mcpToolkitFactory = mcpToolkitFactory;
        this.skillBox = skillBox;
        this.sseTimeout = aguiProperties.getSseTimeout();
    }

    /**
     * 分页查询历史会话列表
     */
    @PostMapping(value = "/sessions", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public Result<ChatPersistenceService.SessionPageResult> listSessions(
            @RequestBody Map<String, Object> params,
            @RequestHeader("X-User-Id") String userId) {
        int pageNumber = params.get("pageNumber") instanceof Number n ? n.intValue() : 1;
        int pageSize = params.get("pageSize") instanceof Number n ? n.intValue() : 10;
        Object wsIdObj = params.get("workspaceId");
        Long workspaceId = null;
        if (wsIdObj instanceof Number num) {
            workspaceId = num.longValue();
        } else if (wsIdObj instanceof String s && !s.isEmpty()) {
            try { workspaceId = Long.parseLong(s); } catch (NumberFormatException ignored) {}
        }
        ChatPersistenceService.SessionPageResult result = chatPersistenceService.listSessions(userId, pageNumber, pageSize, workspaceId);
        return Result.success(result);
    }

    /**
     * 查询指定会话的聊天消息详情
     */
    @PostMapping(value = "/detail", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public Result<List<ChatPersistenceService.ChatMessageDetailItem>> getChatDetail(
            @RequestBody Map<String, Object> params) {
        String threadId = (String) params.get("threadId");
        List<ChatPersistenceService.ChatMessageDetailItem> detail = chatPersistenceService.getChatDetail(threadId);
        return Result.success(detail);
    }

    /**
     * 删除指定会话（逻辑删除会话及其消息）
     */
    @DeleteMapping(value = "/sessions/{threadId}", produces = MediaType.APPLICATION_JSON_VALUE)
    public Result<Boolean> deleteSession(@PathVariable("threadId") String threadId) {
        boolean deleted = chatPersistenceService.deleteSession(threadId);
        return Result.success(deleted);
    }

    /**
     * 查询可用技能列表（子智能体 + MCP 工具 + 自定义 Skill），供前端 / 命令面板展示
     */
    @GetMapping(value = "/skills", produces = MediaType.APPLICATION_JSON_VALUE)
    public Result<List<SkillItem>> listSkills() {
        List<SkillItem> skills = new ArrayList<>();

        // 子智能体
        for (SubAgentRegistry.SubAgentInfo agent : subAgentRegistry.list()) {
            skills.add(new SkillItem(
                    agent.toolName(),
                    agent.name(),
                    agent.description(),
                    "agent",
                    agent.icon(),
                    agent.expertise(),
                    agent.prompt()
            ));
        }

        // MCP 工具
        try {
            for (McpToolkitFactory.McpToolInfo toolInfo : mcpToolkitFactory.listTools("mainAgent")) {
                skills.add(new SkillItem(
                        toolInfo.name(),
                        toolInfo.name(),
                        toolInfo.description(),
                        "mcp",
                        "Wrench",
                        List.of(),
                        ""
                ));
            }
        } catch (Exception e) {
            log.warn("Failed to list MCP tools: {}", e.getMessage());
        }

        // 自定义技能（来自 SkillBox / MysqlSkillRepository）
        try {
            for (String skillId : skillBox.getAllSkillIds()) {
                AgentSkill skill = skillBox.getSkill(skillId);
                if (skill != null) {
                    skills.add(new SkillItem(
                            skill.getName(),
                            skill.getName(),
                            skill.getDescription(),
                            "skill",
                            "Sparkles",
                            List.of(),
                            ""
                    ));
                }
            }
        } catch (Exception e) {
            log.warn("Failed to list custom skills: {}", e.getMessage());
        }

        return Result.success(skills);
    }

    // ─── 技能 VO ─────────────────────────────────────────────────────────

    public record SkillItem(
            String id,
            String name,
            String description,
            String type,
            String icon,
            List<String> tags,
            String prompt
    ) {}

    /**
     * SSE 流式对话接口
     *
     * @param input     AG-UI 运行输入
     * @param agentId   智能体ID
     * @param userId    用户ID（从请求头X-User-Id获取）
     * @param httpResponse HTTP 响应
     * @return SSE 事件发射器
     */
    @PostMapping(value = "/run/session/{agentId}", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter runWithSession(@RequestBody RunAgentInput input, @PathVariable("agentId") String agentId,
        @RequestHeader("X-User-Id") String userId, HttpServletResponse httpResponse) {
        if (StringUtils.isBlank(userId)) {
            throw AgentFlyfishExceptionCode.INVALID_ARGS.failure("X-User-Id header is required");
        }
        httpResponse.setHeader("Cache-Control", "no-store");
        httpResponse.setHeader("X-Accel-Buffering", "no");
        SseEmitter emitter = new SseEmitter(sseTimeout);
        String threadId = input.getThreadId();
        String runId = input.getRunId();

        executorService.submit(() -> {
            final long t0 = System.nanoTime();
            try {
                log.info("AGUI SSE run start, agentId={}, threadId={}, runId={}", agentId, threadId, runId);

                MemoryRequestContextHolder.set(MemoryRequestContext.builder()
                        .agentId(agentId)
                        .userId(userId)
                        .sessionId(threadId)
                        .runId(runId)
                        .build());

                Agent agent = aguiRequestProcessor.resolveAgent(input, agentId);
                AgentStreamContent streamContent = new AgentStreamContent(threadId, runId);
                MyAguiRequestProcessor.ProcessResult result = aguiRequestProcessor.process(input, agentId, null, streamContent);

                emitter.onCompletion(() -> {
                    log.info("AGUI SSE completed, agentId={}, threadId={}, runId={}", agentId, threadId, runId);
                    MemoryRequestContextHolder.clear();
                });
                emitter.onTimeout(() -> {
                    log.info("SSE connection timed out for run {}", runId);
                    result.agent().interrupt();
                    MemoryRequestContextHolder.clear();
                });
                emitter.onError(ex -> {
                    log.info("SSE connection error for run {}: {}", runId, ex.getMessage());
                    result.agent().interrupt();
                    MemoryRequestContextHolder.clear();
                });

                Flux<AguiEvent> mainFlux = result.events()
                    .contextWrite(ctx -> ctx.put("agent.threadId", threadId));

                mainFlux.subscribe(event -> {
                    sendEvent(emitter, event, agentId, threadId, runId, httpResponse);
                }, error -> {
                    String errMsg = error.getMessage() != null ? error.getMessage() : error.getClass().getSimpleName();
                    // DashScope 流式 EOF/chunked 编码错误已在 MyAguiAgentAdapter 中处理为正常完成，
                    // 若仍传播到此处，说明是更底层的中断，不再发送 error 事件避免前端弹错
                    if (isStreamEofError(error)) {
                        log.warn("AG-UI stream EOF after adapter handling, completing gracefully: threadId={}, err={}", threadId, errMsg);
                        try { emitter.complete(); } catch (Exception ignored) {}
                    } else {
                        log.error("Error during AG-UI run: {}", errMsg);
                        sendErrorAndComplete(emitter, threadId, runId, errMsg, httpResponse);
                    }
                    MemoryRequestContextHolder.clear();
                }, () -> {
                    try {
                        emitter.complete();
                    } catch (Exception e) {
                        log.debug("Error completing emitter: {}", e.getMessage());
                    }
                    // 异步持久化消息到数据库
                    persistMessagesAsync(streamContent, threadId, agentId, userId);
                    MemoryRequestContextHolder.clear();
                });

            } catch (AguiException.AgentNotFoundException e) {
                log.error("Agent not found: {}", e.getMessage());
                sendErrorAndComplete(emitter, threadId, runId, e.getMessage(), httpResponse);
                MemoryRequestContextHolder.clear();
            } catch (Exception e) {
                log.error("Error processing AG-UI request: {}", e.getMessage());
                sendErrorAndComplete(emitter, threadId, runId, e.getMessage(), httpResponse);
                MemoryRequestContextHolder.clear();
            }
        });

        return emitter;
    }

    private void sendEvent(SseEmitter emitter, AguiEvent event, String agentId, String threadId, String runId,
        HttpServletResponse httpResponse) {
        try {
            String jsonData = aguiEventEncoder.encodeToJson(event);
            emitter.send(SseEmitter.event().data(jsonData, MediaType.APPLICATION_JSON));
            httpResponse.flushBuffer();
        } catch (IOException e) {
            log.debug("AGUI SSE send failed, agentId={}, threadId={}, err={}", agentId, threadId, e.getMessage());
        }
    }

    private void sendErrorAndComplete(SseEmitter emitter, String threadId, String runId, String errorMessage,
        HttpServletResponse httpResponse) {
        try {
            String errorJson = aguiEventEncoder.encodeToJson(
                new AguiEvent.Raw(threadId, runId, Map.of("error", errorMessage)));
            String finishJson = aguiEventEncoder.encodeToJson(new AguiEvent.RunFinished(threadId, runId));
            emitter.send(SseEmitter.event().data(errorJson, MediaType.APPLICATION_JSON));
            httpResponse.flushBuffer();
            emitter.send(SseEmitter.event().data(finishJson, MediaType.APPLICATION_JSON));
            httpResponse.flushBuffer();
            emitter.complete();
        } catch (IOException e) {
            log.debug("Failed to send error event: {}", e.getMessage());
        }
    }

    /**
     * 异步持久化消息到数据库，不阻塞 SSE 流。
     */
    private void persistMessagesAsync(AgentStreamContent streamContent, String threadId, String agentId, String userId) {
        executorService.submit(() -> {
            try {
                List<Msg> mergedMsgs = streamContent.mergeMsg();
                PersistMessageRequest request = messageConversionService.convertToPersistRequest(threadId, agentId, userId, mergedMsgs);
                chatPersistenceService.persistMessages(request);
            } catch (Exception e) {
                log.error("Failed to persist messages for threadId={}: {}", threadId, e.getMessage(), e);
            }
        });
    }

    /**
     * 判断异常是否为 DashScope 流式响应连接提前关闭导致的 EOF/chunked 编码错误。
     */
    private static boolean isStreamEofError(Throwable error) {
        if (error == null) return false;
        String msg = error.getMessage();
        if (msg != null && (msg.contains("chunked transfer encoding") || msg.contains("READING_LENGTH"))) {
            return true;
        }
        if (error instanceof IOException && "EOFException".equals(error.getClass().getSimpleName())) {
            return true;
        }
        Throwable cause = error.getCause();
        while (cause != null && cause != error) {
            String causeMsg = cause.getMessage();
            if (causeMsg != null && (causeMsg.contains("chunked transfer encoding") || causeMsg.contains("READING_LENGTH"))) {
                return true;
            }
            if (cause instanceof IOException && "EOFException".equals(cause.getClass().getSimpleName())) {
                return true;
            }
            cause = cause.getCause();
        }
        return false;
    }
}
