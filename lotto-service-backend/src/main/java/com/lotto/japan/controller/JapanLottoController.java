package com.lotto.japan.controller;

import com.lotto.common.controller.CountryLottoController;
import com.lotto.common.service.PublicLottoService;

import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("${lotto.api.path.japan}")
public class JapanLottoController extends CountryLottoController {

    public JapanLottoController(final PublicLottoService service) {
        super("japan", service);
    }
}
