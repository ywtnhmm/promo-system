package com.workbuddy.promo.repository;

import com.workbuddy.promo.entity.PromoCampaign;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PromoCampaignRepository extends JpaRepository<PromoCampaign, Long> {
    List<PromoCampaign> findAllByOrderByIdDesc();
}
