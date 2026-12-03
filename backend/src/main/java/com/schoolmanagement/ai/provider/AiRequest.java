package com.schoolmanagement.ai.provider;

/**
 * What goes to the AI: fixed instructions and the user's part.
 *
 * @param system          the app's own instructions for this feature
 * @param user            the text written for this one request (class, subject and topic; computed
 *                        numbers; or a student's typed question -- never a name or a record)
 * @param maxOutputTokens the longest answer wanted
 * @param simulatedReply  the sample answer the simulated mode gives, so a school can try the feature
 *                        without a key and tests see a realistic reply; never sent anywhere
 */
public record AiRequest(String system, String user, int maxOutputTokens, String simulatedReply) {
}
