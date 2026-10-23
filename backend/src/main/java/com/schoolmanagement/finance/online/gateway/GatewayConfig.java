package com.schoolmanagement.finance.online.gateway;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.web.client.RestClient;

import java.util.Locale;

/**
 * The switch: {@code app.payments.gateway} is {@code simulated} (the default:
 * no internet, no money) or {@code razorpay}. Any other name stops the
 * application at startup rather than leaving parents unable to pay without
 * anyone knowing why.
 *
 * <p>Simulated starts only under the local or test profile (security review
 * pass 2, finding 1): anywhere else a parent could "pay" a fee for nothing.
 */
@Configuration
public class GatewayConfig {

    @Bean
    PaymentGateway paymentGateway(@Value("${app.payments.gateway:simulated}") String name,
                                  @Value("${app.payments.razorpay-base-url:https://api.razorpay.com}") String baseUrl,
                                  Environment environment) {
        return switch (name.trim().toLowerCase(Locale.ROOT)) {
            case SimulatedGateway.NAME -> {
                // Its "pay" button records a real receipt with no money moved.
                // Fail safe, as with the profiles: only where nobody pays real fees.
                if (!environment.acceptsProfiles(Profiles.of("local", "test"))) {
                    throw new IllegalStateException("The simulated payment gateway records receipts without "
                            + "taking money, so it runs only under the local or test profile. "
                            + "Set PAYMENTS_GATEWAY=razorpay on this server.");
                }
                yield new SimulatedGateway();
            }
            case RazorpayGateway.NAME -> new RazorpayGateway(RestClient.builder(), baseUrl);
            default -> throw new IllegalStateException(
                    "No payment gateway called '%s'. Set app.payments.gateway to simulated or razorpay.".formatted(name));
        };
    }
}
