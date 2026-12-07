package com.lotto.common.repository;

import com.lotto.common.entity.Draw;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;

public interface DrawRepository extends JpaRepository<Draw, Long> {

    List<Draw> findByGame(String game);

    boolean existsByGame(String game);

    boolean existsByGameAndDrawDate(String game, LocalDate drawDate);

    Optional<Draw> findByGameAndDrawDate(String game, LocalDate drawDate);

    Optional<Draw> findByGameAndDrawNo(String game, Integer drawNo);

    Optional<Draw> findFirstByGameAndDrawNoIsNotNullOrderByDrawNoDesc(String game);

    Optional<Draw> findFirstByGameOrderByDrawDateDesc(String game);

    Optional<DrawDate> findFirstByGameAndDrawDateLessThanOrderByDrawDateDesc(String game, LocalDate drawDate);

    Optional<DrawDate> findFirstByGameAndDrawDateGreaterThanOrderByDrawDateAsc(String game, LocalDate drawDate);

    List<DrawDate> findByGameOrderByDrawDateDesc(String game);

    List<Draw> findByGameAndGradedAtIsNotNullOrderByDrawDateDesc(String game, Limit limit);

    Optional<Draw> findFirstByGameAndGradedAtIsNotNullAndDrawDateBetweenOrderByDrawDateDesc(
            String game, LocalDate eraStart, LocalDate through);

    List<Draw> findByGameAndGradedAtIsNotNullAndDrawDateBetweenOrderByDrawDateDesc(
            String game, LocalDate eraStart, LocalDate through);

    List<Draw> findByGradedAtIsNullOrderByIdAsc();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Draw> findDrawByIdAndGradedAtIsNull(Long id);

    List<Draw> findByGameAndDrawDateGreaterThanEqualAndDrawDateLessThanOrderByDrawDateDesc(
            String game, LocalDate eraStart, LocalDate targetDate);

    List<Draw> findByGameAndDrawDateLessThanAndGradedAtIsNotNullOrderByDrawDateDesc(
            String game, LocalDate targetDate, Limit limit);

    interface DrawDate {

        LocalDate getDrawDate();
    }
}
