package live.krikbuzz.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.TypeAlias;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("users")
@TypeAlias("live.krikbuzz.Auth$Account")
public record Account(@Id String id, @Indexed(unique = true) String email, String name,
                      @JsonIgnore String hash, String role) {}
