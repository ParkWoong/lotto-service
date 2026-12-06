package com.lotto.common.repository;

import com.lotto.common.entity.Pick;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PickRepository extends JpaRepository<Pick, Long> {

    List<Pick> findByGameAndDrawDate(String game, LocalDate drawDate);

    List<Pick> findByStrategyIdAndAlgorithmOrderByIdAsc(Long strategyId, String algorithm);

    int countByStrategyIdAndAlgorithm(Long strategyId, String algorithm);

    @Modifying
    @Query(name = "Pick.deleteExpiredGraded")
    int deleteExpiredGraded(@Param("retainedAlgorithm") String retainedAlgorithm, @Param("cutoff") LocalDateTime cutoff);
}
