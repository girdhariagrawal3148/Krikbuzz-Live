package live.krikbuzz.controller;

import java.util.List;
import live.krikbuzz.dto.LeaderboardEntry;
import live.krikbuzz.dto.PredictionRequest;
import live.krikbuzz.model.Prediction;
import live.krikbuzz.service.AuthService;
import live.krikbuzz.service.PredictionService;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/matches/demo")
public class PredictionController {
    private final PredictionService predictions;
    private final AuthService auth;

    public PredictionController(PredictionService predictions, AuthService auth) {
        this.predictions = predictions;
        this.auth = auth;
    }

    @PostMapping("/predictions")
    public Prediction predict(@RequestHeader(value = "Authorization", required = false) String header,
                              @RequestBody PredictionRequest request) {
        return predictions.predict(auth.require(header), request);
    }

    @GetMapping("/predictions")
    public List<Prediction> mine(@RequestHeader(value = "Authorization", required = false) String header) {
        return predictions.mine(auth.require(header));
    }

    @GetMapping("/leaderboard")
    public List<LeaderboardEntry> leaderboard() {
        return predictions.leaderboard();
    }
}
