package com.lotto.common.repository;

import com.lotto.common.entity.BanditArm;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface BanditArmRepository extends JpaRepository<BanditArm, Long> {

    List<BanditArm> findByGameOrderByColdWeightAscHotWeightAscRecentWindowAsc(String game);

    void deleteByGame(String game);
}
