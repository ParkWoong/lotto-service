package com.lotto.common.collector;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

public interface DrawCollector {

    Set<String> games();

    Source source();

    // 비어 있으면 받을 것이 없다는 뜻이다 (새 회차 없음과 같게 처리).
    Optional<List<DrawInput>> fetch(String game);

    default Function<String, Optional<List<DrawInput>>> startRun() {
        return this::fetch;
    }

    // 회차 번호 증가 폭. 다른 게임과 번호를 나눠 쓰는 게임은 1보다 크다.
    default int drawNoStep(final String game) {
        return 1;
    }

    enum Source {
        CHAOS_WORLD, NY_OPEN_DATA, DH_LOTTERY, LOTTERYWEST, ADMIN;

        public boolean hasDrawNumbers() {
            return this == CHAOS_WORLD || this == DH_LOTTERY || this == LOTTERYWEST;
        }
    }
}
