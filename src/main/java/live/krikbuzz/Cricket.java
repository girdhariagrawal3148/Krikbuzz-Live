package live.krikbuzz;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.index.CompoundIndex;

final class Cricket {
    static final List<String> INDIA = List.of("Rohit Sharma", "Shubman Gill", "Virat Kohli",
        "Suryakumar Yadav", "Rishabh Pant", "Hardik Pandya", "Ravindra Jadeja",
        "Axar Patel", "Kuldeep Yadav", "Jasprit Bumrah", "Arshdeep Singh");
    static final List<String> AUSTRALIA = List.of("Travis Head", "Mitchell Marsh", "Glenn Maxwell",
        "Josh Inglis", "Marcus Stoinis", "Tim David", "Matthew Wade",
        "Pat Cummins", "Mitchell Starc", "Adam Zampa", "Josh Hazlewood");
    static final List<String> BUCKETS = List.of("0-5", "6-10", "11+");
    static final int[] OUTCOMES = {0,0,0,0,0,0,1,1,1,1,1,1,1,1,1,1,2,2,2,3,4,4,4,6,6,-1,-2,-3};
    // -1 wicket, -2 wide, -3 no-ball. Illegal deliveries add one extra.
    static int draw(boolean freeHit) {
        int n = OUTCOMES[ThreadLocalRandom.current().nextInt(OUTCOMES.length)];
        return freeHit && n == -1 ? 0 : n;
    }
    static String overs(int balls) { return balls / 6 + "." + balls % 6; }
    static int points(String bucket, int runs) {
        int actual = runs <= 5 ? 0 : runs <= 10 ? 1 : 2;
        return switch (Math.abs(BUCKETS.indexOf(bucket) - actual)) {
            case 0 -> 10;
            case 1 -> 3;
            default -> 0;
        };
    }
    record Batter(String name, int runs, int balls, int fours, int sixes, boolean out) {}
    record Bowler(String name, int balls, int runs, int wickets) {}
    record Score(String team, int runs, int wickets, int legalBalls, String overs, double runRate,
                 int extras, int striker, int partner, List<Batter> batters, List<Bowler> bowlers,
                 boolean freeHit, boolean finished) {}
    record Window(int round, int innings, int over) {}

    @Document("balls")
    @CompoundIndex(def = "{'round':1,'innings':1,'over':1,'seq':1}")
    @CompoundIndex(def = "{'seq':1}", unique = true)
    record Ball(@Id String id, long seq, String type, String matchId, int round, int innings,
                int over, String label, String batter, String bowler, String outcome, int runs,
                boolean legal, boolean wicket, int overRuns, Score score, Score first,
                Window next, String commentary, long timestamp) {}

    static Ball play(Ball prev, int result, long now) {
        boolean fresh = prev == null || prev.score.finished;
        int innings = prev == null ? 1 : fresh ? 3 - prev.innings : prev.innings;
        int round = prev == null ? 1 : prev.round + (fresh && innings == 1 ? 1 : 0);
        long seq = prev == null ? 1 : prev.seq + 1;
        Score first = innings == 1 ? null : fresh ? prev.score : prev.first;
        Score s = fresh ? null : prev.score;
        List<String> lineup = innings == 1 ? INDIA : AUSTRALIA;
        List<String> field = innings == 1 ? AUSTRALIA : INDIA;
        int balls = fresh ? 0 : s.legalBalls;
        int over = 1 + balls / 6;
        int on = fresh ? 0 : s.striker, off = fresh ? 1 : s.partner;
        int bowling = (over - 1) % 5;
        // Stoinis bowls Australia's fifth spell instead of the keeper.
        int bowlerIndex = innings == 1 && bowling == 4 ? 4 : 10 - bowling;
        String batter = lineup.get(on), bowler = field.get(bowlerIndex);
        boolean legal = result >= -1, wicket = result == -1;
        int runs = legal ? Math.max(0, result) : 1;
        String outcome = switch (result) {
            case -1 -> "W";
            case -2 -> "Wd";
            case -3 -> "Nb";
            default -> Integer.toString(runs);
        };
        String label = (over - 1) + "." + (balls % 6 + 1);
        int total = (fresh ? 0 : s.runs) + runs;
        int extras = (fresh ? 0 : s.extras) + (legal ? 0 : 1);
        int wickets = (fresh ? 0 : s.wickets) + (wicket ? 1 : 0);
        int overRuns = (fresh || prev.over != over ? 0 : prev.overRuns) + runs;
        if (legal) balls++;
        boolean end = balls == 120 || wickets == 10 || first != null && total > first.runs;
        List<Batter> batters = fresh ? new ArrayList<>() : new ArrayList<>(s.batters);
        if (fresh) for (String name : lineup) batters.add(new Batter(name,0,0,0,0,false));
        Batter b = batters.get(on);
        batters.set(on, new Batter(batter, b.runs + (legal ? runs : 0), b.balls + (legal ? 1 : 0),
            b.fours + (result == 4 ? 1 : 0), b.sixes + (result == 6 ? 1 : 0), wicket));
        List<Bowler> bowlers = fresh ? new ArrayList<>() : new ArrayList<>(s.bowlers);
        if (bowling == bowlers.size()) bowlers.add(new Bowler(bowler,0,0,0));
        Bowler p = bowlers.get(bowling);
        bowlers.set(bowling, new Bowler(bowler, p.balls + (legal ? 1 : 0), p.runs + runs,
            p.wickets + (wicket ? 1 : 0)));
        if (wicket && !end) on = wickets + 1;
        if ((legal && runs % 2 == 1) != (legal && balls % 6 == 0)) {
            int swap = on; on = off; off = swap;
        }
        boolean freeHit = result == -3 || !legal && !fresh && s.freeHit;
        Score score = new Score(innings == 1 ? "India" : "Australia", total, wickets, balls,
            overs(balls), balls == 0 ? 0 : Math.round(total * 600.0 / balls) / 100.0, extras,
            on, off, batters, bowlers, freeHit, end);
        Window next = end || over == 20
            ? new Window(round + (innings == 2 ? 1 : 0), 3 - innings, 1)
            : new Window(round, innings, over + 1);
        // Immediately after the sixth legal ball the next over still accepts picks.
        return new Ball("demo-" + seq, seq, "ball", "demo", round, innings, over, label, batter,
            bowler, outcome, runs, legal, wicket, overRuns, score, first, next,
            Intelligence.lines(batter, bowler, outcome).get(0), now);
    }
}
