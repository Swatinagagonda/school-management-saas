package com.schoolmanagement.messaging.provider;

import com.schoolmanagement.messaging.MessageChannel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.Map;

/**
 * The switch: which provider each channel uses, from
 * {@code app.messaging.sms.provider} and {@code app.messaging.whatsapp.provider}.
 *
 * <p>Both default to {@code test}. A name with no provider built for it stops
 * the application at startup rather than quietly sending nothing: a school
 * that thinks its parents are being told, when they are not, is the failure
 * this guards against.
 */
@Component
public class MessageProviders {

    public static final String TEST = "test";

    private final Map<MessageChannel, MessageProvider> providers = new EnumMap<>(MessageChannel.class);

    @org.springframework.beans.factory.annotation.Autowired
    public MessageProviders(@Value("${app.messaging.sms.provider:test}") String sms,
                            @Value("${app.messaging.whatsapp.provider:test}") String whatsApp) {
        providers.put(MessageChannel.SMS, pick(MessageChannel.SMS, sms, "sms"));
        providers.put(MessageChannel.WHATSAPP, pick(MessageChannel.WHATSAPP, whatsApp, "whatsapp"));
    }

    /** For tests: these providers, as they are. */
    public MessageProviders(MessageProvider sms, MessageProvider whatsApp) {
        providers.put(MessageChannel.SMS, sms);
        providers.put(MessageChannel.WHATSAPP, whatsApp);
    }

    public MessageProvider forChannel(MessageChannel channel) {
        return providers.get(channel);
    }

    /** Whether every channel is in test mode, for the screens to say so. */
    public boolean allTest() {
        return providers.values().stream().allMatch(MessageProvider::isTest);
    }

    private static MessageProvider pick(MessageChannel channel, String name, String key) {
        String chosen = name == null ? TEST : name.trim().toLowerCase(java.util.Locale.ROOT);
        if (chosen.isEmpty() || chosen.equals(TEST)) {
            return new TestMessageProvider(channel);
        }
        throw new IllegalStateException(("No %s provider called '%s' is built yet. "
                + "Set app.messaging.%s.provider to 'test' until it is.").formatted(channel, name, key));
    }
}
