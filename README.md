# 短视频获客系统（promo-system）

独立部署的短视频获客 / 精准推广系统：推广短链 → 落地页留资 → 线索管理 → 转化统计，配套短视频脚本生成与内容日历。
与任何业务 App 零耦合：自有数据库、自有账号体系、自有部署，不依赖其他系统。

## 功能

- **推广计划（多渠道分发）**：创建一次活动（名称、落地页标题/副标题/说明、按钮文案、跳转目标），一键分发到视频号、抖音、小红书、朋友圈、微信群、公众号、微博、线下海报等平台，每个平台自动生成专属渠道、短链、二维码和适配该平台的推广文案
- **推广短链**：每个渠道生成 `短链 /c/{code}`、`落地页 /l/{code}`、`二维码 /qr/{code}.png`；短链先记一次访问再 302 跳转（渠道/计划可配置跳转链接，否则跳到系统自带落地页）
- **落地页留资**：访客在 `/l/{code}` 填写称呼 + 联系方式 + 备注，自动进入线索池并按渠道归因；落地页文案随推广计划自动变化
- **线索管理**：新线索 / 跟进中 / 已转化，标记已转化后计入渠道转化数
- **数据看板**：访问 → 留资 → 转化漏斗、每日趋势、**平台效果对比**、渠道排行、花费与单个线索成本（近 7/30/90 天）
- **内容工坊**：按城市 / 活动 / 地点生成 3 套短视频脚本（痛点反转、同城清单、招募式），含分镜表、标题、封面文案、话题标签
- **内容日历**：排期与状态流转（待拍 → 待发 → 已发），浏览器本地保存
- **渠道二维码**：服务端生成 PNG 二维码（ZXing），可直接下载打印用于海报 / 线下物料

## 技术栈

Spring Boot 3.3.7 · Java 21 · Spring Security（HTTP Basic）· Spring Data JPA · MySQL 8 · 原生 HTML/CSS/JS

## 目录

```
promo-system/
├── src/main/java/com/workbuddy/promo/
│   ├── config/        SecurityConfig、WebConfig
│   ├── controller/    PromoController（管理端）、PublicController（短链/落地页/留资）、HealthController
│   ├── entity/        PromoChannel、PromoEvent、PromoLead
│   ├── repository/    JPA Repositories
│   └── service/       PromoService
├── src/main/resources/
│   ├── application.yml
│   └── static/        index.html（工作台）、promo.js、promo.css、landing.html（落地页）
├── schema.sql         独立库 promo_system 的 DDL
├── Dockerfile
└── docker-compose.yml
```

## 环境变量

| 变量 | 说明 | 默认值 |
| --- | --- | --- |
| `PORT` | 服务端口 | `8081`（容器内 `80`） |
| `MYSQL_HOST` / `MYSQL_PORT` / `MYSQL_DB` / `MYSQL_USER` / `MYSQL_PASSWORD` | 独立数据库连接 | `localhost` / `3306` / `promo_system` / `root` / `root` |
| `PROMO_ADMIN_USER` / `PROMO_ADMIN_PASSWORD` | 工作台管理员账号密码 | `admin` / `Promo@2026` |
| `PROMO_PUBLIC_BASE_URL` | 对外访问地址，用于生成完整短链 | 空（前端用当前域名拼接） |
| `PROMO_DEFAULT_TARGET_URL` | 短链默认跳转目标；留空则跳到自带落地页 | 空 |
| `SPRING_JPA_HIBERNATE_DDL_AUTO` | 表结构自动维护 | `update` |

## 本地运行

```bash
# 用 H2 内存库快速体验（无需 MySQL）
PORT=8081 SPRING_DATASOURCE_URL="jdbc:h2:mem:promo;MODE=MySQL;DB_CLOSE_DELAY=-1" \
  SPRING_DATASOURCE_DRIVER_CLASS_NAME=org.h2.Driver SPRING_DATASOURCE_USERNAME=sa SPRING_DATASOURCE_PASSWORD= \
  java -jar target/promo-system-1.0.0.jar

# 或连接 MySQL
MYSQL_HOST=127.0.0.1 MYSQL_DB=promo_system MYSQL_USER=promo MYSQL_PASSWORD=*** \
  java -jar target/promo-system-1.0.0.jar
```

构建：`mvn -DskipTests package`

## 部署（Docker Compose）

```bash
# 服务器上
mkdir -p /opt/promo-system && cd /opt/promo-system
# 放入 app.jar、Dockerfile、docker-compose.yml、.env
docker compose up -d --build
```

当前线上部署：`http://59.110.69.165/`（阿里云服务器 `/opt/promo-system`，容器 `promo-system`，监听 80 端口，数据库 `promo_system`）。

## 接口

公开：

- `GET /c/{code}` 推广短链：记录访问并 302 跳转
- `GET /l/{code}` 落地页
- `GET /qr/{code}.png` 渠道短链二维码（PNG）
- `GET /api/public/channel/{code}` 落地页读取渠道与计划文案
- `POST /api/public/lead` 提交线索 `{code, name, contact, note}`
- `GET /api/health` 健康检查

管理端（HTTP Basic，`/api/admin/**`）：

- `GET /api/admin/promo/overview?days=7` 漏斗总览（含 `platforms` 平台对比）
- `GET /api/admin/promo/platforms` 支持的平台列表
- `GET /api/admin/promo/campaigns?days=30` 推广计划列表（含各计划渠道数/访问/留资/转化/花费）
- `POST /api/admin/promo/campaigns` 新建计划 `{name, title, subtitle, description, ctaText, targetUrl}`
- `PUT /api/admin/promo/campaigns/{id}` 修改计划
- `DELETE /api/admin/promo/campaigns/{id}` 删除计划（旗下渠道保留并脱离计划）
- `POST /api/admin/promo/campaigns/{id}/distribute` 多渠道分发 `{platforms: ["视频号","抖音",...], spend}`
- `GET /api/admin/promo/channels?days=30` 渠道列表（含访问/留资/转化/花费/短链/二维码/推广文案）
- `POST /api/admin/promo/channels` 新建渠道 `{name, platform, spend, note, targetUrl, campaignId, copyText}`
- `PUT /api/admin/promo/channels/{id}` 修改渠道（可改花费、文案等）
- `DELETE /api/admin/promo/channels/{id}` 删除渠道
- `GET /api/admin/promo/leads?status=&days=30` 线索列表
- `PUT /api/admin/promo/leads/{id}` 修改线索状态 `{status: NEW|FOLLOWING|CONVERTED}`
- `DELETE /api/admin/promo/leads/{id}` 删除线索
