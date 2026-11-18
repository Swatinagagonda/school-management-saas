package com.schoolmanagement.iam.phone;

import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.TooManyRequestsException;
import com.schoolmanagement.iam.auth.AuthService;
import com.schoolmanagement.iam.auth.AuthService.AuthenticationFailedException;
import com.schoolmanagement.iam.auth.dto.LoginResponse;
import com.schoolmanagement.iam.phone.dto.PhoneSignInDtos.AccountChoice;
import com.schoolmanagement.iam.phone.dto.PhoneSignInDtos.SendCodeResponse;
import com.schoolmanagement.iam.phone.dto.PhoneSignInDtos.VerifyCodeResponse;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.messaging.MobileNumber;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.security.StudentAccountStanding;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Signing in with a mobile number and a six-digit code: parents and students
 * only, never staff (owner decision 2026-10-30).
 *
 * <ol>
 *   <li>{@link #send}: a code for the number. The answer is the same whether
 *       or not the number has a login, and a row is written either way, so
 *       neither the words nor the limits tell anyone whose number is on file.</li>
 *   <li>{@link #verify}: the code. Right, and the number has one login: signed
 *       in. Several (two schools, or two parents sharing a phone): the list,
 *       and a short-lived token to choose with.</li>
 *   <li>{@link #choose}: that choice.</li>
 * </ol>
 *
 * <p>A code works for five minutes, once; only the newest code for a number
 * works; five wrong tries use it up. A number gets three codes in fifteen
 * minutes and ten in a day. Every check after the code -- the account
 * active, the school active, a student still at school -- is the same as a
 * password sign-in's, in {@link AuthService#completeSignIn}.
 */
@Service
public class PhoneSignInService {

    private static final Logger log = LoggerFactory.getLogger(PhoneSignInService.class);

    /** Roles that may sign in by phone. A login holding any other role (a teacher who is also a parent) may not. */
    static final Set<String> PORTAL_ROLES = Set.of("PARENT", "STUDENT");

    static final String SENT = "If this number has a parent or student login, a code is on its way.";
    static final String WRONG = "That code is wrong or has expired. Ask for a new one.";
    static final String NO_LOGIN = "No parent or student login uses this number. Please ask the school office.";
    static final String CHOICE_EXPIRED = "That took too long. Please ask for a new code.";

    private static final SecureRandom RANDOM = new SecureRandom();

    private final PhoneSignInCodeRepository codes;
    private final UserRepository users;
    private final SchoolRepository schools;
    private final StudentAccountStanding studentAccountStanding;
    private final PasswordEncoder passwordEncoder;
    private final AuthService authService;
    private final PhoneCodeSender sender;
    private final PhoneSignInProperties properties;

    public PhoneSignInService(PhoneSignInCodeRepository codes, UserRepository users, SchoolRepository schools,
                              StudentAccountStanding studentAccountStanding, PasswordEncoder passwordEncoder,
                              AuthService authService, PhoneCodeSender sender, PhoneSignInProperties properties) {
        this.codes = codes;
        this.users = users;
        this.schools = schools;
        this.studentAccountStanding = studentAccountStanding;
        this.passwordEncoder = passwordEncoder;
        this.authService = authService;
        this.sender = sender;
        this.properties = properties;
    }

    @Transactional
    public SendCodeResponse send(String typed, String ipAddress) {
        String to = mobile(typed);
        String key = key(to);
        Instant now = Instant.now();
        codes.deleteOlderThan(now.minus(Duration.ofDays(2)));

        if (codes.countByPhoneKeyAndCreatedAtAfter(key, now.minus(Duration.ofMinutes(15))) >= properties.per15Minutes()) {
            throw new TooManyRequestsException("Too many codes for this number. Please wait 15 minutes and try again.");
        }
        if (codes.countByPhoneKeyAndCreatedAtAfter(key, now.minus(Duration.ofDays(1))) >= properties.perDay()) {
            throw new TooManyRequestsException("Too many codes for this number today. Please try again tomorrow.");
        }

        codes.retireAll(key, now);
        String code = "%06d".formatted(RANDOM.nextInt(1_000_000));
        codes.save(new PhoneSignInCode(key, passwordEncoder.encode(code), now.plus(properties.codeTtl()), ipAddress));

        boolean hasLogin = !loginsFor(key).isEmpty();
        if (hasLogin) {
            sender.send(to, code);
        }
        log.info("Phone sign-in code {} for {}", hasLogin ? "sent" : "not sent (no login)", MobileNumber.mask(to));
        return new SendCodeResponse(SENT, sender.testMode() ? code : null);
    }

    /** No rollback on a wrong code: the attempt it counted must be kept, or the limit never bites. */
    @Transactional(noRollbackFor = AuthenticationFailedException.class)
    public VerifyCodeResponse verify(String typed, String code, String ipAddress, String userAgent) {
        String key = key(mobile(typed));
        Instant now = Instant.now();
        PhoneSignInCode sent = codes.findFirstByPhoneKeyOrderByCreatedAtDescIdDesc(key)
                .filter(c -> c.isLive(now))
                .orElseThrow(() -> new AuthenticationFailedException(WRONG));

        if (!passwordEncoder.matches(code, sent.getCodeHash())) {
            sent.recordWrongAttempt(properties.maxAttempts(), now);
            codes.save(sent);
            throw new AuthenticationFailedException(WRONG);
        }
        sent.use(now);

        List<User> logins = loginsFor(key);
        if (logins.isEmpty()) {
            codes.save(sent);
            throw new AuthenticationFailedException(NO_LOGIN);
        }
        if (logins.size() == 1) {
            codes.save(sent);
            return VerifyCodeResponse.signedIn(authService.completeSignIn(logins.getFirst(), ipAddress, userAgent));
        }

        String token = token();
        sent.allowChoice(sha256(token), now.plus(properties.codeTtl()));
        codes.save(sent);
        return VerifyCodeResponse.choose(token, logins.stream().map(this::choice).toList());
    }

    @Transactional(noRollbackFor = AuthenticationFailedException.class)
    public LoginResponse choose(String token, UUID accountId, String ipAddress, String userAgent) {
        Instant now = Instant.now();
        PhoneSignInCode sent = codes.findByChoiceHash(sha256(token))
                .filter(c -> c.choiceIsLive(now))
                .orElseThrow(() -> new AuthenticationFailedException(CHOICE_EXPIRED));
        // Only a login this number belongs to, and may still sign in with.
        User user = loginsFor(sent.getPhoneKey()).stream()
                .filter(u -> u.getUuid().equals(accountId))
                .findFirst()
                .orElseThrow(() -> new AuthenticationFailedException(CHOICE_EXPIRED));
        sent.useChoice(now);
        codes.save(sent);
        return authService.completeSignIn(user, ipAddress, userAgent);
    }

    // =====================================================================

    /**
     * The logins this number may sign in to: a parent's or a student's only,
     * active, in an active school, and -- a student -- still at school.
     */
    List<User> loginsFor(String key) {
        return users.findAllBySignInPhoneKey(key).stream()
                .filter(u -> !u.isPlatformUser())
                .filter(u -> !u.roleCodes().isEmpty() && PORTAL_ROLES.containsAll(u.roleCodes()))
                .filter(u -> u.getStatus().permitsLogin())
                .filter(u -> schools.findById(u.getSchoolId()).map(s -> s.permitsLogin() && !s.isDemo()).orElse(false))
                .filter(studentAccountStanding::permitsInOwnTransaction)
                .toList();
    }

    private AccountChoice choice(User user) {
        String school = schools.findById(user.getSchoolId()).map(School::getName).orElse("");
        return new AccountChoice(user.getUuid(), school, user.fullName(),
                user.roleCodes().contains("STUDENT") ? "Student" : "Parent");
    }

    /** An Indian mobile, or one written with its own country code, as E.164. */
    private static String mobile(String typed) {
        return MobileNumber.toE164(typed)
                .orElseThrow(() -> new BusinessRuleException("Enter a 10-digit mobile number."));
    }

    /** The last ten digits, as V38 keys users.sign_in_phone. */
    static String key(String e164) {
        String digits = e164.replaceAll("\\D", "");
        return digits.length() <= 10 ? digits : digits.substring(digits.length() - 10);
    }

    private static String token() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
