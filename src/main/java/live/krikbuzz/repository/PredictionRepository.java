package live.krikbuzz.repository;

import java.util.List;
import live.krikbuzz.model.Prediction;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;
import org.springframework.data.mongodb.repository.Update;

public interface PredictionRepository extends MongoRepository<Prediction, String> {
    List<Prediction> findByRound(int round);

    List<Prediction> findByUserIdAndRoundGreaterThanEqual(String userId, int round);

    @Query("{'round': ?0, 'innings': ?1, 'over': ?2, 'bucket': ?3, 'points': null}")
    @Update("{'$set': {'points': ?4}}")
    void awardPending(int round, int innings, int over, String bucket, int points);
}
