package com.lotto.common.repository;

import com.lotto.common.entity.Draw;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface DrawRepository extends JpaRepository<Draw, Long> {

    List<Draw> findByGame(String game);

    Optional<Draw> findByGameAndDrawDate(String game, LocalDate drawDate);

    Optional<Draw> findByGameAndDrawNo(String game, Integer drawNo);

    Optional<Draw> findFirstByGameOrderByDrawDateDesc(String game);
}
