package live.krikbuzz.repository;

import java.util.List;
import java.util.Optional;
import live.krikbuzz.model.Ball;
import org.springframework.data.domain.Limit;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;
import org.springframework.data.mongodb.repository.Update;

public interface BallRepository extends MongoRepository<Ball, String> {
    Optional<Ball> findFirstByOrderBySeqDesc();

    Optional<Ball> findFirstByScoreFinishedTrueOrderBySeqDesc();

    @Query(value = "{'seq': {'$gt': ?0, '$lte': ?1}}", sort = "{'seq': 1}")
    List<Ball> findForReplay(long since, long through, Limit limit);

    @Query("{'seq': ?0}")
    @Update("{'$set': {'commentary': ?1}}")
    void updateCommentary(long seq, String commentary);
}
