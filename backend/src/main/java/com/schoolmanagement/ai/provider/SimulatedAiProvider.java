package com.schoolmanagement.ai.provider;

/**
 * For development and tests: nothing leaves this computer and nothing costs
 * anything. It answers with the feature's own sample reply, or a short note
 * when there is none.
 */
public class SimulatedAiProvider implements AiProvider {

    public static final String NAME = "simulated";

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public boolean external() {
        return false;
    }

    @Override
    public String modelFor(AiRequest request) {
        return NAME;
    }

    @Override
    public AiReply complete(AiRequest request) {
        String text = request.simulatedReply() != null && !request.simulatedReply().isBlank()
                ? request.simulatedReply()
                : "(Simulated AI: no text left this computer.)";
        return new AiReply(text, NAME);
    }
}
