package live.krikbuzz.repository;

import java.util.Optional;
import live.krikbuzz.model.Account;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface AccountRepository extends MongoRepository<Account, String> {
    Optional<Account> findByEmail(String email);
}
