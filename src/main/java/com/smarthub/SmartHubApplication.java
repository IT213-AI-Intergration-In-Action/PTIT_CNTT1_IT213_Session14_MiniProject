package com.smarthub;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * SmartHub — AI-Powered Smart Logistics Operations Center
 *
 * 4 phân hệ nghiên cứu:
 *   Module 1 (RAG)    : GET  /api/v1/rag/ask, POST /api/v1/rag/ingest
 *   Module 2 (Agent)  : POST /api/v1/operations/chat
 *   Module 3 (MCP)    : POST /api/v1/analytics/chat
 *   Module 4 (LLMOps) : GET  /api/v1/llmops/status
 *
 * Kích hoạt profile:
 *   -Dspring.profiles.active=local   → Ollama (llama3.2 + nomic-embed-text)
 *   -Dspring.profiles.active=cloud   → OpenAI (gpt-4o-mini + text-embedding-3-small) + Langfuse
 */
@SpringBootApplication
public class SmartHubApplication {

    public static void main(String[] args) {
        SpringApplication.run(SmartHubApplication.class, args);
    }
}
