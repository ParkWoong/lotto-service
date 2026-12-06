package com.lotto.common.repository;

import com.lotto.common.entity.Draw;

import org.springframework.data.jpa.repository.JpaRepository;

public interface DrawRepository extends JpaRepository<Draw, Long> {
}
