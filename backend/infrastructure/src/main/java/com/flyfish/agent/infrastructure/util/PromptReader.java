package com.flyfish.agent.infrastructure.util;

import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.Map;

/**
 * 读取prompt工具类
 *
 * 
 * @since 2026-05-20
 */
@Slf4j
@Component
public class PromptReader {
    /**
     * 特殊分隔符，用去区分user还是system
     */
    private final static String PROMPT_SPLIT = "<!-- user prompt -->";

    /**
     * 获取提示词
     *
     * @return {@link String }
     */
    public static String readPrompt(String fileName) {
        StringBuilder content = new StringBuilder();
        try (InputStream inputStream = PromptReader.class.getClassLoader().getResourceAsStream("prompt/" + fileName)) {
            if (inputStream == null) {
                log.error("无法找到prompt文件: {}", fileName);
                return "";
            }
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    content.append(line).append("\n");
                }
            }
        } catch (IOException e) {
            log.error("读取prompt文件时发生IO异常: {}", fileName, e);
        }
        return content.toString();
    }


    public static Prompt readPromptSplit(String fileName, Map<String, String> replaceMap) {
        String prompt = readPromptAndReplace(fileName, replaceMap);
        if (StringUtils.isBlank(prompt)) {
            return null;
        }
        //拆分
        if (prompt.contains(PROMPT_SPLIT)) {
            String[] split = prompt.split(PROMPT_SPLIT);
            return new Prompt(split[0], split[1]);
        }
        //否则都是为 system
        return new Prompt(prompt, "");
    }


    public static String readPromptAndReplace(String fileName, Map<String, String> replaceMap) {
        String prompt = readPrompt(fileName);
        if (StringUtils.isBlank(prompt)) {
            return prompt;
        }
        if (StringUtils.isNotBlank(prompt)) {
            for (Map.Entry<String, String> entry : replaceMap.entrySet()) {
                prompt = prompt.replace("{" + entry.getKey() + "}", entry.getValue());
            }
        }
        return prompt;
    }


    @Data
    public static class Prompt {

        private String systemPrompt;

        private String userPrompt;


        public Prompt(String systemPrompt, String userPrompt) {
            this.systemPrompt = systemPrompt;
            this.userPrompt = userPrompt;
        }

        public Prompt() {
        }
    }


}