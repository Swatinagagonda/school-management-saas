package com.schoolmanagement.finance.online.gateway;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Security review pass 2, finding 1. The simulated gateway's "pay" button
 * records a real receipt with no money moved. It was the default everywhere,
 * so a production server started without PAYMENTS_GATEWAY let anyone holding
 * a pay link mark a fee paid for nothing.
 */
@DisplayName("Payment gateway switch")
class GatewayConfigTest {

    private static final String BASE = "https://api.razorpay.com";

    private static MockEnvironment profiles(String... active) {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles(active);
        return environment;
    }

    @Test
    @DisplayName("simulated is refused in production, and with no profile at all")
    void simulatedOnlyForDevelopmentAndTests() {
        GatewayConfig config = new GatewayConfig();

        assertThatThrownBy(() -> config.paymentGateway("simulated", BASE, profiles("prod")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("PAYMENTS_GATEWAY=razorpay");
        assertThatThrownBy(() -> config.paymentGateway("simulated", BASE, profiles()))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> config.paymentGateway(" Simulated ", BASE, profiles("prod")))
                .isInstanceOf(IllegalStateException.class);

        assertThat(config.paymentGateway("simulated", BASE, profiles("local"))).isInstanceOf(SimulatedGateway.class);
        assertThat(config.paymentGateway("simulated", BASE, profiles("test"))).isInstanceOf(SimulatedGateway.class);
    }

    @Test
    @DisplayName("Razorpay starts under any profile; an unknown name never does")
    void razorpayAnywhere() {
        GatewayConfig config = new GatewayConfig();

        assertThat(config.paymentGateway("razorpay", BASE, profiles("prod"))).isInstanceOf(RazorpayGateway.class);
        assertThat(config.paymentGateway("razorpay", BASE, profiles())).isInstanceOf(RazorpayGateway.class);
        assertThatThrownBy(() -> config.paymentGateway("paypal", BASE, profiles("local")))
                .isInstanceOf(IllegalStateException.class);
    }
}
