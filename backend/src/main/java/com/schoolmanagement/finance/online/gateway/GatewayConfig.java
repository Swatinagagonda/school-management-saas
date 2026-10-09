package com.schoolmanagement.finance.online.gateway;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

import java.util.Locale;

/**
 * The switch: {@code app.payments.gateway} is {@code simulated} (the default:
 * no internet, no money) or {@code razorpay}. Any other name stops the
 * application at startup rather than leaving parents unable to pay without
 * anyone knowing why.
 */
@Configuration
public class GatewayConfig {

    @Bean
    PaymentGateway paymentGateway(@Value("${app.payments.gateway:simulated}") String name,
                                  @Value("${app.payments.razorpay-base-url:https://api.razorpay.com}") String baseUrl) {
        return switch (name.trim().toLowerCase(Locale.ROOT)) {
            case SimulatedGateway.NAME -> new SimulatedGateway();
            case RazorpayGateway.NAME -> new RazorpayGateway(RestClient.builder(), baseUrl);
            default -> throw new IllegalStateException(
                    "No payment gateway called '%s'. Set app.payments.gateway to simulated or razorpay.".formatted(name));
        };
    }
}
