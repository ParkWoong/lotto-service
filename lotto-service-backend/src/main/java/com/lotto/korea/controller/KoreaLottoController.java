package com.lotto.korea.controller;

import com.lotto.common.controller.CountryLottoController;
import com.lotto.common.service.PublicLottoService;

import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("${lotto.api.path.korea}")
public class KoreaLottoController extends CountryLottoController {

    public KoreaLottoController(final PublicLottoService service) {
        super("korea", service);
    }
}
