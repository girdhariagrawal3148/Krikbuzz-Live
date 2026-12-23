package live.krikbuzz.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.TypeAlias;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("predictions")
@TypeAlias("live.krikbuzz.Match$Pick")
@CompoundIndex(def = "{'round':1,'innings':1,'over':1,'userId':1}", unique = true)
public record Prediction(@Id String id, int round, int innings, int over, String userId,
                         String name, String bucket, Integer points) {}
