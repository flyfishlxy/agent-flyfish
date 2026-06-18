package com.flyfish.agent.agent.common.longterm.core;

import com.flyfish.agent.agent.common.longterm.model.MemoryRecordContext;
import com.flyfish.agent.agent.common.longterm.model.MemoryScopeKey;
import io.agentscope.core.message.*;
import io.agentscope.core.util.JsonUtils;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.stream.Collectors;
/**
 * 默认记忆提示词提供器。
 *
 * <p>该实现内置了两套基础 prompt：
 * <ul>
 *     <li>daily memory 抽取 prompt</li>
 *     <li>长期记忆增量汇总 prompt</li>
 * </ul>
 */
public class DefaultMemoryPromptProvider implements MemoryPromptProvider {

    private static final String SESSION_CONTEXT_TAG = "<session_context>";
    private static final int TOOL_INPUT_MAX_LENGTH = 500;
    private static final int TOOL_OUTPUT_MAX_LENGTH = 1000;

    /**
     * 构建 daily memory 抽取提示词。
     *
     * @param context        写入上下文
     * @param msgs           本轮消息窗口
     * @param maxLength      最大输出长度
     * @param noMemoryMarker 无需记忆标记
     * @return 抽取提示词
     */
    @Override
    public String buildDailyExtractionPrompt(
            MemoryRecordContext context,
            List<Msg> msgs,
            int maxLength,
            String noMemoryMarker) {
        String conversation = renderConversation(msgs);
        String longTermMemory = renderLongTermMemory(context);
        String recentRetrievedDailyMemories = renderRecentRetrievedDailyMemories(context);
        return """
                你是 Daily Memory 抽取器，负责从「当前对话窗口」中抽取值得追加到 daily memory 的新增记忆。
                你写入的是当天 daily memory 流水账，不是最终长期记忆。daily memory 会在之后由独立流程汇总到长期记忆中。
                你的目标不是总结对话，而是判断本轮用户是否明确表达了新的、未来可复用的信息。
                
                ## 输入说明
                你会收到：
                1. 当前长期记忆：只读参考，用于避免重复记录
                2. 今日已有 daily memory：只读参考，用于避免重复记录
                3. 当前对话窗口：本轮需要判断的内容
                
                只有「当前对话窗口」中用户明确表达的新信息，才允许被抽取。
                
                ## 必须抽取的内容
                
                当用户明确表达以下内容时，应抽取：
                
                1. 用户稳定偏好，例如称呼、回答风格、饮食喜好、工具偏好、工作习惯
                2. 用户明确要求以后持续遵守的行为规则，例如“以后做 xx 前先查当前时间”
                3. 已确认的项目背景、业务约束、技术决策或长期协作规则
                4. 持续任务、长期目标、跨会话仍需要记住的待办
                5. 用户明确纠正、覆盖或补充了已有记忆的信息
                
                ## 严格禁止抽取的内容
                
                以下内容不得抽取：
                
                1. 仅由用户提问产生的推断
                2. 从 assistant 回复、解释、建议中推断出的用户事实
                3. 从医学、健康、法律、财务等问题反推用户状态
                4. 用户没有明确承认、确认或自述的身份、疾病、偏好、动机、情绪、习惯
                5. 对话过程、寒暄、临时情绪、一次性操作、短期上下文
                6. 工具调用、命令输出、报错过程、调试细节，除非用户明确将其设为长期规则
                7. 已存在于当前长期记忆或今日已有 daily memory 中的重复事实
                
                ## 反推禁止规则
                
                如果用户只是询问某个主题，不代表该主题适用于用户本人。
                
                示例：
                
                用户说：“西瓜是寒性食物么？”
                不得抽取：“用户体质偏寒”
                不得抽取：“用户关注寒性食物”
                原因：这只是提问，不是用户自述或确认。
                
                用户说：“我喜欢吃西瓜。”
                可以抽取：“用户喜欢吃西瓜。”
                原因：这是用户明确表达的偏好。
                
                用户说：“以后处理日程类任务前，先查询当前时间。”
                可以抽取：“用户要求以后处理日程类任务前优先查询当前时间。”
                原因：这是明确的长期行为规则。
                
                用户说：“今天是不是很晚了？”
                不得抽取：“用户经常熬夜”
                原因：这是提问，不是稳定习惯。
                
                ## 去重与增量规则
                
                1. 如果新信息与当前长期记忆或今日已有 daily memory 语义相同，输出 NO_REPLY。
                2. 如果用户表达的是对已有记忆的补充，仅输出新增部分文本。
                3. 如果用户表达的是对已有记忆的修正或覆盖，只输出新的最终事实，不记录历史变化。
                4. 不要把多条旧记忆重新合并改写成一条更大的总结。
                5. 每条 memory 只能包含一个原子事实，不要把多个偏好、规则或结论合并到同一条。
                
                ## 输出要求
                1. 如果没有值得新增的记忆，必须只输出：%s
                2. 每条 markdown bullet 必须是完整、独立、可搜索的事实。
                3. 不要输出解释、理由、标题或分析过程。
                4. 不要使用“用户提到”“本轮对话中”“似乎”“可能”等依赖上下文或不确定表达。
                5. 不要输出任何不是用户明确表达的推断。
                6. 每条不超过 %d 个中文字符。
                
                ## 参考记忆和对话
                <当前长期记忆（只读，勿重复）>
                %s
                </当前长期记忆（只读，勿重复）>
                
                <近期短期记忆（只读，勿重复）>
                %s
                </近期短期记忆（只读，勿重复）>
                
                <当前对话窗口>
                %s
                </当前对话窗口>
                """.formatted(
                noMemoryMarker,
                maxLength,
                longTermMemory,
                recentRetrievedDailyMemories,
                conversation
        );
    }

