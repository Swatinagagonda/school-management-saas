package com.schoolmanagement.finance.online;

import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.finance.online.dto.OnlinePaymentDtos;
import com.schoolmanagement.finance.online.gateway.PaymentGateway;
import com.schoolmanagement.finance.online.gateway.RazorpayGateway;
import com.schoolmanagement.platform.plan.PlanFeature;
import com.schoolmanagement.platform.plan.PlanGuard;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.tenant.TenantContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * A school's own Razorpay keys (owner decision), as the settings screen sees
 * them. Secrets go in encrypted and never come back out: the screen is told
 * only whether each is set and how the key secret ends.
 */
@Service
public class OnlineSettingsService {

    private final GatewaySettingsRepository repository;
    private final SecretBox secrets;
    private final PaymentGateway gateway;
    private final PayLinkService payLinks;
    private final SchoolRepository schools;
    private final String apiBaseUrl;
    private final PlanGuard planGuard;

    public OnlineSettingsService(GatewaySettingsRepository repository, SecretBox secrets, PaymentGateway gateway,
                                 PayLinkService payLinks, SchoolRepository schools,
                                 @Value("${app.payments.api-base-url:http://localhost:8080}") String apiBaseUrl,
                                 PlanGuard planGuard) {
        this.planGuard = planGuard;
        this.repository = repository;
        this.secrets = secrets;
        this.gateway = gateway;
        this.payLinks = payLinks;
        this.schools = schools;
        this.apiBaseUrl = apiBaseUrl.replaceAll("/+$", "");
    }

    @Transactional(readOnly = true)
    public OnlinePaymentDtos.Settings settings() {
        GatewaySettings s = repository.findFirstByOrderByIdAsc().orElseGet(GatewaySettings::new);
        String ending = null;
        if (s.getKeySecretEnc() != null && secrets.isConfigured()) {
            String secret = secrets.decrypt(s.getKeySecretEnc());
            ending = secret.length() <= 4 ? "****" : secret.substring(secret.length() - 4);
        }
        String schoolId = schools.findById(TenantContext.require()).map(x -> x.getUuid().toString()).orElse("");
        return new OnlinePaymentDtos.Settings(secrets.isConfigured(), gateway.name(), s.isEnabled(), s.isLiveAllowed(),
                s.getKeyId(), s.getKeySecretEnc() != null, ending, s.getWebhookSecretEnc() != null,
                apiBaseUrl + "/api/v1/public/payments/razorpay/webhook/" + schoolId,
                secrets.isConfigured() && s.ready(), s.isLiveKey());
    }

    @Transactional
    public OnlinePaymentDtos.Settings update(OnlinePaymentDtos.UpdateSettings request) {
        if (!secrets.isConfigured()) {
            throw new BusinessRuleException("Online payments need PAYMENTS_ENCRYPTION_KEY set on the server first");
        }
        GatewaySettings s = repository.findFirstByOrderByIdAsc().orElseGet(GatewaySettings::new);
        String keyId = request.keyId() == null ? null : request.keyId().trim();
        if (keyId != null && !keyId.isEmpty()) {
            if (RazorpayGateway.NAME.equals(gateway.name()) && !keyId.matches("rzp_(test|live)_[A-Za-z0-9]+")) {
                throw new BusinessRuleException("A Razorpay key id starts rzp_test_ or rzp_live_");
            }
            s.setKeyId(keyId);
        }
        if (request.keySecret() != null && !request.keySecret().isBlank()) {
            s.setKeySecretEnc(secrets.encrypt(request.keySecret().trim()));
        }
        if (request.webhookSecret() != null && !request.webhookSecret().isBlank()) {
            s.setWebhookSecretEnc(secrets.encrypt(request.webhookSecret().trim()));
        }
        s.setLiveAllowed(request.liveAllowed());
        if (request.enabled()) {
            planGuard.requireFeature(PlanFeature.ONLINE_PAYMENTS);
        }
        if (request.enabled() && (s.getKeyId() == null || s.getKeySecretEnc() == null || s.getWebhookSecretEnc() == null)) {
            throw new BusinessRuleException("Enter the key id, key secret and webhook secret before turning online payments on");
        }
        if (request.enabled() && s.isLiveKey() && !request.liveAllowed()) {
            throw new BusinessRuleException("These are live keys, which take real money: tick Allow live payments to use them");
        }
        s.setEnabled(request.enabled());
        repository.save(s);
        return settings();
    }

    @Transactional(readOnly = true)
    public OnlinePaymentDtos.Check check() {
        GatewaySettings s = repository.findFirstByOrderByIdAsc()
                .filter(x -> x.getKeyId() != null && x.getKeySecretEnc() != null && x.getWebhookSecretEnc() != null)
                .orElseThrow(() -> new BusinessRuleException("Enter the keys first"));
        return new OnlinePaymentDtos.Check(gateway.check(payLinks.keys(s)));
    }
}
