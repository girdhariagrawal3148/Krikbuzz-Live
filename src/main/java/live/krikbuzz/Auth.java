package live.krikbuzz;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.Instant;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.bind.annotation.*;

class Problem extends RuntimeException {
    final int status;
    Problem(int status, String message) { super(message); this.status = status; }
}

@RestControllerAdvice
class Errors {
    @ExceptionHandler(Problem.class)
    ResponseEntity<?> problem(Problem ex) {
        return ResponseEntity.status(ex.status).body(Map.of("error", ex.getMessage()));
    }
}

@RestController
@RequestMapping("/api")
class Auth {
    @Document("users")
    record Account(@Id String id, @Indexed(unique=true) String email, String name, String hash, String role) {}
    @Document("sessions")
    record Session(@Id String id, String account, @Indexed(expireAfter="0s") Instant expires) {}
    record Credentials(String email, String password, String name) {}
    private final MongoTemplate db;
    private final SecureRandom rng = new SecureRandom();
    private final BCryptPasswordEncoder passwords = new BCryptPasswordEncoder(11);
    private final String dummy = passwords.encode(UUID.randomUUID().toString());

    Auth(MongoTemplate db, @Value("${ADMIN_EMAIL:}") String email, @Value("${ADMIN_PASSWORD:}") String password) {
        this.db = db;
        if (!password.isBlank() || !email.isBlank()) {
            checkPassword(password);
            String normalized = normalize(email);
            Account existing = db.findOne(query(where("email").is(normalized)), Account.class);
            if (existing == null) create(normalized, "Match admin", password, "admin");
            else if (!existing.role.equals("admin")) throw new IllegalStateException("Admin email already belongs to a fan");
        }
    }

    @GetMapping("/health") Map<String,String> health() { return Map.of("status","ok"); }

    static String normalize(String value) {
        String email = value == null ? "" : value.strip().toLowerCase(Locale.ROOT);
        if (email.length() > 254 || !email.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+"))
            throw new Problem(400,"Enter a valid email address.");
        return email;
    }
    static String clean(String value, int max) {
        if (value == null || value.isBlank() || value.length() > max || value.matches("(?s).*\\p{Cc}.*"))
            throw new Problem(400,"Enter between 1 and " + max + " characters on one line.");
        return value.strip();
    }
    static void checkPassword(String value) {
        if (value == null || value.isBlank() || value.length() < 8 || value.getBytes(StandardCharsets.UTF_8).length > 72)
            throw new Problem(400,"Use at least 8 characters and at most 72 bytes for your password.");
    }
    Account create(String email, String name, String password, String role) {
        try {
            return db.insert(new Account(UUID.randomUUID().toString(), email, name, passwords.encode(password), role));
        } catch (DuplicateKeyException ex) { throw new Problem(409,"This email is registered. Try signing in."); }
    }
    @PostMapping("/auth/signup") Map<String,Object> signup(@RequestBody Credentials input) {
        checkPassword(input.password);
        return issue(create(normalize(input.email),clean(input.name,40),input.password,"fan"));
    }
    @PostMapping("/auth/login") Map<String,Object> login(@RequestBody Credentials input) {
        Account user = db.findOne(query(where("email").is(normalize(input.email))), Account.class);
        if (input.password == null || input.password.getBytes(StandardCharsets.UTF_8).length > 72 ||
            !passwords.matches(input.password, user == null ? dummy : user.hash) || user == null)
            throw new Problem(401,"Email or password is incorrect.");
        return issue(user);
    }

    String digest(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) { throw new IllegalStateException(ex); }
    }
    Map<String,Object> issue(Account a) {
        byte[] bytes = new byte[32];
        rng.nextBytes(bytes);
        String token = HexFormat.of().formatHex(bytes);
        db.insert(new Session(digest(token), a.id, Instant.now().plusSeconds(604800)));
        return Map.of("token",token,"user",Map.of("id",a.id,"name",a.name,"email",a.email,"role",a.role));
    }
    Account require(String header) {
        if (header != null && header.startsWith("Bearer ")) {
            Session s = db.findById(digest(header.substring(7)),Session.class);
            if (s != null && s.expires.isAfter(Instant.now())) {
                Account user = db.findById(s.account,Account.class);
                if (user != null) return user;
            }
        }
        throw new Problem(401,"Sign in to continue.");
    }
    @PostMapping("/auth/logout") Map<String,Boolean> logout(@RequestHeader(value="Authorization",required=false) String header) {
        require(header);
        db.remove(query(where("_id").is(digest(header.substring(7)))),Session.class);
        return Map.of("ok",true);
    }
}