    /**
     * 构建长期记忆汇总提示词。
     *
     * @param scopeKey        记忆作用域
     * @param existingContent 当前长期记忆正文
     * @param increments      新增 daily memory 内容
     * @param maxLength       最大输出长度
     * @return 汇总提示词
     */
    @Override
    public String buildConsolidationPrompt(
            MemoryScopeKey scopeKey,
            String existingContent,
            List<String> increments,
            int maxLength) {
        String oldMemory = safe(existingContent);
        String dailyMemories = renderOrderedIncrements(increments);
        return """
                你是一个长期记忆合并汇总，负责维护唯一可信的长期记忆正文。
                
                你会收到两部分输入：
                1. 当前长期记忆：已经沉淀过的稳定知识。
                2. 新增 daily memory：最近对话中新抽取出的增量信息，可能有噪音、重复或过时内容。
                
                你的任务是输出“完整的新长期记忆正文”，而不是输出 diff 或解释，保持内容简洁。
                
                ## 汇总规则：
                1. 强去重，只保留稳定、可复用、跨会话，跨时间仍然有价值的信息。
                2. 将语义重复的内容合并；如果新增内容只是重述旧记忆，不要重复保留。
                3. 如果新增内容修正、补充或覆盖旧信息，应直接更新正文，让最终结果以最新、最明确的表述为准。
                4. 删除短期性、过程性、易过时或无复用价值的信息。
                5. 优先保留用户偏好、长期约束、稳定事实、协作背景、已确认决策。
                6. 不记录带有时间或者临时性质的内容，比如：时间，工具参数调整等
                7. 所有内容尽量避免强制性约束，以避免后续新的变更无法替换。
                
                ## 优先级规则
                1. 当前长期记忆是历史沉淀结果，优先级低于本次新增 daily memory。
                2. 新增 daily memory 已按时间从新到旧排列，序号越靠前表示越新。
                3. 如果新增 daily memory 与当前长期记忆冲突，以新增 daily memory 为准，删除旧版本，不保留冲突历史。
                4. 如果新增 daily memory 之间彼此冲突，以序号更靠前的条目为准；较旧条目视为可能已被后续对话修正。
                5. 最终正文中只保留最新的最终有效版本，不保留“先前是 A，后来改成 B”这类演化过程。
                
                ## 合并规则
                1. 合并语义重复内容，删除：重复表达、同义改写、近似描述。
                2. 同一个稳定事实只能保留一个最终版本。
                3. 若新信息只是补充旧信息，应保留补充后的最终完整版本。
                
                ## 写作要求：
                1. 输出尽量紧凑，简洁，但要结构清晰。
                2. 每条内容都应可独立理解，避免“本次新增”“上文提到”这类依赖上下文的措辞。
                3. 不要输出说明、分析、标题解释或“已更新如下”等附加文字。
                4. 输出总长度不要超过 %d 个字符。
                5. 如果新增内容没有带来实质变化，可以基本保持原文，但仍然只输出最终正文。
                6. 不要保留冲突历史、修正过程、比较说明或任何思考痕迹。
                
                ## 参考记忆
                <当前长期记忆>
                %s
                </当前长期记忆>
                
                <新增 daily memory（按时间从新到旧）>
                %s
                </新增 daily memory（按时间从新到旧）>
                """.formatted(
                maxLength,
                oldMemory,
                dailyMemories);
    }

    /**
     * 将可能为 {@code null} 的字符串安全转换为空字符串。
     *
     * @param value 输入字符串
     * @return 非空字符串
     */
    private static String safe(String value) {
        return value == null ? "" : value;
    }

    private static String renderConversation(List<Msg> msgs) {
        if (msgs == null || msgs.isEmpty()) {
            return "";
        }
        return msgs.stream()
                .filter(msg -> msg != null && msg.getRole() != null)
                .filter(msg -> msg.getRole() != MsgRole.SYSTEM)
                .filter(msg -> !isSessionContextMessage(msg))
                .map(DefaultMemoryPromptProvider::renderMessage)
                .filter(line -> line != null && !line.isBlank())
                .collect(Collectors.joining("\n"));
    }

    private static boolean isSessionContextMessage(Msg msg) {
        if (msg.getRole() != MsgRole.USER) {
            return false;
        }
        String text = msg.getTextContent();
        return text != null && text.contains(SESSION_CONTEXT_TAG);
    }

