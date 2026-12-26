package live.krikbuzz.controller;

import java.util.List;
import java.util.Map;
import live.krikbuzz.dto.MatchSnapshot;
import live.krikbuzz.dto.QuestionRequest;
import live.krikbuzz.model.Ball;
import live.krikbuzz.model.Recap;
import live.krikbuzz.service.AuthService;
import live.krikbuzz.service.MatchService;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/matches")
public class MatchController {
    private final MatchService matches;
    private final AuthService auth;

    public MatchController(MatchService matches, AuthService auth) {
        this.matches = matches;
        this.auth = auth;
    }

    @GetMapping
    public List<MatchSnapshot> matches() {
        return List.of(matches.snapshot());
    }

    @GetMapping("/demo/balls")
    public Map<String, List<Ball>> balls(@RequestParam(defaultValue = "0") long since) {
        return Map.of("balls", matches.since(since));
    }

    @GetMapping("/demo/recaps")
    public List<Recap> recaps() {
        return matches.recaps();
    }

    @PostMapping("/demo/ask")
    public Map<String, String> ask(@RequestBody QuestionRequest request) {
        return Map.of("answer", matches.ask(request.question(),request.previous()));
    }

    @PostMapping("/demo/simulate")
    public Ball simulate(@RequestHeader(value = "Authorization", required = false) String header) {
        auth.requireAdmin(header);
        return matches.tick();
    }
}
