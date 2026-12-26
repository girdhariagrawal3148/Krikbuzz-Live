package live.krikbuzz.model;

/** Small projection for analysing a round without fetching every nested scorecard. */
public record Delivery(int innings, int over, String label, String batter, String bowler,
                       String outcome, int runs, boolean legal, boolean wicket) {}
