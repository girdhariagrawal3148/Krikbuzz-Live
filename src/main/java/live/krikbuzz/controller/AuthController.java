package live.krikbuzz.controller;

import java.util.Map;
import live.krikbuzz.dto.AuthResponse;
import live.krikbuzz.dto.LoginRequest;
import live.krikbuzz.dto.SignupRequest;
import live.krikbuzz.service.AuthService;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AuthService auth;

    public AuthController(AuthService auth) {
        this.auth = auth;
    }

    @PostMapping("/signup")
    public AuthResponse signup(@RequestBody SignupRequest request) {
        return auth.signup(request);
    }

    @PostMapping("/login")
    public AuthResponse login(@RequestBody LoginRequest request) {
        return auth.login(request);
    }

    @PostMapping("/logout")
    public Map<String, Boolean> logout(@RequestHeader(value = "Authorization", required = false) String header) {
        auth.logout(header);
        return Map.of("ok", true);
    }
}
