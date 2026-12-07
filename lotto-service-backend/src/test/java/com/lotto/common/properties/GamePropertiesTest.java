package com.lotto.common.properties;

import com.lotto.common.config.PropertiesConfig;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.validation.BindValidationException;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class GamePropertiesTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withUserConfiguration(PropertiesConfig.class);

    @Test
    void bindsGameRulesFromApplicationYaml() {
        contextRunner.run(context -> {
            assertThat(context).hasNotFailed();
            final GameProperties properties = context.getBean(GameProperties.class);
            assertThat(properties.games()).containsOnlyKeys("loto6", "loto7", "powerball", "megamillions", "lotto645",
                    "saturdaylotto", "ozlotto", "powerballau", "setforlife", "weekdaywindfall");
            final GameProperties.Game powerball = properties.games().get("powerball");
            assertThat(powerball.drawTime()).isEqualTo(LocalTime.of(22, 59));
            assertThat(powerball.rules())
                    .extracting(GameProperties.Rule::validFrom)
                    .containsExactly(LocalDate.of(2010, 1, 1), LocalDate.of(2012, 1, 15), LocalDate.of(2015, 10, 7));
            assertThat(powerball.rules().get(2).divisions()).startsWith(List.of(5, 1));
        });
    }

    @Test
    void rejectsInvalidRuleRangeAtStartup() {
        contextRunner
                .withPropertyValues(
                        "lotto.games.loto6.rules[0].valid-from=2000-10-05",
                        "lotto.games.loto6.rules[0].main.min=1",
                        "lotto.games.loto6.rules[0].main.max=3",
                        "lotto.games.loto6.rules[0].main.count=6",
                        "lotto.games.loto6.rules[0].extra.min=1",
                        "lotto.games.loto6.rules[0].extra.max=3",
                        "lotto.games.loto6.rules[0].extra.count=1",
                        "lotto.games.loto6.rules[0].extra.pool=SAME",
                        "lotto.games.loto6.rules[0].divisions[0][0]=6",
                        "lotto.games.loto6.rules[0].divisions[0][1]=0")
                .run(context -> assertThat(context.getStartupFailure())
                        .hasRootCauseInstanceOf(BindValidationException.class)
                        .hasStackTraceContaining("rangeValid"));
    }
}
