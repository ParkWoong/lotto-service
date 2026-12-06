package com.lotto.common.exception;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

class GlobalExceptionHandlerTest {

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        final ResourceBundleMessageSource messages = new ResourceBundleMessageSource();
        messages.setBasename("messages");
        messages.setDefaultEncoding("UTF-8");
        mvc = standaloneSetup(new TestController())
                .setControllerAdvice(new GlobalExceptionHandler(messages))
                .build();
    }

    @Test
    void invalidRequestUsesContract() throws Exception {
        mvc.perform(get("/test").param("count", "wrong"))
                .andExpect(status().isBadRequest())
                .andExpect(content().json("""
                        {"code":"INVALID_REQUEST","message":"요청 값이 올바르지 않습니다."}
                        """, JsonCompareMode.STRICT));
    }

    @Test
    void unexpectedExceptionHidesInternalMessage() throws Exception {
        mvc.perform(get("/test").param("count", "1"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().json("""
                        {"code":"INTERNAL_ERROR","message":"서버에서 오류가 발생했습니다."}
                        """, JsonCompareMode.STRICT));
    }

    @RestController
    static class TestController {

        @GetMapping("/test")
        void test(@RequestParam("count") final int count) {
            throw new IllegalStateException("Internal failure");
        }
    }
}
