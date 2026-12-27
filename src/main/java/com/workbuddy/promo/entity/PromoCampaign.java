package com.workbuddy.promo.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** 推广计划：一次投放活动的统一落地页内容与目标，可一键分发到多个渠道 */
@Entity
@Table(name = "promo_campaign")
public class PromoCampaign {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    /** 落地页主标题 */
    @Column(length = 200)
    private String title;

    /** 落地页副标题 */
    @Column(length = 300)
    private String subtitle;

    /** 活动说明（落地页正文，可换行） */
    @Column(length = 1000)
    private String description;

    /** 按钮文案 */
    @Column(length = 50)
    private String ctaText = "立即提交";

    /** 统一跳转目标；留空则走系统落地页 */
    @Column(length = 500)
    private String targetUrl;

    /** ACTIVE / PAUSED */
    @Column(length = 16)
    private String status = "ACTIVE";

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    @PrePersist
    public void prePersist() {
        LocalDateTime now = LocalDateTime.now();
        if (createdAt == null) createdAt = now;
        if (updatedAt == null) updatedAt = now;
        if (status == null || status.isBlank()) status = "ACTIVE";
    }

    @PreUpdate
    public void preUpdate() { updatedAt = LocalDateTime.now(); }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getSubtitle() { return subtitle; }
    public void setSubtitle(String subtitle) { this.subtitle = subtitle; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getCtaText() { return ctaText; }
    public void setCtaText(String ctaText) { this.ctaText = ctaText; }
    public String getTargetUrl() { return targetUrl; }
    public void setTargetUrl(String targetUrl) { this.targetUrl = targetUrl; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
