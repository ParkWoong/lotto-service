package com.lotto.australia.controller;

import com.lotto.common.controller.CountryLottoController;
import com.lotto.common.service.PublicLottoService;

import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("${lotto.api.path.australia}")
public class AustraliaLottoController extends CountryLottoController {

    public AustraliaLottoController(final PublicLottoService service) {
        super("australia", service);
    }
}
