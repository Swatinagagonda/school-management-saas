package com.schoolmanagement.ai.provider;

/** One way to get an answer: the simulated sample answers, or a real AI service with the school's own key. */
public interface AiProvider {

    /** Asks for one answer. {@code apiKey} is the school's own key (decrypted just for this call), or null. */
    AiReply complete(AiRequest request, String apiKey);
}
