package com.lotto.common.repository;

import com.lotto.common.entity.AiStatus;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;

public interface AiStatusRepository extends JpaRepository<AiStatus, Byte> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<AiStatus> findAiStatusById(Byte id);
}
