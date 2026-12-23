package live.krikbuzz.model;

import java.time.Instant;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.TypeAlias;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("sessions")
@TypeAlias("live.krikbuzz.Auth$Session")
public record Session(@Id String id, String account, @Indexed(expireAfter = "0s") Instant expires) {}
