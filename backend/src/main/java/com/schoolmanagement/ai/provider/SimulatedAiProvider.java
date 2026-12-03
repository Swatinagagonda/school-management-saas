package com.schoolmanagement.ai.provider;

import org.springframework.stereotype.Component;

/** Sample answers: nothing leaves the server and nothing is paid for. Used until a school saves its own key. */
@Component
public class SimulatedAiProvider implements AiProvider {

    public static final String MODEL = "simulated";

    @Override
    public AiReply complete(AiRequest request, String apiKey) {
        String text = request.simulatedReply() != null && !request.simulatedReply().isBlank()
                ? request.simulatedReply()
                : "(Sample answer: no text left this server.)";
        return new AiReply(text, MODEL);
    }
}
