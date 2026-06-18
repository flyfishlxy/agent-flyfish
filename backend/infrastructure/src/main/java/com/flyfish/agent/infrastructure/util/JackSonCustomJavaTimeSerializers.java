package com.flyfish.agent.infrastructure.util;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.SerializerProvider;

import java.io.IOException;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Date;

/**
 * Jackson 自定义 Java 时间类型序列化/反序列化器集合，支持时间戳与字符串两种格式
 *
 * 
 * @since 2026-05-20
 */
public class JackSonCustomJavaTimeSerializers {

    // 时区设置：默认使用系统时区，生产环境请改为固定时区避免时区漂移
    private static final ZoneId ZONE = ZoneId.systemDefault();
    // 定义日期时间格式
    private static final String DATE_TIME_PATTERN = "yyyy-MM-dd HH:mm:ss.SSS";
    private static final String DATE_PATTERN = "yyyy-MM-dd";
    private static final DateTimeFormatter DATETIME_FORMATTER = DateTimeFormatter.ofPattern(DATE_TIME_PATTERN);
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern(DATE_PATTERN);


    // ==================== LocalDateTime 转换器 ====================

    /**
     * 将 LocalDateTime 序列化为毫秒时间戳（13位）
     */
    public static class LocalDateTimeTimestampSerializer extends JsonSerializer<LocalDateTime> {
        @Override
        public void serialize(LocalDateTime value, JsonGenerator gen, SerializerProvider serializers) throws IOException {
            if (value == null) {
                gen.writeNull();
            } else {
                long timestamp = value.atZone(ZONE).toInstant().toEpochMilli();
                gen.writeNumber(timestamp);
            }
        }
    }

    /**
     * 将毫秒时间戳反序列化为 LocalDateTime
     */
    public static class LocalDateTimeTimestampDeserializer extends JsonDeserializer<LocalDateTime> {
        @Override
        public LocalDateTime deserialize(JsonParser p, DeserializationContext ctxt) throws IOException {
            // 只处理数字类型的时间戳
            if (p.currentToken() == JsonToken.VALUE_NUMBER_INT) {
                long timestamp = p.getLongValue();
                return LocalDateTime.ofInstant(Instant.ofEpochMilli(timestamp), ZONE);
            }
            // 如果不是数字，可以抛出异常或返回 null
            return null;
        }
    }

    // ==================== LocalDate 转换器 ====================

    /**
     * 将 LocalDate 序列化为毫秒时间戳（当日凌晨的毫秒数）
     */
    public static class LocalDateTimestampSerializer extends JsonSerializer<LocalDate> {
        @Override
        public void serialize(LocalDate value, JsonGenerator gen, SerializerProvider serializers) throws IOException {
            if (value == null) {
                gen.writeNull();
            } else {
                long timestamp = value.atStartOfDay(ZONE).toInstant().toEpochMilli();
                gen.writeNumber(timestamp);
            }
        }
    }

    /**
     * 将毫秒时间戳反序列化为 LocalDate（取当天日期）
     */
    public static class LocalDateTimestampDeserializer extends JsonDeserializer<LocalDate> {
        @Override
        public LocalDate deserialize(JsonParser p, DeserializationContext ctxt) throws IOException {
            if (p.currentToken() == JsonToken.VALUE_NUMBER_INT) {
                long timestamp = p.getLongValue();
                return LocalDateTime.ofInstant(Instant.ofEpochMilli(timestamp), ZONE).toLocalDate();
            }
            return null;
        }
    }

    // ==================== LocalDateTime 转换器 ====================

    /**
     * 将 LocalDateTime 序列化为字符串：yyyy-MM-dd HH:mm:ss
     */
    public static class LocalDateTimeFormatterSerializer extends JsonSerializer<LocalDateTime> {
        @Override
        public void serialize(LocalDateTime value, JsonGenerator gen, SerializerProvider serializers) throws IOException {
            if (value == null) {
                gen.writeNull();
            } else {
                gen.writeString(value.format(DATETIME_FORMATTER));
            }
        }
    }

    /**
     * 将字符串（yyyy-MM-dd HH:mm:ss）反序列化为 LocalDateTime
     */
    public static class LocalDateTimeFormatterDeserializer extends JsonDeserializer<LocalDateTime> {
        @Override
        public LocalDateTime deserialize(JsonParser p, DeserializationContext ctxt) throws IOException {
            if (p.currentToken() == JsonToken.VALUE_STRING) {
                String str = p.getText().trim();
                if (str.isEmpty()) {
                    return null;
                }
                return LocalDateTime.parse(str, DATETIME_FORMATTER);
            }
            // 如果不是字符串，抛出异常或返回 null
            return null;
        }
    }

    // ==================== LocalDate 转换器 ====================

    /**
     * 将 LocalDate 序列化为字符串：yyyy-MM-dd
     */
    public static class LocalDateFormatterSerializer extends JsonSerializer<LocalDate> {
        @Override
        public void serialize(LocalDate value, JsonGenerator gen, SerializerProvider serializers) throws IOException {
            if (value == null) {
                gen.writeNull();
            } else {
                gen.writeString(value.format(DATE_FORMATTER));
            }
        }
    }

