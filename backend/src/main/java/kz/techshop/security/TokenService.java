package kz.techshop.security;

import kz.techshop.domain.AuthToken;
import kz.techshop.domain.User;
import kz.techshop.repository.AuthTokenRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;

/** Issues and checks opaque Bearer tokens. The database stores only SHA-256 hashes of them. */
@Service
public class TokenService {
    private final SecureRandom random = new SecureRandom();
    private final AuthTokenRepository tokens;
    private final Clock clock;
    private final Duration lifetime;

    public TokenService(AuthTokenRepository tokens, Clock clock, @Value("${techshop.token-days:30}") int days) {
        this.tokens = tokens;
        this.clock = clock;
        this.lifetime = Duration.ofDays(days);
    }

    @Transactional
    public String issue(User user) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        AuthToken token = new AuthToken();
        token.setTokenHash(hash(raw));
        token.setUser(user);
        token.setCreatedAt(clock.instant());
        token.setExpiresAt(clock.instant().plus(lifetime));
        tokens.save(token);
        return raw;
    }

    @Transactional(readOnly = true)
    public Optional<AuthUser> resolve(String raw) {
        Instant now = clock.instant();
        return tokens.findById(hash(raw))
                .filter(token -> token.getExpiresAt().isAfter(now))
                .map(token -> AuthUser.of(token.getUser()));
    }

    @Transactional
    public void revoke(String raw) {
        tokens.deleteById(hash(raw));
    }

    static String hash(String raw) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
