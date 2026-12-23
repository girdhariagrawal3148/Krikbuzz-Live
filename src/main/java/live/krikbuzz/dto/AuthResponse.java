package live.krikbuzz.dto;

public record AuthResponse(String token, User user) {
    public record User(String id, String name, String email, String role) {}
}
