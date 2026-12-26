package live.krikbuzz.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.data.mongo.MongoDataAutoConfiguration;
import org.springframework.boot.autoconfigure.mongo.MongoAutoConfiguration;
import org.springframework.boot.autoconfigure.mongo.MongoProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.data.mongodb.MongoDatabaseFactory;

class MongoDatabaseDefaultsTest {
    private final ApplicationContextRunner context = new ApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(MongoAutoConfiguration.class, MongoDataAutoConfiguration.class))
        .withUserConfiguration(MongoDatabaseDefaults.class);

    @ParameterizedTest
    @CsvSource({
        "mongodb://127.0.0.1:27017/?appName=Cluster0&authSource=admin,,krikbuzz",
        "mongodb://127.0.0.1:27017,,krikbuzz",
        "mongodb://127.0.0.1:27017/krikbuzz_checks?retryWrites=true,,krikbuzz_checks",
        "mongodb://127.0.0.1:27017/other,custom_database,custom_database"
    })
    void selectsApplicationDatabase(String uri, String override, String expected) {
        var runner = context.withPropertyValues("spring.data.mongodb.uri=" + uri);
        if (override != null) runner = runner.withPropertyValues("spring.data.mongodb.database=" + override);
        runner.run(app -> {
            assertThat(app).hasNotFailed();
            assertThat(app.getBean(MongoProperties.class).getUri()).isEqualTo(uri);
            assertThat(app.getBean(MongoDatabaseFactory.class).getMongoDatabase().getName()).isEqualTo(expected);
        });
    }
}
