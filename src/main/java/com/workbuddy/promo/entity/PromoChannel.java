package com.workbuddy.promo.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** 推广渠道：每个渠道对应一个可追踪的短码（短链 /c/{code}、落地页 /l/{code}、二维码 /qr/{code}.png） */
@Entity
@Table(name = "promo_channel", indexes = {
        @Index(name = "idx_promo_channel_code", columnList = "code", unique = true),
        @Index(name = "idx_promo_channel_campaign", columnList = "campaignId")
})
public class PromoChannel {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 32, unique = true)
    private String code;

    @Column(nullable = false, length = 100)
    private String name;

    /** 视频号 / 抖音 / 小红书 / 朋友圈 / 微信群 / 公众号 / 微博 / 线下海报 / 其他 */
    @Column(length = 32)
    private String platform;

    @Column(length = 255)
    private String note;

    /** 该渠道累计投放花费（元） */
    private Double spend = 0.0;

    /** 该渠道短链的跳转目标；留空则使用系统默认目标或落地页 */
    @Column(length = 500)
    private String targetUrl;

    /** 所属推广计划（可空：手动创建的渠道不归属计划） */
    private Long campaignId;

    /** 该渠道专属推广文案（按平台生成，可编辑） */
    @Column(length = 2000)
    private String copyText;

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    @PrePersist
    public void prePersist() {
        LocalDateTime now = LocalDateTime.now();
        if (createdAt == null) createdAt = now;
        if (updatedAt == null) updatedAt = now;
        if (spend == null) spend = 0.0;
    }

    @PreUpdate
    public void preUpdate() { updatedAt = LocalDateTime.now(); }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getPlatform() { return platform; }
    public void setPlatform(String platform) { this.platform = platform; }
    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }
    public Double getSpend() { return spend; }
    public void setSpend(Double spend) { this.spend = spend; }
    public String getTargetUrl() { return targetUrl; }
    public void setTargetUrl(String targetUrl) { this.targetUrl = targetUrl; }
    public Long getCampaignId() { return campaignId; }
    public void setCampaignId(Long campaignId) { this.campaignId = campaignId; }
    public String getCopyText() { return copyText; }
    public void setCopyText(String copyText) { this.copyText = copyText; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
