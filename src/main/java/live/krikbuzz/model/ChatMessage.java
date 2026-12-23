package live.krikbuzz.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.TypeAlias;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("messages")
@TypeAlias("live.krikbuzz.Match$Chat")
@CompoundIndex(def = "{'userId':1,'timestamp':-1}")
@CompoundIndex(def = "{'timestamp':-1}")
public record ChatMessage(@Id String id, String type, String matchId, String userId,
                          String name, String text, long timestamp) {}
