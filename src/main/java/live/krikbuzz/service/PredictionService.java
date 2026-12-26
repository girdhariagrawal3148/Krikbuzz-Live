package live.krikbuzz.service;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import live.krikbuzz.domain.Cricket;
import live.krikbuzz.dto.LeaderboardEntry;
import live.krikbuzz.dto.PredictionRequest;
import live.krikbuzz.exception.ApiException;
import live.krikbuzz.model.Account;
import live.krikbuzz.model.Ball;
import live.krikbuzz.model.Prediction;
import live.krikbuzz.model.PredictionWindow;
import live.krikbuzz.repository.PredictionRepository;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

@Service
public class PredictionService {
    private final PredictionRepository predictions;
    private final MatchFeed feed;

    public PredictionService(PredictionRepository predictions, MatchFeed feed) {
        this.predictions = predictions;
        this.feed = feed;
    }

    public Prediction predict(Account user, PredictionRequest request) {
        if (request.bucket() == null || !Cricket.BUCKETS.contains(request.bucket())) {
            throw new ApiException(400, "Choose 0-5, 6-10 or 11+.");
        }
        synchronized (feed) {
            PredictionWindow window = feed.latest().next();
            if (request.innings() != window.innings() || request.over() != window.over() ||
                    request.round() != null && request.round() != window.round()) {
                throw new ApiException(409, "Predictions are open for the next over only.");
            }
            try {
                return predictions.insert(new Prediction(null, window.round(), window.innings(),
                    window.over(), user.id(), user.name(), request.bucket(), null));
            } catch (DuplicateKeyException ex) {
                throw new ApiException(409, "You already predicted this over.");
            }
        }
    }

    boolean settle(Ball ball) {
        boolean overComplete = ball.legal() && ball.score().legalBalls() % 6 == 0;
        if (!ball.score().finished() && !overComplete) return false;

        for (String bucket : Cricket.BUCKETS) {
            predictions.awardPending(ball.round(), ball.innings(), ball.over(), bucket,
                                     Cricket.points(bucket, ball.overRuns()));
        }
        return true;
    }

    public List<Prediction> mine(Account user) {
        return predictions.findByUserIdAndRoundGreaterThanEqual(user.id(), feed.latest().round());
    }

    public List<LeaderboardEntry> leaderboard() {
        Map<String, LeaderboardEntry> rows = new HashMap<>();
        for (Prediction pick : predictions.findByRound(feed.latest().round())) {
            LeaderboardEntry old = rows.getOrDefault(pick.userId(),
                new LeaderboardEntry(pick.userId(), pick.name(), 0, 0));
            int points = pick.points() == null ? 0 : pick.points();
            rows.put(pick.userId(), new LeaderboardEntry(pick.userId(), pick.name(),
                old.points() + points, old.correct() + (points == 10 ? 1 : 0)));
        }
        return rows.values().stream()
            .sorted(Comparator.comparingInt((LeaderboardEntry entry) -> entry.points())
                .thenComparingInt(entry -> entry.correct()).reversed()
                .thenComparing(entry -> entry.name()).thenComparing(entry -> entry.userId()))
            .limit(100)
            .toList();
    }
}
