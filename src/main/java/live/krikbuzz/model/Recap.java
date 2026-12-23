package live.krikbuzz.model;

import java.util.List;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.TypeAlias;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("recaps")
@TypeAlias("live.krikbuzz.Match$Recap")
public record Recap(@Id long seq, String type, int round, int innings, String team,
                    String score, List<String> highlights) {}
