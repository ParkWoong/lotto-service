package com.lotto.common.notify;

import com.lotto.common.entity.Strategy;
import com.lotto.common.exception.LottoException;
import com.lotto.common.properties.GameProperties;
import com.lotto.common.service.CollectService.CollectResult;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.context.MessageSource;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class BatchAlertService {

    private final SlackWebhookClient slack;
    private final MessageSource messages;
    private final GameProperties games;

    public void send(final boolean manual, final boolean completed, final long elapsed,
                     final List<CollectResult> collected, final Map<String, Strategy> prepared,
                     final List<Failure> failures) {
        SlackWebhookClient.Result result;
        try {
            result = slack.send(summary(manual, completed, elapsed, collected, prepared, failures));
        } catch (final RuntimeException failure) {
            result = SlackWebhookClient.Result.FAILED;
        }
        log.info("""

                [NOTIFY] 배치 요약 Slack 전송 결과
                  manual : {}
                  result : {}""", manual, result);
    }

    private String summary(final boolean manual, final boolean completed, final long elapsed,
                           final List<CollectResult> collected, final Map<String, Strategy> prepared,
                           final List<Failure> failures) {
        final List<String> lines = new ArrayList<>();
        final List<String> issues = new ArrayList<>();
        if (!collected.isEmpty()) {
            lines.add(message("collect.heading"));
        }
        for (final CollectResult result : collected) {
            final String name = gameName(result.game());
            switch (result.result()) {
                case SUCCESS -> lines.add(message("collect.success", name, result.inserted(), result.latestDrawDate()));
                case NO_NEW -> lines.add(message("collect.no-new", name));
                case FAILED -> {
                    final String issue = message("collect.failed", name, oneLine(result.error()));
                    lines.add(issue);
                    issues.add(issue);
                }
            }
        }
        if (!prepared.isEmpty()) {
            lines.add(message("strategy.heading"));
        }
        prepared.forEach((game, strategy) -> lines.add(message("strategy.line", gameName(game), strategy.getDrawDate(),
                strategy.isFallback() ? message("strategy.fallback", oneLine(strategy.getFallbackReason()))
                        : message("strategy.ai"),
                presence(strategy.getReasonJa()), presence(strategy.getReasonEn()))));

        failures.forEach(failure -> issues.add(message("issue.line", gameName(failure.game()),
                message(failure.stage().messageKey), reason(failure.cause()))));
        if (!issues.isEmpty()) {
            lines.add(message("issue.heading"));
            lines.addAll(issues);
        }
        lines.add(0, message("heading", message(manual ? "manual" : "scheduled"),
                message(completed ? "completed" : "aborted"), Math.round(elapsed / 1000.0), issues.size()));
        return String.join("\n", lines);
    }

    private String gameName(final String game) {
        return game == null ? message("all-games") : games.games().get(game).name();
    }

    private String presence(final String text) {
        return message(StringUtils.hasText(text) ? "present" : "missing");
    }

    private String reason(final Throwable cause) {
        if (cause instanceof LottoException lotto) {
            return oneLine(messages.getMessage(lotto.getMessageKey(), lotto.getMessageArguments(),
                    cause.getClass().getSimpleName(), Locale.KOREAN));
        }
        // 외부 라이브러리 예외 메시지에는 접속 정보나 토큰이 포함될 수 있다.
        return cause.getClass().getSimpleName();
    }

    private String oneLine(final String reason) {
        return StringUtils.hasText(reason) ? reason.replaceAll("\\R", " ").strip() : message("unknown");
    }

    private String message(final String key, final Object... arguments) {
        return messages.getMessage("notify.batch." + key, arguments, Locale.KOREAN);
    }

    public record Failure(String game, Stage stage, Throwable cause) {
    }

    public enum Stage {
        BATCH("issue.batch"), REPLAY("issue.replay"), STRATEGY("issue.strategy");

        private final String messageKey;

        Stage(final String messageKey) {
            this.messageKey = messageKey;
        }
    }
}
