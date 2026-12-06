package com.lotto.usa.controller;

import com.lotto.common.controller.CountryLottoController;
import com.lotto.common.service.PublicLottoService;

import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("${lotto.api.path.usa}")
public class UsaLottoController extends CountryLottoController {

    public UsaLottoController(final PublicLottoService service) {
        super("usa", service);
    }
}
