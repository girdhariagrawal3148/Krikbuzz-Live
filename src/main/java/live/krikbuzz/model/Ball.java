package live.krikbuzz.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.TypeAlias;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("balls")
@TypeAlias("live.krikbuzz.Cricket$Ball")
@CompoundIndex(def = "{'round':1,'innings':1,'over':1,'seq':1}")
@CompoundIndex(def = "{'seq':1}", unique = true)
public record Ball(@Id String id, long seq, String type, String matchId, int round, int innings,
                   int over, String label, String batter, String bowler, String outcome, int runs,
                   boolean legal, boolean wicket, int overRuns, Score score, Score first,
                   PredictionWindow next, String commentary, long timestamp) {}
