package ca.kpu.lecturefind;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class LectureFindApplication {

    public static void main(String[] args) {
        SpringApplication.run(LectureFindApplication.class, args);
    }
}
