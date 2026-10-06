package com.schoolmanagement.messaging.provider;

import com.schoolmanagement.messaging.MessageChannel;
import com.schoolmanagement.messaging.MobileNumber;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Test mode: the message is written, stored and marked "Test", and nothing
 * leaves the server. The default for both channels until a school has a real
 * provider account; it never opens a network connection.
 */
public final class TestMessageProvider implements MessageProvider {

    private static final Logger log = LoggerFactory.getLogger(TestMessageProvider.class);

    private final MessageChannel channel;

    public TestMessageProvider(MessageChannel channel) {
        this.channel = channel;
    }

    @Override
    public MessageChannel channel() {
        return channel;
    }

    @Override
    public String name() {
        return "test";
    }

    @Override
    public boolean isTest() {
        return true;
    }

    @Override
    public Result send(String phone, String text) {
        // The number masked, and not the text: a log is not the place for a
        // child's absence or a family's fee balance.
        log.debug("Test mode: {} to {} not sent", channel, MobileNumber.mask(phone));
        return Result.test();
    }
}
