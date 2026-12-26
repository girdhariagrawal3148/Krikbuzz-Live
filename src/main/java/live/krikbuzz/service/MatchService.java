package live.krikbuzz.service;

import jakarta.annotation.PostConstruct;
import java.util.List;
import java.util.Map;
import live.krikbuzz.domain.Cricket;
import live.krikbuzz.dto.MatchSnapshot;
import live.krikbuzz.exception.ApiException;
import live.krikbuzz.model.Ball;
import live.krikbuzz.model.Recap;
import live.krikbuzz.model.Score;
import live.krikbuzz.repository.BallRepository;
import live.krikbuzz.repository.RecapRepository;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Limit;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Service
public class MatchService {
    private static final int INTERVAL_MS = 2500;
    private final BallRepository balls;
    private final RecapRepository recaps;
    private final IntelligenceService ai;
    private final PredictionService predictions;
    private final ChatService chat;
    private final MatchFeed feed;

    public MatchService(BallRepository balls, RecapRepository recaps, IntelligenceService ai,
                        PredictionService predictions, ChatService chat, MatchFeed feed) {
        this.balls = balls;
        this.recaps = recaps;
        this.ai = ai;
        this.predictions = predictions;
        this.chat = chat;
        this.feed = feed;
    }

    @PostConstruct
    void start() {
        Ball latest = balls.findFirstByOrderBySeqDesc().orElseGet(this::seedMatch);
        feed.setLatest(latest);
        // Recover from a crash between persisting the last ball and settling its over.
        predictions.settle(latest);
        balls.findFirstByScoreFinishedTrueOrderBySeqDesc()
            .filter(end -> !recaps.existsById(end.seq()))
            .ifPresent(this::recap);
    }

    private Ball seedMatch() {
        chat.seedWelcomeMessages();
        int[] opening = {1,0,4,2,0,1, 0,1,1,4,-2,0,2, 4,1,0,6,1,0, 1,1,2,-1,0,4,
            0,4,1,0,1,2, 1,0,6,1,0,1, 4,0,-3,2,1,1,0, 1,4,1,0,2,0, 1,4,0};
        long time = System.currentTimeMillis() - opening.length * INTERVAL_MS;
        Ball latest = null;
        for (int outcome : opening) {
            latest = balls.insert(Cricket.play(latest, outcome, time));
            time += INTERVAL_MS;
        }
        return latest;
    }

    @Scheduled(fixedRate = INTERVAL_MS, initialDelay = 1800)
    public Ball tick() {
        synchronized (feed) {
            Ball before = feed.latest();
            int outcome = Cricket.draw(!before.score().finished() && before.score().freeHit());
            Ball candidate = Cricket.play(before, outcome, System.currentTimeMillis());
            Ball ball;
            try {
                ball = balls.insert(candidate);
            } catch (DuplicateKeyException collision) {
                // During a rolling deploy the outgoing server may already have committed this sequence.
                // Replay its actual deliveries before resuming, without generating commentary twice.
                var missed = balls.findForReplay(before.seq(),Long.MAX_VALUE,Limit.of(64));
                if (missed.isEmpty()) throw collision;
                for (Ball stored : missed) {
                    if (stored.seq()!=feed.latest().seq()+1) throw collision;
                    publishDelivery(feed.latest(), stored, false);
                }
                return feed.latest();
            }
            publishDelivery(before, ball, true);
            return ball;
        }
    }

    private void publishDelivery(Ball before, Ball ball, boolean createdHere) {
        feed.setLatest(ball);
        feed.publish(ball);
        if (createdHere) {
            ai.comment(ball, line -> updateLine(ball, line));
            if (ball.score().finished()) recap(ball);
        }
        if (predictions.settle(ball) || before.round() != ball.round()) {
            feed.publish(Map.of("type", "leaderboard", "leaderboard", predictions.leaderboard()));
        }
    }

    private void recap(Ball ball) {
        Score score = ball.score();
        ai.recap(score, lines -> {
            String result = score.runs() + "/" + score.wickets() + " (" + score.overs() + " ov)";
            Recap recap = new Recap(ball.seq(), "recap", ball.round(), ball.innings(),
                                    score.team(), result, lines);
            feed.publish(recaps.save(recap));
        });
    }

    private void updateLine(Ball ball, String line) {
        if (line.equals(ball.commentary())) return;
        balls.updateCommentary(ball.seq(), line);
        feed.publish(Map.of("type", "commentary", "seq", ball.seq(), "commentary", line));
    }

    public List<Recap> recaps() {
        return recaps.findTop2ByOrderBySeqDesc();
    }

    public List<Ball> since(long since) {
        if (since < 0) throw new ApiException(400, "Use a non-negative sequence number.");
        return balls.findForReplay(since, feed.latest().seq(), Limit.unlimited());
    }

    public List<Ball> page(long since, long through, int limit) {
        return balls.findForReplay(since, through, Limit.of(limit));
    }

    public List<Ball> recent(int count) {
        long seq = feed.latest().seq();
        return page(Math.max(0, seq - count), seq, count);
    }

    public MatchSnapshot snapshot() {
        Ball ball = feed.latest();
        List<Ball> recent = page(Math.max(0, ball.seq() - 36), ball.seq(), 36);
        return new MatchSnapshot("demo", "India vs Australia", "live", "Wankhede Stadium, Mumbai",
            recent, ball.next(), ball.seq(), ball.innings(), ball.over(), ball.score());
    }

    public String ask(String question, String previous) {
        Ball snapshot = feed.latest();
        String context = previous == null || previous.length()>1200 ? "" : previous;
        return ai.answer(snapshot, InputValidation.clean(question, 500), context,
            () -> balls.deliveries(snapshot.round(),snapshot.seq()));
    }
}
