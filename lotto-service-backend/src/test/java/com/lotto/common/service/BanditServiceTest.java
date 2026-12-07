package com.lotto.common.service;

import com.lotto.common.config.PropertiesConfig;
import com.lotto.common.entity.BanditArm;
import com.lotto.common.entity.BanditState;
import com.lotto.common.entity.Draw;
import com.lotto.common.properties.AiProperties;
import com.lotto.common.properties.GameProperties.Rule;
import com.lotto.common.properties.PickProperties;
import com.lotto.common.repository.BanditArmRepository;
import com.lotto.common.repository.BanditStateRepository;
import com.lotto.common.repository.DrawRepository;
import com.lotto.common.service.PickEngine.PastDraw;
import com.lotto.common.service.PickEngine.Weights;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

class BanditServiceTest {

    private static final String GAME = "powerball";
    private static final Clock CLOCK = GameFixtures.clockAt("2026-12-06T00:00:00Z");
    private static final LocalDate FIRST = LocalDate.parse("2026-11-26");
    private static final LocalDate SECOND = FIRST.plusDays(3);
    private static final LocalDate THIRD = SECOND.plusDays(3);
    private static final ApplicationContextRunner CONFIG = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withUserConfiguration(PropertiesConfig.class);

    @Test
    void replayMatchesStrictlyEarlierHistoryAndIsReproducibleWhenResumed() {
        CONFIG.run(context -> {
            final AiProperties ai = context.getBean(AiProperties.class);
            final Fixture full = new Fixture(context.getBean(PickProperties.class));
            final List<Draw> data = List.of(draw(THIRD, 35), draw(SECOND, 15), draw(FIRST, 1));
            full.history(data);

            full.service(ai).replay(GAME);

            // 일반 생성 API를 사용해 각 회차 직전까지의 데이터만으로 적중 수를 계산한다.
            final List<Long> expected = new ArrayList<>();
            for (int i = 0; i < full.arms.size(); i++) {
                expected.add(0L);
            }
            for (int index = data.size() - 1; index >= 0; index--) {
                final Draw target = data.get(index);
                final List<PastDraw> past = data.subList(index + 1, data.size()).stream()
                        .map(draw -> new PastDraw(draw.getDrawDate(),
                                new Numbers(draw.getMainNumbers(), draw.getExtraNumbers())))
                        .toList();
                final Random random = new Random(ai.bandit().seed() ^ target.getDrawDate().toEpochDay());
                for (int armIndex = 0; armIndex < full.arms.size(); armIndex++) {
                    final BanditArm arm = full.arms.get(armIndex);
                    final Weights weights = new Weights(arm.getHotWeight().doubleValue(),
                            arm.getColdWeight().doubleValue(), arm.getRecentWindow());
                    final long hits = full.engine.weighted(GAME, target.getDrawDate(), ai.bandit().setsPerDraw(),
                                    past, weights, random).stream()
                            .flatMap(pick -> pick.main().stream())
                            .filter(target.getMainNumbers()::contains)
                            .count();
                    expected.set(armIndex, expected.get(armIndex) + hits);
                }
            }
            assertThat(full.arms).extracting(BanditArm::getHits).containsExactlyElementsOf(expected);
            final long trials = (long) data.size() * ai.bandit().setsPerDraw() * full.rule.main().count();
            assertThat(full.arms).allSatisfy(arm -> assertThat(arm.trials()).isEqualTo(trials));

            final Fixture resumed = new Fixture(context.getBean(PickProperties.class));
            resumed.history(data.subList(1, data.size()));
            resumed.service(ai).replay(GAME);
            resumed.history(data);
            resumed.service(ai).replay(GAME);
            assertThat(resumed.arms).extracting(BanditArm::getHits, BanditArm::getMisses)
                    .containsExactlyElementsOf(full.arms.stream().map(arm ->
                            tuple(arm.getHits(), arm.getMisses())).toList());

            final Fixture repeated = new Fixture(context.getBean(PickProperties.class));
            repeated.history(data);
            repeated.service(ai).replay(GAME);
            assertThat(repeated.arms).extracting(BanditArm::getHits).containsExactlyElementsOf(expected);
            assertThat(repeated.arms).allSatisfy(arm -> assertThat(arm.trials()).isEqualTo(trials));
        });
    }

