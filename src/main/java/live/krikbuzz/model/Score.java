package live.krikbuzz.model;

import java.util.List;

public record Score(String team, int runs, int wickets, int legalBalls, String overs, double runRate,
                    int extras, int striker, int partner, List<Batter> batters, List<Bowler> bowlers,
                    boolean freeHit, boolean finished) {}
