package live.krikbuzz;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class Krikbuzz {
    public static void main(String[] args) {
        SpringApplication.run(Krikbuzz.class, args);
    }
}