    @Test
    void resetsWhenRuleEraOrGridChanges() {
        CONFIG.run(context -> {
            final AiProperties ai = context.getBean(AiProperties.class);
            final Fixture fixture = new Fixture(context.getBean(PickProperties.class));
            fixture.history(List.of(draw(FIRST, 1)));
            fixture.service(ai).replay(GAME);
            final String originalGrid = fixture.state.getGridSignature();

            fixture.arms.get(0).record(1000, 0, FIRST.atStartOfDay());
            fixture.state = new BanditState(GAME, fixture.rule.validFrom().minusYears(1),
                    originalGrid, FIRST, FIRST.atStartOfDay());
            fixture.service(ai).replay(GAME);
            assertThat(fixture.state.getRuleValidFrom()).isEqualTo(fixture.rule.validFrom());
            assertThat(fixture.arms).allSatisfy(arm -> assertThat(arm.trials()).isEqualTo(25));

            CONFIG.withPropertyValues("lotto.ai.bandit.windows[0]=8").run(changed -> {
                fixture.service(changed.getBean(AiProperties.class)).replay(GAME);
                assertThat(fixture.state.getGridSignature()).isNotEqualTo(originalGrid);
                assertThat(fixture.arms).hasSize(25)
                        .allSatisfy(arm -> {
                            assertThat(arm.getRecentWindow()).isEqualTo((short) 8);
                            assertThat(arm.trials()).isEqualTo(25);
                        });
            });
        });
    }

    @Test
    void thompsonSamplingFavorsDominantArmAndSkipsUnavailableScores() {
        CONFIG.run(context -> {
            final AiProperties ai = context.getBean(AiProperties.class);
            final Fixture fixture = new Fixture(context.getBean(PickProperties.class));
            final BanditService service = fixture.service(ai);
            assertThat(service.select(GAME, SECOND, fixture.rule, new Random(1))).isNull();

            fixture.history(List.of(draw(FIRST, 1)));
            service.replay(GAME);
            final BanditArm best = fixture.arms.get(1);
            final LocalDateTime now = FIRST.atStartOfDay();
            for (final BanditArm arm : fixture.arms) {
                arm.record(arm == best ? 10_000 : 0, arm == best ? 0 : 10_000, now);
            }
            assertThat(service.select(GAME, FIRST, fixture.rule, new Random(1))).isNull();
            for (int seed = 0; seed < 10; seed++) {
                final BanditService.Selection selection = service.select(GAME, SECOND, fixture.rule, new Random(seed));
                assertThat(selection.arm()).isSameAs(best);
                assertThat(selection.top()).hasSize(ai.bandit().summaryArms()).startsWith(best);
            }
            CONFIG.withPropertyValues("lotto.ai.bandit.enabled=false").run(disabled ->
                    assertThat(fixture.service(disabled.getBean(AiProperties.class))
                            .select(GAME, SECOND, fixture.rule, new Random(1))).isNull());
        });
    }

    private static Draw draw(final LocalDate date, final int start) {
        return Draw.builder().drawDate(date).mainNumbers(List.of(start, start + 1, start + 2, start + 3, start + 4))
                .extraNumbers(List.of(11)).build();
    }

    private static final class Fixture {

        private final GameRuleService rules = GameFixtures.rules(CLOCK);
        private final Rule rule = rules.currentRule(GAME);
        private final PickEngine engine;
        private final DrawRepository draws = mock(DrawRepository.class);
        private final BanditArmRepository armRepo = mock(BanditArmRepository.class);
        private final BanditStateRepository states = mock(BanditStateRepository.class);
        private final TransactionTemplate transaction = mock(TransactionTemplate.class);
        private List<BanditArm> arms = List.of();
        private BanditState state;

        private Fixture(final PickProperties picks) {
            this.engine = new PickEngine(rules, picks, CLOCK);
            when(transaction.execute(any())).thenAnswer(call ->
                    call.<TransactionCallback<?>>getArgument(0).doInTransaction(null));
            when(states.findBanditStateByGame(GAME)).thenAnswer(call -> Optional.ofNullable(state));
            when(states.save(any(BanditState.class))).thenAnswer(call -> {
                state = call.getArgument(0);
                return state;
            });
            when(armRepo.findByGameOrderByColdWeightAscHotWeightAscRecentWindowAsc(GAME))
                    .thenAnswer(call -> arms);
            when(armRepo.saveAll(any())).thenAnswer(call -> {
                arms = List.copyOf(call.<List<BanditArm>>getArgument(0));
                return arms;
            });
        }

        private void history(final List<Draw> history) {
            when(draws.findFirstByGameAndGradedAtIsNotNullAndDrawDateBetweenOrderByDrawDateDesc(
                    eq(GAME), eq(rule.validFrom()), any())).thenReturn(Optional.of(history.get(0)));
            when(draws.findByGameAndGradedAtIsNotNullAndDrawDateBetweenOrderByDrawDateDesc(
                    GAME, rule.validFrom(), history.get(0).getDrawDate())).thenReturn(history);
        }

        private BanditService service(final AiProperties ai) {
            return new BanditService(ai, rules, engine, draws, armRepo, states, transaction, CLOCK);
        }
    }
}
