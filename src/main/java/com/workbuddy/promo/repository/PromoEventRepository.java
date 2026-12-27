package com.workbuddy.promo.repository;

import com.workbuddy.promo.entity.PromoEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

public interface PromoEventRepository extends JpaRepository<PromoEvent, Long> {
    List<PromoEvent> findByCreatedAtAfter(LocalDateTime since);
    List<PromoEvent> findByChannelCodeAndCreatedAtAfter(String channelCode, LocalDateTime since);
}
