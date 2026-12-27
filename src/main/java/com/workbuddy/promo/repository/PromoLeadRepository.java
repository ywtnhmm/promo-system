package com.workbuddy.promo.repository;

import com.workbuddy.promo.entity.PromoLead;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

public interface PromoLeadRepository extends JpaRepository<PromoLead, Long> {
    List<PromoLead> findByCreatedAtAfterOrderByIdDesc(LocalDateTime since);
    List<PromoLead> findByStatusAndCreatedAtAfterOrderByIdDesc(String status, LocalDateTime since);
}
