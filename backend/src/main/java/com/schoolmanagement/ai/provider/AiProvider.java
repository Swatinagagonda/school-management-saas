package com.schoolmanagement.ai.provider;

/**
 * One AI service the school's text goes to. Which one is set on the server
 * ({@code AI_PROVIDER}: simulated, gemini or anthropic), never by a school,
 * so changing provider is a setting and a restart -- no code.
 *
 * <p>A provider only turns a prompt into text. Everything that keeps a
 * school safe -- on or off, the monthly limit, the check that no phone
 * number or email leaves, the log -- happens before and after, in
 * {@link com.schoolmanagement.ai.AiService}, the same for every provider.
 */
public interface AiProvider {

    /** The name in AI_PROVIDER, and in the log. */
    String name();

    /** Whether text leaves this computer. False only for the simulated provider. */
    boolean external();

    /** The model this request would use, for the log. */
    String modelFor(AiRequest request);

    /**
     * Sends the request and returns the text.
     *
     * @throws AiProviderException when the service did not answer usefully
     */
    AiReply complete(AiRequest request);
}
