package com.lotto.common.repository;

import com.lotto.common.entity.Strategy;

import org.springframework.data.jpa.repository.JpaRepository;

public interface StrategyRepository extends JpaRepository<Strategy, Long> {
}
