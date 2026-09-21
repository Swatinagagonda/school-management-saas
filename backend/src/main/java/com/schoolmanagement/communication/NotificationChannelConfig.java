package com.schoolmanagement.communication;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Registers one adapter per {@link DeliveryChannel}.
 *
 * <p>Three of the four are {@link PendingProviderChannel}s, which log and
 * report SKIPPED. Registering them now rather than when providers arrive is
 * what keeps the port honest: with a single implementation an interface is
 * only a claim about extensibility, and the fan-out code never has to cope
 * with a channel that cannot deliver. With these in place it does, from the
 * first day, and the delivery table shows a school exactly which channels
 * reached them and which did not.
 *
 * <p>Swapping in a real provider is one line each.
 */
@Configuration
public class NotificationChannelConfig {

    @Bean
    NotificationChannel emailChannel() {
        return new PendingProviderChannel(DeliveryChannel.EMAIL);
    }

    @Bean
    NotificationChannel smsChannel() {
        return new PendingProviderChannel(DeliveryChannel.SMS);
    }

    @Bean
    NotificationChannel whatsAppChannel() {
        return new PendingProviderChannel(DeliveryChannel.WHATSAPP);
    }
}
