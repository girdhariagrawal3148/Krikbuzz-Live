package live.krikbuzz.service;

import static live.krikbuzz.service.InputValidation.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import live.krikbuzz.dto.AuthResponse;
import live.krikbuzz.dto.LoginRequest;
import live.krikbuzz.dto.SignupRequest;
import live.krikbuzz.exception.ApiException;
import live.krikbuzz.model.Account;
import live.krikbuzz.model.Session;
import live.krikbuzz.repository.AccountRepository;
import live.krikbuzz.repository.SessionRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.lang.NonNull;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthService {
    private final AccountRepository accounts;
    private final SessionRepository sessions;
    private final SecureRandom random = new SecureRandom();
    private final BCryptPasswordEncoder passwords = new BCryptPasswordEncoder(11);
    private final String dummy = passwords.encode(UUID.randomUUID().toString());

    public AuthService(AccountRepository accounts, SessionRepository sessions,
                       @Value("${ADMIN_EMAIL:}") String adminEmail,
                       @Value("${ADMIN_PASSWORD:}") String adminPassword) {
        this.accounts = accounts;
        this.sessions = sessions;
        if (!adminPassword.isBlank() || !adminEmail.isBlank()) {
            provisionAdmin(adminEmail, adminPassword);
        }
    }

    private void provisionAdmin(String email, String password) {
        checkPassword(password);
        String normalized = normalize(email);
        Account existing = accounts.findByEmail(normalized).orElse(null);
        if (existing == null) {
            create(normalized, "Match admin", password, "admin");
        } else if (!existing.role().equals("admin")) {
            throw new IllegalStateException("Admin email already belongs to a fan");
        }
    }

    public AuthResponse signup(SignupRequest input) {
        checkPassword(input.password());
        Account fan = create(normalize(input.email()), clean(input.name(), 40), input.password(), "fan");
        return issue(fan);
    }

    public AuthResponse login(LoginRequest input) {
        Account user = accounts.findByEmail(normalize(input.email())).orElse(null);
        String password = input.password();
        if (password == null || password.getBytes(StandardCharsets.UTF_8).length > 72 ||
                !passwords.matches(password, user == null ? dummy : user.hash()) || user == null) {
            throw new ApiException(401, "Email or password is incorrect.");
        }
        return issue(user);
    }

    public void logout(String authorization) {
        String id = sessionId(authorization);
        authenticatedAccount(id);
        sessions.deleteById(id);
    }

    public Account require(String authorization) {
        return authenticatedAccount(sessionId(authorization));
    }

    public void requireAdmin(String authorization) {
        if (!require(authorization).role().equals("admin")) {
            throw new ApiException(403, "Admin access required.");
        }
    }

    private Account authenticatedAccount(@NonNull String id) {
        return sessions.findById(id)
            .filter(session -> session.expires().isAfter(Instant.now()))
            .flatMap(session -> {
                String accountId = session.account();
                return accountId == null ? Optional.<Account>empty() : accounts.findById(accountId);
            })
            .orElseThrow(() -> new ApiException(401, "Sign in to continue."));
    }

    @NonNull
    private String sessionId(String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            throw new ApiException(401, "Sign in to continue.");
        }
        return digest(authorization.substring(7));
    }

    private Account create(String email, String name, String password, String role) {
        try {
            return accounts.insert(new Account(UUID.randomUUID().toString(), email, name,
                                               passwords.encode(password), role));
        } catch (DuplicateKeyException ex) {
            throw new ApiException(409, "This email is registered. Try signing in.");
        }
    }

    private AuthResponse issue(Account account) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = HexFormat.of().formatHex(bytes);
        sessions.insert(new Session(digest(token), account.id(), Instant.now().plus(7, ChronoUnit.DAYS)));
        return new AuthResponse(token, new AuthResponse.User(
            account.id(), account.name(), account.email(), account.role()));
    }

    @NonNull
    private String digest(String token) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return Objects.requireNonNull(HexFormat.of().formatHex(hash));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
