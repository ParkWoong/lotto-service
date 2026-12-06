package com.lotto.common.controller;

import com.lotto.common.service.PublicLottoService;
import com.lotto.common.service.PublicLottoService.AiStats;
import com.lotto.common.service.PublicLottoService.DrawStats;
import com.lotto.common.service.PublicLottoService.GameSummary;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
public class PublicLottoController {

    private final PublicLottoService service;

    @GetMapping("${lotto.api.path.games}")
    public List<GameSummary> games() {
        return service.games();
    }

    @GetMapping("${lotto.api.path.draw-stats}")
    public DrawStats drawStats(@RequestParam("game") final String game,
            @RequestParam(name = "limit", defaultValue = "${lotto.api.draw-stats-default-limit}") final int limit) {
        return service.drawStats(game, limit);
    }

    @GetMapping("${lotto.api.path.ai-stats}")
    public AiStats aiStats(@RequestParam("game") final String game) {
        return service.aiStats(game);
    }
}
