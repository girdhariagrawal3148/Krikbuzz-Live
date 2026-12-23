package live.krikbuzz.repository;

import java.util.List;
import live.krikbuzz.model.Recap;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface RecapRepository extends MongoRepository<Recap, Long> {
    List<Recap> findTop2ByOrderBySeqDesc();
}
