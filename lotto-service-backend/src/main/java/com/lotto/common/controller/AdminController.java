package com.lotto.common.controller;

import com.lotto.common.chat.ChatHandler;
import com.lotto.common.collector.DrawInput;
import com.lotto.common.entity.AiStatus;
import com.lotto.common.entity.CollectStatus;
import com.lotto.common.entity.Draw;
import com.lotto.common.exception.ErrorCode;
import com.lotto.common.exception.LottoException;
import com.lotto.common.properties.GameProperties;
import com.lotto.common.repository.AiStatusRepository;
import com.lotto.common.repository.CollectStatusRepository;
import com.lotto.common.service.CollectService;
import com.lotto.common.service.CollectService.CollectResult;
import com.lotto.common.service.CollectService.ManualResult;
import com.lotto.common.service.LottoBatchService;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
public class AdminController {

    private final CollectService service;
    private final GameProperties games;
    private final CollectStatusRepository statuses;
    private final AiStatusRepository aiStatuses;
    private final ChatHandler chat;
    private final LottoBatchService batch;

    @PostMapping("${lotto.api.path.admin-batch}")
    public ResponseEntity<Void> startBatch() {
        if (!batch.startManual()) {
            throw new LottoException(ErrorCode.CONFLICT, "error.batch-running");
        }
        return ResponseEntity.accepted().build();
    }

    @PostMapping("${lotto.api.path.admin-collect}")
    public List<CollectResult> collect(@RequestBody(required = false) final CollectRequest request) {
        return service.collect(request == null ? null : request.game());
    }

    @PostMapping("${lotto.api.path.admin-draws}")
    public ResponseEntity<DrawResponse> enterDraw(@RequestBody @Valid final DrawInput input) {
        final ManualResult result = service.enter(input);
        final Draw draw = result.draw();
        return ResponseEntity.status(result.inserted() ? HttpStatus.CREATED : HttpStatus.OK)
                .body(DrawResponse.from(draw));
    }

    @GetMapping("${lotto.api.path.admin-collect-status}")
    public StatusResponse status() {
        final Map<String, CollectStatus> saved = statuses.findAll().stream()
                .collect(Collectors.toMap(CollectStatus::getGame, Function.identity()));
        final List<GameStatus> gameStatuses = games.games().keySet().stream()
                .sorted()
                .map(game -> saved.getOrDefault(game, new CollectStatus(game)))
                .map(status -> new GameStatus(status.getGame(), status.getConsecutiveFailures(),
                        instant(status.getLastSuccessAt()), instant(status.getLastFailureAt()), status.getLastError(),
                        status.getAlertState(), service.latestDrawDate(status.getGame())))
                .toList();
        final AiStatus ai = aiStatuses.findById((byte) 1).orElseThrow();
        return new StatusResponse(gameStatuses,
                new AiSummary(ai.getConsecutiveFailures(), instant(ai.getLastSuccessAt()), ai.getLastError()));
    }

    @DeleteMapping("${lotto.api.path.admin-chat-message}")
    public ResponseEntity<Void> deleteMessage(@PathVariable("id") final String id) {
        chat.delete(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("${lotto.api.path.admin-chat-bans}")
    public ResponseEntity<Void> ban(@RequestBody final BanRequest request) {
        chat.ban(request.ip());
        return ResponseEntity.noContent().build();
    }

    public record BanRequest(String ip) {
    }

    private Instant instant(final LocalDateTime value) {
        return value == null ? null : value.toInstant(ZoneOffset.UTC);
    }

    public record CollectRequest(String game) {
    }

    public record DrawResponse(String game, LocalDate drawDate, Integer drawNo,
                               List<Integer> main, List<Integer> extra, String source) {

        public static DrawResponse from(final Draw draw) {
            return new DrawResponse(draw.getGame(), draw.getDrawDate(), draw.getDrawNo(),
                    draw.getMainNumbers(), draw.getExtraNumbers(), draw.getSource());
        }
    }

    public record StatusResponse(List<GameStatus> games, AiSummary ai) {
    }

    public record GameStatus(String game, int consecutiveFailures, Instant lastSuccessAt, Instant lastFailureAt,
                             String lastError, String alertState, LocalDate latestDrawDate) {
    }

    public record AiSummary(int consecutiveFailures, Instant lastSuccessAt, String lastError) {
    }
}
