package live.krikbuzz.config;

import com.mongodb.ConnectionString;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.mongo.MongoProperties;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/** Atlas connection strings may specify a cluster without an application database. */
@Component
final class MongoDatabaseDefaults implements BeanPostProcessor {
    @Override
    public Object postProcessAfterInitialization(@NonNull Object bean, @NonNull String beanName) {
        if (bean instanceof MongoProperties mongo && !StringUtils.hasText(mongo.getDatabase())) {
            // Read the database without rewriting the URI or changing the authentication source.
            String name = new ConnectionString(mongo.determineUri()).getDatabase();
            mongo.setDatabase(StringUtils.hasText(name) ? name : "krikbuzz");
        }
        return bean;
    }
}
