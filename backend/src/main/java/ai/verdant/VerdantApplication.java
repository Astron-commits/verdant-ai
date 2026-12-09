package ai.verdant;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * VERDANT AI — "El conocimiento es libre. La naturaleza nos une."
 */
@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling
public class VerdantApplication {
    public static void main(String[] args) {
        SpringApplication.run(VerdantApplication.class, args);
    }
}
