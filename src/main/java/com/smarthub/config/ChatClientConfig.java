package com.smarthub.config;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Cấu hình ChatClient bean cho toàn hệ thống SmartHub.
 * Spring AI tự động injection ChatClient.Builder (dựa trên active profile: Ollama hoặc OpenAI/OpenRouter).
 */
@Configuration
public class ChatClientConfig {

    @Bean
    public ChatClient chatClient(ChatClient.Builder builder) {
        return builder.build();
    }
}
