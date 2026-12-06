package com.lotto.common.repository;

import com.lotto.common.entity.Strategy;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface StrategyRepository extends JpaRepository<Strategy, Long> {

    @Query(name = "Strategy.findGradedDrawDates")
    List<LocalDate> findGradedDrawDates(@Param("game") String game);

    Optional<Strategy> findByGameAndDrawDate(String game, LocalDate drawDate);

    List<Strategy> findByGameAndDrawDateInAndScoredAtIsNotNull(String game, Collection<LocalDate> dates);
}
