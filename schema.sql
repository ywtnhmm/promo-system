-- 独立获客系统数据库 DDL（数据库 promo_system；JPA ddl-auto=update 也会自动建表/加列）
CREATE TABLE IF NOT EXISTS promo_campaign (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  name VARCHAR(100) NOT NULL,
  title VARCHAR(200),
  subtitle VARCHAR(300),
  description VARCHAR(1000),
  cta_text VARCHAR(50) DEFAULT '立即提交',
  target_url VARCHAR(500),
  status VARCHAR(16) DEFAULT 'ACTIVE',
  created_at DATETIME,
  updated_at DATETIME
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS promo_channel (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  code VARCHAR(32) NOT NULL,
  name VARCHAR(100) NOT NULL,
  platform VARCHAR(32),
  note VARCHAR(255),
  spend DOUBLE DEFAULT 0,
  target_url VARCHAR(500),
  campaign_id BIGINT,
  copy_text VARCHAR(2000),
  created_at DATETIME,
  updated_at DATETIME,
  UNIQUE KEY idx_promo_channel_code (code),
  INDEX idx_promo_channel_campaign (campaign_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS promo_event (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  channel_code VARCHAR(32) NOT NULL,
  event_type VARCHAR(16) NOT NULL,
  lead_id BIGINT,
  created_at DATETIME,
  INDEX idx_promo_event_channel (channel_code),
  INDEX idx_promo_event_lead (lead_id),
  INDEX idx_promo_event_created (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS promo_lead (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  channel_code VARCHAR(32) NOT NULL,
  name VARCHAR(50) NOT NULL,
  contact VARCHAR(100) NOT NULL,
  note VARCHAR(500),
  status VARCHAR(16) NOT NULL DEFAULT 'NEW',
  created_at DATETIME,
  updated_at DATETIME,
  INDEX idx_promo_lead_channel (channel_code),
  INDEX idx_promo_lead_created (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
