package live.krikbuzz.dto;

import java.util.List;
import live.krikbuzz.model.Ball;
import live.krikbuzz.model.PredictionWindow;
import live.krikbuzz.model.Score;

public record MatchSnapshot(String id, String title, String status, String venue, List<Ball> recent,
                            PredictionWindow next, long seq, int innings, int over, Score score) {}