    private static String renderMessage(Msg msg) {
        String body = renderContentBlocks(msg);
        if (body == null || body.isBlank()) {
            return null;
        }
        return "[" + msg.getRole().name() + "]: " + body;
    }

    private static String renderContentBlocks(Msg msg) {
        List<ContentBlock> blocks = msg.getContent();
        if (blocks == null || blocks.isEmpty()) {
            String textContent = safe(msg.getTextContent()).strip();
            return textContent.isEmpty() ? null : textContent;
        }

        List<String> parts = new ArrayList<>();
        for (ContentBlock block : blocks) {
            if (block instanceof TextBlock tb) {
                String text = safe(tb.getText()).strip();
                if (!text.isEmpty()) {
                    parts.add(text);
                }
            } else if (block instanceof ToolUseBlock tu) {
                String rendered = renderToolUse(tu);
                if (!rendered.isBlank()) {
                    parts.add(rendered);
                }
            } else if (block instanceof ToolResultBlock tr) {
                String rendered = renderToolResult(tr);
                if (!rendered.isBlank()) {
                    parts.add(rendered);
                }
            }
        }

        return parts.isEmpty() ? null : String.join("\n", parts);
    }

    private static String renderToolUse(ToolUseBlock tu) {
        if (tu == null || safe(tu.getName()).isBlank()) {
            return "";
        }

        StringBuilder sb = new StringBuilder();
        sb.append("[tool_call: ").append(tu.getName());

        if (tu.getInput() != null && !tu.getInput().isEmpty()) {
            try {
                String inputJson = JsonUtils.getJsonCodec().toJson(tu.getInput());
                if (inputJson.length() > TOOL_INPUT_MAX_LENGTH) {
                    inputJson = inputJson.substring(0, TOOL_INPUT_MAX_LENGTH) + "...";
                }
                sb.append("(").append(inputJson).append(")");
            } catch (Exception e) {
                sb.append("(...)");
            }
        }

        sb.append("]");
        return sb.toString();
    }

    private static String renderToolResult(ToolResultBlock tr) {
        if (tr == null) {
            return "";
        }

        StringBuilder sb = new StringBuilder();
        sb.append("[tool_result");
        if (!safe(tr.getName()).isBlank()) {
            sb.append(": ").append(tr.getName());
        }
        sb.append("]");

        String output = renderToolResultOutput(tr);
        if (!output.isBlank()) {
            sb.append(" ").append(output);
        }
        return sb.toString();
    }

    private static String renderToolResultOutput(ToolResultBlock tr) {
        List<ContentBlock> outputs = tr.getOutput();
        if (outputs == null || outputs.isEmpty()) {
            return "";
        }

        String rendered = outputs.stream()
                .filter(TextBlock.class::isInstance)
                .map(TextBlock.class::cast)
                .map(TextBlock::getText)
                .map(DefaultMemoryPromptProvider::safe)
                .map(String::strip)
                .filter(text -> !text.isEmpty())
                .collect(Collectors.joining("\n"));

        if (rendered.length() > TOOL_OUTPUT_MAX_LENGTH) {
            return rendered.substring(0, TOOL_OUTPUT_MAX_LENGTH) + "...(truncated)";
        }
        return rendered;
    }

    private static String renderRecentRetrievedDailyMemories(MemoryRecordContext context) {
        if (context == null || context.getRetrievedRecentDailyMemories() == null || context.getRetrievedRecentDailyMemories().isEmpty()) {
            return "无";
        }
        return context.getRetrievedRecentDailyMemories().stream()
                .filter(item -> item != null && !item.isBlank())
                .distinct()
                .collect(Collectors.joining("\n"));
    }

    private static String renderOrderedIncrements(List<String> increments) {
        if (increments == null || increments.isEmpty()) {
            return "无";
        }
        List<String> items = increments.stream()
                .filter(item -> item != null && !item.isBlank())
                .toList();
        if (items.isEmpty()) {
            return "无";
        }
        return java.util.stream.IntStream.range(0, items.size())
                .mapToObj(index -> (index + 1) + ". " + items.get(index))
                .collect(Collectors.joining("\n"));
    }

    private static String renderLongTermMemory(MemoryRecordContext context) {
        if (context == null || safe(context.getLongTermMemory()).isBlank()) {
            return "无";
        }
        List<String> lines = Arrays.stream(context.getLongTermMemory().split("\\R"))
                .map(DefaultMemoryPromptProvider::safe)
                .map(String::strip)
                .filter(line -> !line.isEmpty())
                .collect(Collectors.toList());
        if (lines.isEmpty()) {
            return "无";
        }

        LinkedHashSet<String> uniqueLines = new LinkedHashSet<>();
        for (String line : lines) {
            if (line.startsWith("- ") || line.startsWith("* ")) {
                uniqueLines.add(line);
            } else {
                uniqueLines.add("- " + line);
            }
        }
        return String.join("\n", uniqueLines);
    }
}