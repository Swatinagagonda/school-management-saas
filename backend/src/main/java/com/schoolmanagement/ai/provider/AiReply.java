package com.schoolmanagement.ai.provider;

/** The AI's answer, and the model that wrote it. */
public record AiReply(String text, String model) {
}
