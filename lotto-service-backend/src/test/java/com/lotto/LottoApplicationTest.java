package com.lotto;

import com.lotto.common.repository.AiStatusRepository;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.reactive.function.client.WebClient;

import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

@Testcontainers
@SpringBootTest
class LottoApplicationTest {

    @Container
    private static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.4");

    @DynamicPropertySource
    static void datasource(final DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
    }

    @Test
    void startsWithValidatedSchemaAndSeededAiStatus(
            @Autowired final AiStatusRepository aiStatusRepository, @Autowired final WebClient.Builder webClient) {
        assertThat(aiStatusRepository.findAll())
                .singleElement()
                .satisfies(status -> {
                    assertThat(status.getId()).isEqualTo((byte) 1);
                    assertThat(status.getConsecutiveFailures()).isZero();
                    assertThat(status.getUpdatedAt()).isNotNull();
                });
        assertThat(webClient).isNotNull();
    }
}
