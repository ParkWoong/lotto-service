package com.lotto.common.repository;

import com.lotto.common.entity.Strategy;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface StrategyRepository extends JpaRepository<Strategy, Long> {

    Optional<Strategy> findByGameAndDrawDate(String game, LocalDate drawDate);

    List<Strategy> findByGameAndDrawDateInAndScoredAtIsNotNull(String game, Collection<LocalDate> dates);
}
