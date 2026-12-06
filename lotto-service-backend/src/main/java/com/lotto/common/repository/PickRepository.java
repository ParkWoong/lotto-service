package com.lotto.common.repository;

import com.lotto.common.entity.Pick;

import org.springframework.data.jpa.repository.JpaRepository;

public interface PickRepository extends JpaRepository<Pick, Long> {
}
