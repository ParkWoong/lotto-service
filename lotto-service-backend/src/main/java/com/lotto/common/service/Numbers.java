package com.lotto.common.service;

import java.util.List;

public record Numbers(List<Integer> main, List<Integer> extra) {

    public Numbers {
        main = List.copyOf(main);
        extra = List.copyOf(extra);
    }
}
