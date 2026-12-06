package com.lotto.common.repository;

import com.lotto.common.entity.DrawPickStats;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DrawPickStatsRepository extends JpaRepository<DrawPickStats, Long> {

    List<DrawPickStats> findByGameAndDrawDate(String game, LocalDate drawDate);

    List<DrawPickStats> findByGameAndDrawDateIn(String game, Collection<LocalDate> dates);

    List<DrawPickStats> findByGameAndDrawDateInAndAlgorithm(
            String game, Collection<LocalDate> dates, String algorithm);

    @Modifying
    @Query(name = "DrawPickStats.deleteForDraw")
    int deleteForDraw(@Param("game") String game, @Param("drawDate") LocalDate drawDate);
}
