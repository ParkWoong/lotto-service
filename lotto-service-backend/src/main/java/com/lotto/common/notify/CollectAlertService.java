package com.lotto.common.notify;

import com.lotto.common.entity.AiStatus;
import com.lotto.common.entity.CollectStatus;
import com.lotto.common.properties.NotifyProperties;
import com.lotto.common.service.GameRuleService;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Locale;

import org.springframework.context.MessageSource;
import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class CollectAlertService {

    private final NotifyProperties properties;
    private final SlackWebhookClient slack;
    private final MessageSource messages;
    private final GameRuleService rules;

    public Notice failure(final CollectStatus status, final LocalDateTime now) {
        if (status.getConsecutiveFailures() < properties.failureThreshold()
                || CollectStatus.FAILURE.equals(status.getAlertState())) {
            return null;
        }
        status.changeAlert(CollectStatus.FAILURE, now);
        final LocalDateTime lastSuccess = status.getLastSuccessAt();
        return new Notice("failure", status.getGame(), new Object[] {
                status.getConsecutiveFailures(), lastSuccess == null ? "-" : lastSuccess.toInstant(ZoneOffset.UTC),
                status.getLastError()});
    }

    public Notice delay(final CollectStatus status, final LocalDate due, final LocalDateTime now) {
        if (!CollectStatus.NONE.equals(status.getAlertState())) {
            return null;
        }
        status.changeAlert(CollectStatus.DELAY, now);
        return new Notice("delay", status.getGame(), new Object[] {due});
    }

    public Notice recovery(final CollectStatus status, final LocalDateTime now) {
        if (CollectStatus.NONE.equals(status.getAlertState())) {
            return null;
        }
        status.changeAlert(CollectStatus.NONE, now);
        return new Notice("recovery", status.getGame(), new Object[0]);
    }

    public Notice aiFailure(final String game, final AiStatus status, final LocalDateTime now) {
        if (status.getAlertedAt() != null || status.getConsecutiveFailures() < properties.failureThreshold()) {
            return null;
        }
        status.markAlerted(now);
        return new Notice("ai-failure", game, new Object[] {status.getConsecutiveFailures(), status.getLastError()});
    }

    public void send(final Notice notice) {
        if (notice == null) {
            return;
        }
        SlackWebhookClient.Result result;
        try {
            final Object[] args = new Object[notice.details().length + 1];
            args[0] = rules.game(notice.game()).name();
            System.arraycopy(notice.details(), 0, args, 1, notice.details().length);
            result = slack.send(messages.getMessage("notify." + notice.type(), args, Locale.KOREAN));
        } catch (final RuntimeException failure) {
            result = SlackWebhookClient.Result.FAILED;
        }
        log.info("""

                [NOTIFY] Slack 전송 결과
                  type   : {}
                  game   : {}
                  result : {}""", notice.type(), notice.game(), result);
    }

    public record Notice(String type, String game, Object[] details) {
    }
}
