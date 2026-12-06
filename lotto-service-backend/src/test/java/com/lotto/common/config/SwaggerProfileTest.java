package com.lotto.common.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;

import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.io.ClassPathResource;

class SwaggerProfileTest {

    @Test
    void productionDisablesBothSwaggerEndpoints() throws IOException {
        final var sources = new YamlPropertySourceLoader()
                .load("prod", new ClassPathResource("application-prod.yml"));
        assertThat(sources).singleElement().satisfies(source -> {
            assertThat(source.getProperty("springdoc.api-docs.enabled")).isEqualTo(false);
            assertThat(source.getProperty("springdoc.swagger-ui.enabled")).isEqualTo(false);
        });
    }
}
