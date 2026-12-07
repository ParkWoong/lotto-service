package com.lotto.common.controller;

import com.lotto.common.controller.AdminController.DrawResponse;
import com.lotto.common.service.PublicLottoService;
import com.lotto.common.service.PublicLottoService.DatedDrawResponse;
import com.lotto.common.service.PublicLottoService.DrawDates;
import com.lotto.common.service.PublicLottoService.PickRequest;
import com.lotto.common.service.PublicLottoService.PickResponse;
import com.lotto.common.service.PublicLottoService.Recommendation;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

public abstract class CountryLottoController {

    private final String expectedCountry;
    private final PublicLottoService service;

    protected CountryLottoController(final String expectedCountry, final PublicLottoService service) {
        this.expectedCountry = expectedCountry;
        this.service = service;
    }

    @GetMapping("${lotto.api.path.latest-draw}")
    public DrawResponse latest(@PathVariable("country") final String country, @PathVariable("game") final String game) {
        return service.latest(expectedCountry, country, game);
    }

    @GetMapping("${lotto.api.path.draw-by-date}")
    public DatedDrawResponse drawByDate(@PathVariable("country") final String country,
                                        @PathVariable("game") final String game,
                                        @PathVariable("drawDate") final String drawDate) {
        return service.drawByDate(expectedCountry, country, game, drawDate);
    }

    @GetMapping("${lotto.api.path.draw-dates}")
    public DrawDates drawDates(@PathVariable("country") final String country, @PathVariable("game") final String game) {
        return service.drawDates(expectedCountry, country, game);
    }

    @PostMapping("${lotto.api.path.picks}")
    public PickResponse picks(@PathVariable("country") final String country, @PathVariable("game") final String game,
                              @RequestBody final PickRequest request) {
        return service.picks(expectedCountry, country, game, request);
    }

    @GetMapping("${lotto.api.path.recommendations}")
    public Recommendation recommendations(
            @PathVariable("country") final String country, @PathVariable("game") final String game) {
        return service.recommendations(expectedCountry, country, game);
    }
}
