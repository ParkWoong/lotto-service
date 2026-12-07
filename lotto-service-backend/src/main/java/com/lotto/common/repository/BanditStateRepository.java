package com.lotto.common.repository;

import com.lotto.common.entity.BanditState;

import java.util.Optional;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

public interface BanditStateRepository extends JpaRepository<BanditState, String> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<BanditState> findBanditStateByGame(String game);
}
