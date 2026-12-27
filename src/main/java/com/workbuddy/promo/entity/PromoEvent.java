package com.workbuddy.promo.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** 推广事件：VISIT（访问短链/落地页）/ LEAD（留下线索）/ CONVERT（线索转化） */
@Entity
@Table(name = "promo_event", indexes = {
        @Index(name = "idx_promo_event_channel", columnList = "channelCode"),
        @Index(name = "idx_promo_event_lead", columnList = "leadId"),
        @Index(name = "idx_promo_event_created", columnList = "createdAt")
})
public class PromoEvent {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 32)
    private String channelCode;

    @Column(nullable = false, length = 16)
    private String eventType;

    private Long leadId;

    private LocalDateTime createdAt;

    @PrePersist
    public void prePersist() {
        if (createdAt == null) createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getChannelCode() { return channelCode; }
    public void setChannelCode(String channelCode) { this.channelCode = channelCode; }
    public String getEventType() { return eventType; }
    public void setEventType(String eventType) { this.eventType = eventType; }
    public Long getLeadId() { return leadId; }
    public void setLeadId(Long leadId) { this.leadId = leadId; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
