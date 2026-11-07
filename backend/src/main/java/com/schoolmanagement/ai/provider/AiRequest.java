package com.schoolmanagement.ai.provider;

/**
 * What goes to the AI: fixed instructions and the user's part.
 *
 * @param system          the app's own instructions for this feature
 * @param user            the text written for this one request
 * @param fast            true for the cheaper, quicker model (help answers)
 * @param maxOutputTokens the longest answer wanted
 * @param simulatedReply  what the simulated provider answers, so development
 *                        and tests see a realistic reply without any cost;
 *                        never sent anywhere
 */
public record AiRequest(String system, String user, boolean fast, int maxOutputTokens, String simulatedReply) {

    public int charsSent() {
        return (system == null ? 0 : system.length()) + (user == null ? 0 : user.length());
    }
}
