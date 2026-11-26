package ca.kpu.lecturefind.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Settings under {@code lecturefind.*} in application.yml.
 *
 * @param lecturesDir folder containing the lecture PDFs
 * @param elastic     where Elasticsearch runs and which index to use
 * @param boilerplate boilerplate (repeated footer) removal settings
 */
@ConfigurationProperties(prefix = "lecturefind")
public record LectureFindProperties(String lecturesDir, ElasticProps elastic, BoilerplateProps boilerplate) {

    public LectureFindProperties {
        if (lecturesDir == null || lecturesDir.isBlank()) lecturesDir = "../lectures";
        if (elastic == null) elastic = new ElasticProps("http://localhost:9200", "lecture-pages");
        if (boilerplate == null) boilerplate = new BoilerplateProps(0.35, 5);
    }

    /**
     * @param url   base URL of Elasticsearch, e.g. http://localhost:9200
     * @param index name of the index that holds one document per lecture page
     */
    public record ElasticProps(String url, String index) {
    }

    public record BoilerplateProps(double minFraction, int minPages) {
    }
}
