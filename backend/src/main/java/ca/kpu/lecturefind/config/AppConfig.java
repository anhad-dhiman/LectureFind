package ca.kpu.lecturefind.config;

import ca.kpu.lecturefind.ingest.BoilerplateRemover;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class AppConfig {

    /**
     * HTTP client for Elasticsearch. We talk to Elasticsearch's REST API with plain
     * JSON, exactly the same requests you can type in Kibana Dev Tools.
     */
    @Bean
    public RestClient elasticRestClient(LectureFindProperties props) {
        return RestClient.builder().baseUrl(props.elastic().url()).build();
    }

    @Bean
    public BoilerplateRemover boilerplateRemover(LectureFindProperties props) {
        return new BoilerplateRemover(props.boilerplate().minFraction(), props.boilerplate().minPages());
    }

    /** Lets the Vite dev server (port 5173) call the API during development. */
    @Bean
    public WebMvcConfigurer corsConfigurer() {
        return new WebMvcConfigurer() {
            @Override
            public void addCorsMappings(CorsRegistry registry) {
                registry.addMapping("/api/**")
                        .allowedOrigins("http://localhost:5173", "http://localhost:3000")
                        .allowedMethods("GET", "POST");
            }
        };
    }
}