    /**
     * 将字符串（yyyy-MM-dd）反序列化为 LocalDate
     */
    public static class LocalDateFormatterDeserializer extends JsonDeserializer<LocalDate> {
        @Override
        public LocalDate deserialize(JsonParser p, DeserializationContext ctxt) throws IOException {
            if (p.currentToken() == JsonToken.VALUE_STRING) {
                String str = p.getText().trim();
                if (str.isEmpty()) {
                    return null;
                }
                return LocalDate.parse(str, DATE_FORMATTER);
            }
            return null;
        }
    }

    // ==================== Date 序列化器 ====================

    /**
     * 将 java.util.Date 序列化为字符串：yyyy-MM-dd HH:mm:ss
     */
    public static class DateFormatterSerializer extends JsonSerializer<Date> {
        @Override
        public void serialize(Date value, JsonGenerator gen, SerializerProvider serializers) throws IOException {
            if (value == null) {
                gen.writeNull();
            } else {
                // 每次创建新的 SimpleDateFormat 确保线程安全
                SimpleDateFormat sdf = new SimpleDateFormat(DATE_TIME_PATTERN);
                gen.writeString(sdf.format(value));
            }
        }
    }

    // ==================== Date 反序列化器 ====================

    /**
     * 将字符串（yyyy-MM-dd HH:mm:ss）反序列化为 java.util.Date
     */
    public static class DateFormatterDeserializer extends JsonDeserializer<Date> {
        @Override
        public Date deserialize(JsonParser p, DeserializationContext ctxt) throws IOException {
            if (p.currentToken() == JsonToken.VALUE_STRING) {
                String str = p.getText().trim();
                if (str.isEmpty()) {
                    return null;
                }
                try {
                    SimpleDateFormat sdf = new SimpleDateFormat(DATE_TIME_PATTERN);
                    return sdf.parse(str);
                } catch (ParseException e) {
                    // 解析失败时，可根据需要抛出异常或返回 null
                    throw new IOException("Failed to parse date: " + str, e);
                }
            }
            return null; // 非字符串类型返回 null
        }
    }

    // ==================== LocalDateTime 反序列化器（支持字符串和时间戳） ====================
    public static class LocalDateTimeDeserializer extends JsonDeserializer<LocalDateTime> {
        @Override
        public LocalDateTime deserialize(JsonParser p, DeserializationContext ctxt) throws IOException {
            if (p.currentToken() == JsonToken.VALUE_STRING) {
                // 字符串类型：按格式解析
                String str = p.getText().trim();
                if (str.isEmpty()) {
                    return null;
                }
                try {
                    return LocalDateTime.parse(str, DATETIME_FORMATTER);
                } catch (Exception e) {
                    throw new IOException("Failed to parse LocalDateTime from string: " + str, e);
                }
            } else if (p.currentToken() == JsonToken.VALUE_NUMBER_INT) {
                // 数字类型：当作毫秒时间戳处理
                long timestamp = p.getLongValue();
                try {
                    return LocalDateTime.ofInstant(Instant.ofEpochMilli(timestamp), ZONE);
                } catch (Exception e) {
                    throw new IOException("Failed to parse LocalDateTime from timestamp: " + timestamp, e);
                }
            }
            // 其他类型（如 null 或 对象）返回 null
            return null;
        }
    }

    // ==================== LocalDate 反序列化器（支持字符串和时间戳） ====================
    public static class LocalDateDeserializer extends JsonDeserializer<LocalDate> {
        @Override
        public LocalDate deserialize(JsonParser p, DeserializationContext ctxt) throws IOException {
            if (p.currentToken() == JsonToken.VALUE_STRING) {
                // 字符串类型：按格式解析
                String str = p.getText().trim();
                if (str.isEmpty()) {
                    return null;
                }
                try {
                    return LocalDate.parse(str, DATE_FORMATTER);
                } catch (Exception e) {
                    throw new IOException("Failed to parse LocalDate from string: " + str, e);
                }
            } else if (p.currentToken() == JsonToken.VALUE_NUMBER_INT) {
                // 数字类型：当作毫秒时间戳，转换为该日期（按指定时区）
                long timestamp = p.getLongValue();
                try {
                    return LocalDateTime.ofInstant(Instant.ofEpochMilli(timestamp), ZONE).toLocalDate();
                } catch (Exception e) {
                    throw new IOException("Failed to parse LocalDate from timestamp: " + timestamp, e);
                }
            }
            return null;
        }
    }

    // ==================== Date 反序列化器（支持字符串和时间戳） ====================
    public static class DateDeserializer extends JsonDeserializer<Date> {
        @Override
        public Date deserialize(JsonParser p, DeserializationContext ctxt) throws IOException {
            if (p.currentToken() == JsonToken.VALUE_STRING) {
                String str = p.getText().trim();
                LocalDateTime ldt = LocalDateTime.parse(str, DATETIME_FORMATTER);
                Instant instant = ldt.atZone(ZONE).toInstant();
                return Date.from(instant);
            } else if (p.currentToken() == JsonToken.VALUE_NUMBER_INT) {
                // 数字类型：当作毫秒时间戳处理
                long timestamp = p.getLongValue();
                return new Date(timestamp);
            }
            // 其他类型（如 null 或 对象）返回 null
            return null;
        }
    }
}
