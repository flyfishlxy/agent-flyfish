package com.flyfish.agent.tool.tools;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.agentscope.core.tool.Tool;
import io.agentscope.core.tool.ToolParam;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 服务端可执行工具：查询当前时间（非 HITL，由框架在服务端直接调用）。
 */
public class CurrentTimeTool {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    @Tool(
            name = "get_current_time",
            description = """
                    查询当前服务器时间。
                    返回 JSON 字符串，包含 iso_utc（UTC ISO-8601）、epoch_millis；
                    若传入有效 IANA 时区，则额外包含 timezone 与 zoned（带偏移的 ISO 字符串）。
                    """)
    public String getCurrentTime(
            @ToolParam(
                    name = "timezone",
                    description = "可选：IANA 时区，例如 Asia/Shanghai",
                    required = false)
            String timezone) {
        Instant now = Instant.now();
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("iso_utc", now.toString());
        root.put("epoch_millis", now.toEpochMilli());

        if (timezone != null && !timezone.isBlank()) {
            String tz = timezone.trim();
            try {
                ZoneId zoneId = ZoneId.of(tz);
                ZonedDateTime zdt = now.atZone(zoneId);
                root.put("timezone", tz);
                root.put("zoned", zdt.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME));
            } catch (Exception ignored) {
                root.put("timezone_error", "invalid_iana_timezone");
                root.put("timezone_input", tz);
            }
        }
        try {
            return OBJECT_MAPPER.writeValueAsString(root);
        } catch (Exception e) {
            return "{\"error\":\"json_serialization_failed\"}";
        }
    }
}
