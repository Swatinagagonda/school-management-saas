package com.schoolmanagement.security.jwt;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Issues and verifies access tokens, and generates refresh tokens.
 *
 * <p><strong>The token is the tenant boundary.</strong> The {@code sid}
 * (school id) claim is the single source of truth for which tenant a request
 * belongs to. It is signed, so a client cannot alter it, and it is read only
 * after the signature has been verified. Nothing downstream may take a school
 * id from a header, a query parameter or a request body.
 */
@Service
public class JwtService {

    private static final Logger log = LoggerFactory.getLogger(JwtService.class);

    static final String CLAIM_USER_ID = "uid";
    static final String CLAIM_SCHOOL_ID = "sid";
    static final String CLAIM_ROLES = "roles";

    private final JwtProperties properties;
    private final SecretKey signingKey;
    private final SecureRandom secureRandom = new SecureRandom();

    public JwtService(JwtProperties properties) {
        this.properties = properties;

        byte[] keyBytes = decodeSecret(properties.secret());
        properties.validateSecretStrength(keyBytes);
        this.signingKey = Keys.hmacShaKeyFor(keyBytes);

        // Length only -- never the value, and never a hash of it.
        log.info("JWT signing key loaded ({} bits), access token TTL {}, refresh token TTL {}",
                keyBytes.length * 8, properties.accessTokenTtl(), properties.refreshTokenTtl());
    }

    /**
     * Accepts either a Base64 secret or raw text.
     *
     * <p>A generated secret is Base64; a hand-written one may not be. Falling
     * back to raw bytes avoids a confusing failure when someone types a
     * passphrase, while the length check still rejects anything too weak.
     */
    private static byte[] decodeSecret(String secret) {
        try {
            return Base64.getDecoder().decode(secret);
        } catch (IllegalArgumentException notBase64) {
            return secret.getBytes(StandardCharsets.UTF_8);
        }
    }

    // ---------------------------------------------------------------------
    // Access tokens
    // ---------------------------------------------------------------------

    /**
     * Issues a signed access token.
     *
     * <p>Roles are included because they are small and stable. <strong>
     * Permissions are deliberately not.</strong> They would bloat every
     * request, and a permission revoked by an administrator would keep working
     * until the token expired. Permissions are loaded per request instead.
     */
    public String issueAccessToken(Long userId, UUID userUuid, Long schoolId, Set<String> roles) {
        Instant now = Instant.now();
        Instant expiry = now.plus(properties.accessTokenTtl());

        var builder = Jwts.builder()
                .subject(userUuid.toString())
                .claim(CLAIM_USER_ID, userId)
                .claim(CLAIM_ROLES, List.copyOf(roles))
                .issuer(properties.issuer())
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiry))
                .id(UUID.randomUUID().toString());

        // Omitted entirely for platform operators, who belong to no tenant.
        // An explicit null claim would be ambiguous.
        if (schoolId != null) {
            builder.claim(CLAIM_SCHOOL_ID, schoolId);
        }

        return builder.signWith(signingKey).compact();
    }

    /**
     * Verifies signature and expiry, then returns the claims.
     *
     * @throws JwtException if the token is invalid, tampered with, or expired
     */
    public Claims parseAndVerify(String token) {
        return Jwts.parser()
                .verifyWith(signingKey)
                .requireIssuer(properties.issuer())
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    /**
     * Verifies a token, returning empty instead of throwing.
     *
     * <p>Used by the authentication filter, where an invalid token is a
     * routine event (an expired tab, a stale client) and not exceptional.
     */
    public java.util.Optional<Claims> tryParse(String token) {
        try {
            return java.util.Optional.of(parseAndVerify(token));
        } catch (ExpiredJwtException expired) {
            log.debug("Rejected expired access token");
            return java.util.Optional.empty();
        } catch (JwtException | IllegalArgumentException invalid) {
            // Logged without the token: it is a credential.
            log.debug("Rejected invalid access token: {}", invalid.getClass().getSimpleName());
            return java.util.Optional.empty();
        }
    }

    // ---------------------------------------------------------------------
    // Refresh tokens
    // ---------------------------------------------------------------------

    /**
     * Generates a 256-bit opaque refresh token.
     *
     * <p>Not a JWT: the entire point of a refresh token is that it can be
     * revoked, which requires server-side state. A random value looked up in
     * the database gives exactly that.
     */
    public String generateRefreshToken() {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /**
     * Hashes a refresh token for storage and lookup.
     *
     * <p>Plain SHA-256 rather than BCrypt, deliberately. The input is 256 bits
     * of CSPRNG output, so it is not brute-forceable and needs no key
     * stretching -- and unlike BCrypt, SHA-256 is deterministic, which is what
     * allows an indexed lookup by hash.
     */
    public String hashRefreshToken(String rawToken) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is required but unavailable", e);
        }
    }

    public Instant refreshTokenExpiry() {
        return Instant.now().plus(properties.refreshTokenTtl());
    }

    public long accessTokenTtlSeconds() {
        return properties.accessTokenTtl().toSeconds();
    }

    public JwtProperties properties() {
        return properties;
    }
}
