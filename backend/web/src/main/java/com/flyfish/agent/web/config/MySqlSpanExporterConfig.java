package com.flyfish.agent.web.config;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.opentelemetry.api.common.AttributeKey;
import io.opentelemetry.api.common.Attributes;
import io.opentelemetry.sdk.common.CompletableResultCode;
import io.opentelemetry.sdk.trace.SpanProcessor;
import io.opentelemetry.sdk.trace.data.EventData;
import io.opentelemetry.sdk.trace.data.SpanData;
import io.opentelemetry.sdk.trace.export.BatchSpanProcessor;
import io.opentelemetry.sdk.trace.export.SpanExporter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * MySQL Span 导出器配置，将链路追踪数据持久化到 MySQL，同时保留 OTLP 导出器。
 *
 * 
 * @since 2026-05-20
 */
@Slf4j
@Configuration
public class MySqlSpanExporterConfig {

    @Bean
    @ConditionalOnProperty(prefix = "agentflyfish.observability.mysql-exporter", name = "enabled", havingValue = "true")
    public SpanExporter mySqlSpanExporter(DataSource dataSource, ObjectMapper objectMapper, Environment environment) {
        String tableName = environment.getProperty("agentflyfish.observability.mysql-exporter.table-name", "agent_trace_span");
        return new MySqlSpanExporter(dataSource, objectMapper, tableName);
    }

    @Bean
    @ConditionalOnProperty(prefix = "agentflyfish.observability.mysql-exporter", name = "enabled", havingValue = "true")
    public SpanProcessor mySqlSpanProcessor(@Qualifier("mySqlSpanExporter") SpanExporter mySqlSpanExporter,
                                            Environment environment) {
        int maxQueueSize = environment.getProperty("agentflyfish.observability.mysql-exporter.max-queue-size", Integer.class, 2048);
        int maxExportBatchSize = environment.getProperty("agentflyfish.observability.mysql-exporter.max-export-batch-size", Integer.class, 256);
        long scheduleDelayMs = environment.getProperty("agentflyfish.observability.mysql-exporter.schedule-delay-ms", Long.class, 1000L);
        long exporterTimeoutMs = environment.getProperty("agentflyfish.observability.mysql-exporter.exporter-timeout-ms", Long.class, 30000L);

        return BatchSpanProcessor.builder(mySqlSpanExporter)
                .setMaxQueueSize(maxQueueSize)
                .setMaxExportBatchSize(maxExportBatchSize)
                .setScheduleDelay(scheduleDelayMs, TimeUnit.MILLISECONDS)
                .setExporterTimeout(exporterTimeoutMs, TimeUnit.MILLISECONDS)
                .build();
    }

    @Slf4j
    @RequiredArgsConstructor
    static class MySqlSpanExporter implements SpanExporter {

        private static final String INSERT_SQL_TEMPLATE = """
                INSERT INTO %s (
                  trace_id, span_id, parent_span_id, name, kind, start_time_unix_nano, end_time_unix_nano,
                  duration_ms, status_code, status_message, service_name, instrumentation_scope,
                  attributes_json, events_json, resource_json, created_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;

        private final DataSource dataSource;
        private final ObjectMapper objectMapper;
        private final String tableName;

        @Override
        public CompletableResultCode export(Collection<SpanData> spans) {
            if (spans == null || spans.isEmpty()) {
                return CompletableResultCode.ofSuccess();
            }
            String insertSql = INSERT_SQL_TEMPLATE.formatted(tableName);
            try (Connection connection = dataSource.getConnection();
                 PreparedStatement statement = connection.prepareStatement(insertSql)) {
                for (SpanData span : spans) {
                    bind(statement, span);
                    statement.addBatch();
                }
                statement.executeBatch();
                return CompletableResultCode.ofSuccess();
            } catch (Exception ex) {
                // Do not block trace pipeline when DB exporter fails.
                log.error("MySQL span exporter failed, batchSize={}", spans.size(), ex);
                return CompletableResultCode.ofSuccess();
            }
        }

        @Override
        public CompletableResultCode flush() {
            return CompletableResultCode.ofSuccess();
        }

        @Override
        public CompletableResultCode shutdown() {
            return CompletableResultCode.ofSuccess();
        }

        private void bind(PreparedStatement statement, SpanData span) throws Exception {
            long durationMs = Math.max(0L, (span.getEndEpochNanos() - span.getStartEpochNanos()) / 1_000_000L);
            String scopeName = span.getInstrumentationScopeInfo() == null ? null : span.getInstrumentationScopeInfo().getName();
            String scopeVersion = span.getInstrumentationScopeInfo() == null ? null : span.getInstrumentationScopeInfo().getVersion();
            String scope = scopeVersion == null ? scopeName : scopeName + ":" + scopeVersion;

            statement.setString(1, span.getTraceId());
            statement.setString(2, span.getSpanId());
            statement.setString(3, span.getParentSpanId());
            statement.setString(4, span.getName());
            statement.setString(5, span.getKind().name());
            statement.setLong(6, span.getStartEpochNanos());
            statement.setLong(7, span.getEndEpochNanos());
            statement.setLong(8, durationMs);
            statement.setString(9, span.getStatus().getStatusCode().name());
            statement.setString(10, span.getStatus().getDescription());
            statement.setString(11, resolveServiceName(span.getResource().getAttributes()));
            statement.setString(12, scope);
            statement.setString(13, toJson(attributesToMap(span.getAttributes())));
            statement.setString(14, toJson(eventsToMap(span.getEvents())));
            statement.setString(15, toJson(attributesToMap(span.getResource().getAttributes())));
            statement.setTimestamp(16, Timestamp.from(Instant.now()));
        }

        private String resolveServiceName(Attributes attributes) {
            return attributes.get(AttributeKey.stringKey("service.name"));
        }

        private Map<String, Object> attributesToMap(Attributes attributes) {
            Map<String, Object> result = new LinkedHashMap<>();
            attributes.forEach((key, value) -> result.put(key.getKey(), value));
            return result;
        }

        private List<Map<String, Object>> eventsToMap(List<EventData> events) {
            List<Map<String, Object>> result = new ArrayList<>(events.size());
            for (EventData event : events) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("name", event.getName());
                row.put("epochNanos", event.getEpochNanos());
                row.put("attributes", attributesToMap(event.getAttributes()));
                result.add(row);
            }
            return result;
        }

        private String toJson(Object value) {
            try {
                return objectMapper.writeValueAsString(value);
            } catch (JsonProcessingException ex) {
                return String.valueOf(value);
            }
        }
    }
}
