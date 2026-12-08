package com.lotto.common.service;

import com.lotto.common.controller.AdminController;
import com.lotto.common.exception.GlobalExceptionHandler;
import com.lotto.common.properties.GameProperties;
import com.lotto.common.properties.GameProperties.Game;

import static org.assertj.core.api.Assertions.assertThat;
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

import java.util.ArrayDeque;
import java.util.Map;
import java.util.Queue;

import org.junit.jupiter.api.Test;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.test.web.servlet.MockMvc;

import org.mockito.InOrder;

class LottoBatchServiceTest {

    private static final String PATH = "/api/admin/batch";
    private static final String GAME = "loto6";

    private final CollectService collector = mock(CollectService.class);
    private final StatsService stats = mock(StatsService.class);
    private final StrategyService strategies = mock(StrategyService.class);
    private final BanditService bandit = mock(BanditService.class);
    private final GameProperties games = new GameProperties(Map.of(GAME, mock(Game.class)));
    private final Queue<Runnable> queued = new ArrayDeque<>();
    private final LottoBatchService batch = new LottoBatchService(collector, stats, strategies, bandit, games, queued::add);

    @Test
    void acceptsManualBatchBeforeWorkAndRejectsOverlapWithEitherPath() throws Exception {
        final ResourceBundleMessageSource messages = new ResourceBundleMessageSource();
        messages.setBasename("messages");
        messages.setDefaultEncoding("UTF-8");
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
        verifyNoInteractions(collector, stats, bandit, strategies);
        queued.remove().run();

        final InOrder order = inOrder(collector, stats, bandit, strategies);
        order.verify(collector).collect(null);
        order.verify(collector).checkDelays();
        order.verify(stats).gradePending();
        order.verify(bandit).replay(GAME);
        order.verify(strategies).prepareNext(GAME, true);

        when(collector.collect(null)).thenAnswer(call -> {
            mvc.perform(post(PATH)).andExpect(status().isConflict());
            return null;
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
}
