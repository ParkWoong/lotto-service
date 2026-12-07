package com.lotto.common.collector;

import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface DrawCollector {

    Set<String> games();

    Source source();

    // 비어 있으면 받을 것이 없다는 뜻이다 (새 회차 없음과 같게 처리).
    Optional<List<DrawInput>> fetch(String game);

    enum Source {
        CHAOS_WORLD, NY_OPEN_DATA, DH_LOTTERY, ADMIN;

        public boolean hasDrawNumbers() {
            return this == CHAOS_WORLD || this == DH_LOTTERY;
        }
    }
}
