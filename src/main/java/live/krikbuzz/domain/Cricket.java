package live.krikbuzz.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import live.krikbuzz.model.*;
import org.springframework.lang.NonNull;
import org.springframework.lang.Nullable;

public final class Cricket {
    private Cricket() {}

    static final List<String> INDIA = List.of("Rohit Sharma", "Shubman Gill", "Virat Kohli",
        "Suryakumar Yadav", "Rishabh Pant", "Hardik Pandya", "Ravindra Jadeja",
        "Axar Patel", "Kuldeep Yadav", "Jasprit Bumrah", "Arshdeep Singh");
    static final List<String> AUSTRALIA = List.of("Travis Head", "Mitchell Marsh", "Glenn Maxwell",
        "Josh Inglis", "Marcus Stoinis", "Tim David", "Matthew Wade",
        "Pat Cummins", "Mitchell Starc", "Adam Zampa", "Josh Hazlewood");
    public static final List<String> BUCKETS = List.of("0-5", "6-10", "11+");
    private static final int[] OUTCOMES = {0,0,0,0,0,0,1,1,1,1,1,1,1,1,1,1,2,2,2,3,4,4,4,6,6,-1,-2,-3};
    // -1 wicket, -2 wide, -3 no-ball. Illegal deliveries add one extra.
    public static int draw(boolean freeHit) {
        int n = OUTCOMES[ThreadLocalRandom.current().nextInt(OUTCOMES.length)];
        return freeHit && n == -1 ? 0 : n;
    }
    static String overs(int balls) { return balls / 6 + "." + balls % 6; }
    public static int points(String bucket, int runs) {
        int actual = runs <= 5 ? 0 : runs <= 10 ? 1 : 2;
        return switch (Math.abs(BUCKETS.indexOf(bucket) - actual)) {
            case 0 -> 10;
            case 1 -> 3;
            default -> 0;
        };
    }

    private static Score openingScore(int innings) {
        List<String> lineup = innings == 1 ? INDIA : AUSTRALIA;
        List<Batter> batters = lineup.stream()
            .map(name -> new Batter(name, 0, 0, 0, 0, false))
            .toList();
        return new Score(innings == 1 ? "India" : "Australia", 0, 0, 0, "0.0", 0,
                         0, 0, 1, batters, List.of(), false, false);
    }

    @NonNull
    public static Ball play(@Nullable Ball prev, int result, long now) {
        int innings = 1;
        int round = 1;
        Score first = null;
        Score s;
        if (prev == null) {
            s = openingScore(innings);
        } else if (prev.score().finished()) {
            innings = 3 - prev.innings();
            round = prev.round() + (innings == 1 ? 1 : 0);
            first = innings == 2 ? prev.score() : null;
            s = openingScore(innings);
        } else {
            innings = prev.innings();
            round = prev.round();
            first = prev.first();
            s = prev.score();
        }
        long seq = prev == null ? 1 : prev.seq() + 1;
        List<String> field = innings == 1 ? AUSTRALIA : INDIA;
        int balls = s.legalBalls();
        int over = 1 + balls / 6;
        int on = s.striker(), off = s.partner();
        int bowling = (over - 1) % 5;
        // Stoinis bowls Australia's fifth spell instead of the keeper.
        int bowlerIndex = innings == 1 && bowling == 4 ? 4 : 10 - bowling;
        String batter = s.batters().get(on).name(), bowler = field.get(bowlerIndex);
        boolean legal = result >= -1, wicket = result == -1;
        int runs = legal ? Math.max(0, result) : 1;
        String outcome = switch (result) {
            case -1 -> "W";
            case -2 -> "Wd";
            case -3 -> "Nb";
            default -> Integer.toString(runs);
        };
        String label = (over - 1) + "." + (balls % 6 + 1);
        int total = s.runs() + runs;
        int extras = s.extras() + (legal ? 0 : 1);
        int wickets = s.wickets() + (wicket ? 1 : 0);
        int overRuns = runs;
        if (prev != null && !prev.score().finished() && prev.over() == over) {
            overRuns += prev.overRuns();
        }
        if (legal) balls++;
        boolean end = balls == 120 || wickets == 10 || first != null && total > first.runs();
        List<Batter> batters = new ArrayList<>(s.batters());
        Batter b = batters.get(on);
        batters.set(on, new Batter(batter, b.runs() + (legal ? runs : 0), b.balls() + (legal ? 1 : 0),
            b.fours() + (result == 4 ? 1 : 0), b.sixes() + (result == 6 ? 1 : 0), wicket));
        List<Bowler> bowlers = new ArrayList<>(s.bowlers());
        if (bowling == bowlers.size()) bowlers.add(new Bowler(bowler,0,0,0));
        Bowler p = bowlers.get(bowling);
        bowlers.set(bowling, new Bowler(bowler, p.balls() + (legal ? 1 : 0), p.runs() + runs,
            p.wickets() + (wicket ? 1 : 0)));
        if (wicket && !end) on = wickets + 1;
        if ((legal && runs % 2 == 1) != (legal && balls % 6 == 0)) {
            int swap = on; on = off; off = swap;
        }
        boolean freeHit = result == -3 || !legal && s.freeHit();
        Score score = new Score(s.team(), total, wickets, balls,
            overs(balls), balls == 0 ? 0 : Math.round(total * 600.0 / balls) / 100.0, extras,
            on, off, batters, bowlers, freeHit, end);
        PredictionWindow next = end || over == 20
            ? new PredictionWindow(round + (innings == 2 ? 1 : 0), 3 - innings, 1)
            : new PredictionWindow(round, innings, over + 1);
        // Immediately after the sixth legal ball the next over still accepts picks.
        return new Ball("demo-" + seq, seq, "ball", "demo", round, innings, over, label, batter,
            bowler, outcome, runs, legal, wicket, overRuns, score, first, next,
            end && result == -3 ? "No-ball! One extra." : Commentary.lines(batter, bowler, outcome).get(0), now);
    }
}
