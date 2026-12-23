package live.krikbuzz.repository;

import live.krikbuzz.model.Session;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface SessionRepository extends MongoRepository<Session, String> {}
