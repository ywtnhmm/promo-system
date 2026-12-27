package com.workbuddy.promo.repository;

import com.workbuddy.promo.entity.PromoChannel;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PromoChannelRepository extends JpaRepository<PromoChannel, Long> {
    Optional<PromoChannel> findByCode(String code);
    boolean existsByCode(String code);
    List<PromoChannel> findAllByOrderByIdDesc();
}
