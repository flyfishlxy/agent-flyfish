package com.flyfish.agent.infrastructure.util;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Date;
import java.util.List;
import java.util.Map;

/**
 * Jackson 工具类，提供常用的 JSON 序列化/反序列化方法
 *
 * 
 * @since 2026-05-20
 */
public class JackSonUtils {
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    static {
        JavaTimeModule javaTimeModule = new JavaTimeModule();
        javaTimeModule.addSerializer(LocalDateTime.class, new JackSonCustomJavaTimeSerializers.LocalDateTimeTimestampSerializer());
        javaTimeModule.addDeserializer(LocalDateTime.class, new JackSonCustomJavaTimeSerializers.LocalDateTimeDeserializer());
        javaTimeModule.addSerializer(LocalDate.class, new JackSonCustomJavaTimeSerializers.LocalDateTimestampSerializer());
        javaTimeModule.addDeserializer(LocalDate.class, new JackSonCustomJavaTimeSerializers.LocalDateDeserializer());
        javaTimeModule.addDeserializer(Date.class, new JackSonCustomJavaTimeSerializers.DateFormatterDeserializer());
        // 注册 Java 8 时间模块（支持 LocalDate、LocalDateTime 等）
        OBJECT_MAPPER.registerModule(javaTimeModule);
        // 禁用日期时间戳输出（例如：LocalDateTime 格式化为 "2025-02-15T10:00:00"）
        //OBJECT_MAPPER.enable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        // 反序列化时，如果 JSON 中有未知属性，不抛出异常
        OBJECT_MAPPER.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        // 序列化时，空 Bean 不抛出异常（直接输出空对象）
        OBJECT_MAPPER.configure(SerializationFeature.FAIL_ON_EMPTY_BEANS, false);
        OBJECT_MAPPER.setSerializationInclusion(JsonInclude.Include.ALWAYS);
        // 美化输出（可选）
        // OBJECT_MAPPER.enable(SerializationFeature.INDENT_OUTPUT);\

    }

    /**
     * 将对象转换为 JSON 字符串
     */
    public static String toJson(Object object) {
        try {
            return OBJECT_MAPPER.writeValueAsString(object);
        } catch (JsonProcessingException e) {
            throw new RuntimeException("序列化 JSON 失败", e);
        }
    }

    /**
     * 将 JSON 字符串转换为指定类型的对象
     */
    public static <T> T fromJson(String json, Class<T> clazz) {
        try {
            return OBJECT_MAPPER.readValue(json, clazz);
        } catch (IOException e) {
            throw new RuntimeException("反序列化 JSON 失败", e);
        }
    }

    /**
     * 将 JSON 字符串转换为泛型类型（如 List<Bean>、Map<String, Bean> 等）
     */
    public static <T> T fromJson(String json, TypeReference<T> typeReference) {
        try {
            return OBJECT_MAPPER.readValue(json, typeReference);
        } catch (IOException e) {
            throw new RuntimeException("反序列化 JSON 失败", e);
        }
    }

    /**
     * 将 JSON 字符串转换为 List 对象（指定元素类型）
     */
    public static <T> List<T> fromJsonList(String json, Class<T> elementClass) {
        return fromJson(json, new TypeReference<List<T>>() {});
    }

    /**
     * 将 JSON 字符串转换为 Map<String, Object>
     */
    public static Map<String, Object> fromJsonToMap(String json) {
        return fromJson(json, new TypeReference<Map<String, Object>>() {});
    }

    /**
     * 将对象格式化为带缩进的 JSON 字符串（便于调试）
     */
    public static String toPrettyJson(Object object) {
        try {
            return OBJECT_MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(object);
        } catch (JsonProcessingException e) {
            throw new RuntimeException("格式化 JSON 失败", e);
        }
    }

    /**
     * 获取 ObjectMapper 实例（方便扩展自定义配置）
     */
    public static ObjectMapper getObjectMapper() {
        return OBJECT_MAPPER;
    }

    public static JsonNode readTree(String json) {
        try {
            return OBJECT_MAPPER.readTree(json);
        } catch (JsonProcessingException e) {
            throw new RuntimeException("tree操作 JSON 字符串失败", e);
        }
    }

}
