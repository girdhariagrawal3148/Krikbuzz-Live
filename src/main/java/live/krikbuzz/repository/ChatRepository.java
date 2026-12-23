package live.krikbuzz.repository;

import java.util.List;
import live.krikbuzz.model.ChatMessage;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface ChatRepository extends MongoRepository<ChatMessage, String> {
    long countByUserIdAndTimestampGreaterThan(String userId, long cutoff);

    List<ChatMessage> findTop60ByOrderByTimestampDescIdDesc();
}
