package com.lotto.common.service;

import com.lotto.common.controller.AdminController;
import com.lotto.common.entity.Strategy;
import com.lotto.common.exception.GlobalExceptionHandler;
import com.lotto.common.notify.BatchAlertService;
import com.lotto.common.notify.SlackWebhookClient;
import com.lotto.common.properties.GameProperties;
import com.lotto.common.properties.GameProperties.Game;
import com.lotto.common.service.CollectService.CollectResult;
import com.lotto.common.service.CollectService.Result;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup;

import java.time.LocalDate;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Map;
import java.util.Queue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.test.web.servlet.MockMvc;

import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;

class LottoBatchServiceTest {

    private static final String PATH = "/api/admin/batch";
    private static final String GAME = "loto6";
    private static final LocalDate DRAW_DATE = LocalDate.of(2026, 12, 10);

    private final CollectService collector = mock(CollectService.class);
    private final StatsService stats = mock(StatsService.class);
    private final StrategyService strategies = mock(StrategyService.class);
    private final BanditService bandit = mock(BanditService.class);
    private final Game game = mock(Game.class);
    private final GameProperties games = new GameProperties(Map.of(GAME, game));
    private final SlackWebhookClient slack = mock(SlackWebhookClient.class);
    private final ResourceBundleMessageSource messages = new ResourceBundleMessageSource();
    private final Queue<Runnable> queued = new ArrayDeque<>();
    private final LottoBatchService batch = new LottoBatchService(collector, stats, strategies, bandit, games,
            new BatchAlertService(slack, messages, games), queued::add);

    @BeforeEach
    void setUp() {
        messages.setBasename("messages");
        messages.setDefaultEncoding("UTF-8");
        when(game.name()).thenReturn("ロト6");
        when(strategies.prepareNext(GAME, false)).thenReturn(aiStrategy());
        when(strategies.prepareNext(GAME, true)).thenReturn(aiStrategy());
        when(slack.send(anyString())).thenReturn(SlackWebhookClient.Result.SENT);
    }

    @Test
    void acceptsManualBatchBeforeWorkAndRejectsOverlapWithEitherPath() throws Exception {
        final MockMvc mvc = standaloneSetup(new AdminController(collector, games, null, null, null, batch))
                .addPlaceholderValue("lotto.api.path.admin-batch", PATH)
                .addPlaceholderValue("lotto.api.path.admin-collect", "/api/admin/collect")
                .addPlaceholderValue("lotto.api.path.admin-draws", "/api/admin/draws")
                .addPlaceholderValue("lotto.api.path.admin-collect-status", "/api/admin/collect/status")
                .addPlaceholderValue("lotto.api.path.admin-chat-message", "/api/admin/chat/messages/{id}")
                .addPlaceholderValue("lotto.api.path.admin-chat-bans", "/api/admin/chat/bans")
                .setControllerAdvice(new GlobalExceptionHandler(messages))
                .build();

        mvc.perform(post(PATH)).andExpect(status().isAccepted()).andExpect(content().string(""));
        mvc.perform(post(PATH)).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONFLICT"));
        batch.runOnce();

        assertThat(queued).hasSize(1);
        verifyNoInteractions(collector, stats, bandit, strategies, slack);
        queued.remove().run();

        final InOrder order = inOrder(collector, stats, bandit, strategies);
        order.verify(collector).collect(null);
        order.verify(collector).checkDelays();
        order.verify(stats).gradePending();
        order.verify(bandit).replay(GAME);
        order.verify(strategies).prepareNext(GAME, true);

        when(collector.collect(null)).thenAnswer(call -> {
            mvc.perform(post(PATH)).andExpect(status().isConflict());
            return List.of();
        });
        batch.runOnce();
        verify(strategies).prepareNext(GAME, false);
        assertThat(queued).isEmpty();
    }

    @Test
    void releasesGuardWhenManualWorkFails() {
        when(collector.collect(null)).thenThrow(new IllegalStateException());
        assertThat(batch.startManual()).isTrue();
        queued.remove().run();

        assertThat(batch.startManual()).isTrue();
    }

    @Test
    void sendsOneScheduledSummaryWithNewDrawsAndAiStrategy() {
        when(collector.collect(null)).thenReturn(List.of(
                new CollectResult(GAME, Result.SUCCESS, 2, DRAW_DATE.minusDays(3), null)));

        batch.runOnce();

        assertThat(summary()).contains("[lotto] 정기 배치 완료", "문제 0건", "수집",
                        "ロト6 · 새 회차 2건 (최신 2026-12-07)",
                        "ロト6 · 2026-12-10 · AI · ja 있음 / en 있음")
                .doesNotContain("문제 목록");
    }

    @Test
    void reportsCollectionAndPerGameFailuresInOneManualSummary() {
        when(collector.collect(null)).thenReturn(List.of(
                new CollectResult(GAME, Result.FAILED, 0, null, "원본 서버 요청\n시간 초과")));
        doThrow(new IllegalStateException()).when(bandit).replay(GAME);
        when(strategies.prepareNext(GAME, true)).thenThrow(new IllegalArgumentException());

        assertThat(batch.startManual()).isTrue();
        queued.remove().run();

        assertThat(summary()).contains("[lotto] 수동 배치 완료", "문제 3건",
                "수집\n• ロト6 · 수집 실패: 원본 서버 요청 시간 초과",
                "문제 목록\n• ロト6 · 수집 실패: 원본 서버 요청 시간 초과",
                "ロト6 · 재생 실패: IllegalStateException", "ロト6 · 전략 준비 실패: IllegalArgumentException");
    }

    @Test
    void reportsNoChangeAndFallbackWithMissingTranslations() {
        when(collector.collect(null)).thenReturn(List.of(new CollectResult(GAME, Result.NO_NEW, 0, null, null)));
        when(strategies.prepareNext(GAME, false)).thenReturn(Strategy.builder()
                .drawDate(DRAW_DATE).fallback(true).fallbackReason("TIMEOUT").reasonJa(" ").build());

        batch.runOnce();

        assertThat(summary()).contains("ロト6 · 변화 없음", "문제 0건",
                "ロト6 · 2026-12-10 · 대체 (TIMEOUT) · ja 없음 / en 없음");
    }

    @Test
    void reportsAbortedBatchAndPreservesItsException() {
        when(collector.collect(null)).thenReturn(List.of(new CollectResult(GAME, Result.NO_NEW, 0, null, null)));
        final IllegalStateException failure = new IllegalStateException("private diagnostic");
        doThrow(failure).when(stats).gradePending();

        assertThatThrownBy(batch::runOnce).isSameAs(failure);

        assertThat(summary()).contains("[lotto] 정기 배치 중단", "문제 1건", "ロト6 · 변화 없음",
                        "전체 게임 · 배치 중단: IllegalStateException")
                .doesNotContain("private diagnostic");
        verifyNoInteractions(bandit);
    }

    @Test
    void slackExceptionDoesNotChangeBatchOutcomeOrKeepTheGuard() {
        when(slack.send(anyString())).thenThrow(new IllegalStateException());

        batch.runOnce();

        verify(strategies).prepareNext(GAME, false);
        verify(slack).send(anyString());
        assertThat(batch.startManual()).isTrue();
    }

    private Strategy aiStrategy() {
        return Strategy.builder().drawDate(DRAW_DATE).reasonJa("説明").reasonEn("Explanation").build();
    }

    private String summary() {
        final ArgumentCaptor<String> text = ArgumentCaptor.forClass(String.class);
        verify(slack).send(text.capture());
        return text.getValue();
    }
}
