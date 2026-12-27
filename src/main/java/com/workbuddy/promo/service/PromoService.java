package com.workbuddy.promo.service;

import com.workbuddy.promo.entity.PromoCampaign;
import com.workbuddy.promo.entity.PromoChannel;
import com.workbuddy.promo.entity.PromoEvent;
import com.workbuddy.promo.entity.PromoLead;
import com.workbuddy.promo.repository.PromoCampaignRepository;
import com.workbuddy.promo.repository.PromoChannelRepository;
import com.workbuddy.promo.repository.PromoEventRepository;
import com.workbuddy.promo.repository.PromoLeadRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
public class PromoService {
    private static final String CODE_CHARS = "abcdefghjkmnpqrstuvwxyz23456789";
    private static final Set<String> LEAD_STATUS = Set.of("NEW", "FOLLOWING", "CONVERTED");
    private static final List<String> PLATFORMS = List.of("视频号", "抖音", "小红书", "朋友圈", "微信群", "公众号", "微博", "线下海报", "其他");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("MM-dd");
    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final SecureRandom RND = new SecureRandom();

    private final PromoChannelRepository channels;
    private final PromoEventRepository events;
    private final PromoLeadRepository leads;
    private final PromoCampaignRepository campaigns;

    @Value("${promo.public-base-url:}")
    private String publicBaseUrl;

    public PromoService(PromoChannelRepository channels, PromoEventRepository events,
                        PromoLeadRepository leads, PromoCampaignRepository campaigns) {
        this.channels = channels;
        this.events = events;
        this.leads = leads;
        this.campaigns = campaigns;
    }

    public List<String> platforms() { return PLATFORMS; }

    // ---------- 渠道管理 ----------

    public List<Map<String, Object>> listChannels(int days) {
        LocalDateTime since = LocalDateTime.now().minusDays(Math.max(1, days));
        Map<String, long[]> counts = countsByChannel(since);
        Map<Long, String> campaignNames = new HashMap<>();
        for (PromoCampaign c : campaigns.findAll()) campaignNames.put(c.getId(), c.getName());
        List<Map<String, Object>> out = new ArrayList<>();
        for (PromoChannel ch : channels.findAllByOrderByIdDesc()) {
            out.add(channelView(ch, counts.getOrDefault(ch.getCode(), new long[3]),
                    ch.getCampaignId() == null ? null : campaignNames.get(ch.getCampaignId())));
        }
        return out;
    }

    private Map<String, long[]> countsByChannel(LocalDateTime since) {
        Map<String, long[]> counts = new HashMap<>();
        for (PromoEvent e : events.findByCreatedAtAfter(since)) {
            long[] c = counts.computeIfAbsent(e.getChannelCode(), k -> new long[3]);
            c[idx(e.getEventType())]++;
        }
        return counts;
    }

    private int idx(String type) {
        return "VISIT".equals(type) ? 0 : "LEAD".equals(type) ? 1 : 2;
    }

    private String baseUrl() {
        String base = publicBaseUrl == null ? "" : publicBaseUrl.trim();
        if (base.endsWith("/")) base = base.substring(0, base.length() - 1);
        return base;
    }

    private String shortUrl(String code) {
        return baseUrl() + "/c/" + code;
    }

    private Map<String, Object> channelView(PromoChannel ch, long[] c, String campaignName) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", ch.getId());
        m.put("code", ch.getCode());
        m.put("name", ch.getName());
        m.put("platform", ch.getPlatform());
        m.put("note", ch.getNote());
        m.put("spend", ch.getSpend() == null ? 0.0 : ch.getSpend());
        m.put("visit", c[0]);
        m.put("lead", c[1]);
        m.put("convert", c[2]);
        double spend = ch.getSpend() == null ? 0.0 : ch.getSpend();
        m.put("costPerLead", c[1] > 0 ? Math.round(spend / c[1] * 100.0) / 100.0 : null);
        m.put("shortPath", "/c/" + ch.getCode());
        m.put("shortUrl", shortUrl(ch.getCode()));
        m.put("landingPath", "/l/" + ch.getCode());
        m.put("qrPath", "/qr/" + ch.getCode() + ".png");
        m.put("targetUrl", ch.getTargetUrl());
        m.put("campaignId", ch.getCampaignId());
        m.put("campaignName", campaignName);
        m.put("copyText", ch.getCopyText());
        m.put("createdAt", ch.getCreatedAt() == null ? null : ch.getCreatedAt().toString());
        return m;
    }

    @Transactional
    public Map<String, Object> createChannel(Map<String, Object> req) {
        String name = str(req.get("name"));
        if (name.isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "渠道名称不能为空");
        PromoChannel ch = new PromoChannel();
        ch.setName(name.length() > 100 ? name.substring(0, 100) : name);
        ch.setPlatform(str(req.get("platform")).isBlank() ? "其他" : str(req.get("platform")));
        ch.setNote(trim(str(req.get("note")), 255));
        ch.setSpend(num(req.get("spend")));
        ch.setTargetUrl(normalizeTarget(str(req.get("targetUrl"))));
        Long cid = longVal(req.get("campaignId"));
        PromoCampaign camp = cid == null ? null : campaigns.findById(cid).orElse(null);
        ch.setCampaignId(camp == null ? null : camp.getId());
        ch.setCode(generateCode());
        String copy = str(req.get("copyText"));
        ch.setCopyText(copy.isBlank() ? buildCopy(camp, ch) : trim(copy, 2000));
        ch = channels.save(ch);
        return channelView(ch, new long[3], camp == null ? null : camp.getName());
    }

    @Transactional
    public Map<String, Object> updateChannel(Long id, Map<String, Object> req) {
        PromoChannel ch = channels.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "渠道不存在"));
        if (req.containsKey("name")) {
            String name = str(req.get("name"));
            if (name.isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "渠道名称不能为空");
            ch.setName(name);
        }
        if (req.containsKey("platform")) ch.setPlatform(str(req.get("platform")).isBlank() ? "其他" : str(req.get("platform")));
        if (req.containsKey("note")) ch.setNote(trim(str(req.get("note")), 255));
        if (req.containsKey("spend")) ch.setSpend(num(req.get("spend")));
        if (req.containsKey("targetUrl")) ch.setTargetUrl(normalizeTarget(str(req.get("targetUrl"))));
        if (req.containsKey("copyText")) ch.setCopyText(trim(str(req.get("copyText")), 2000));
        ch = channels.save(ch);
        String campaignName = ch.getCampaignId() == null ? null
                : campaigns.findById(ch.getCampaignId()).map(PromoCampaign::getName).orElse(null);
        return channelView(ch, new long[3], campaignName);
    }

    @Transactional
    public void deleteChannel(Long id) {
        if (!channels.existsById(id)) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "渠道不存在");
        channels.deleteById(id);
    }

    private String normalizeTarget(String url) {
        String u = trim(url, 500);
        if (u.isBlank()) return null;
        if (!u.startsWith("http://") && !u.startsWith("https://") && !u.startsWith("/")) {
            u = "https://" + u;
        }
        return u;
    }

    private String generateCode() {
        for (int attempt = 0; attempt < 20; attempt++) {
            StringBuilder sb = new StringBuilder("p");
            for (int i = 0; i < 6; i++) sb.append(CODE_CHARS.charAt(RND.nextInt(CODE_CHARS.length())));
            String code = sb.toString();
            if (!channels.existsByCode(code)) return code;
        }
        throw new IllegalStateException("生成渠道码失败");
    }

    // ---------- 推广计划 ----------

    public List<Map<String, Object>> listCampaigns(int days) {
        LocalDateTime since = LocalDateTime.now().minusDays(Math.max(1, days));
        Map<String, long[]> counts = countsByChannel(since);
        Map<Long, List<PromoChannel>> byCampaign = new HashMap<>();
        for (PromoChannel ch : channels.findAllByOrderByIdDesc()) {
            if (ch.getCampaignId() != null) {
                byCampaign.computeIfAbsent(ch.getCampaignId(), k -> new ArrayList<>()).add(ch);
            }
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (PromoCampaign c : campaigns.findAllByOrderByIdDesc()) {
            List<PromoChannel> chs = byCampaign.getOrDefault(c.getId(), List.of());
            long visit = 0, lead = 0, convert = 0;
            double spend = 0;
            for (PromoChannel ch : chs) {
                long[] cc = counts.getOrDefault(ch.getCode(), new long[3]);
                visit += cc[0]; lead += cc[1]; convert += cc[2];
                spend += ch.getSpend() == null ? 0.0 : ch.getSpend();
            }
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", c.getId());
            m.put("name", c.getName());
            m.put("title", c.getTitle());
            m.put("subtitle", c.getSubtitle());
            m.put("description", c.getDescription());
            m.put("ctaText", c.getCtaText());
            m.put("targetUrl", c.getTargetUrl());
            m.put("status", c.getStatus());
            m.put("channelCount", chs.size());
            m.put("platforms", chs.stream().map(PromoChannel::getPlatform).distinct().toList());
            m.put("visit", visit);
            m.put("lead", lead);
            m.put("convert", convert);
            m.put("spend", Math.round(spend * 100.0) / 100.0);
            m.put("createdAt", c.getCreatedAt() == null ? null : c.getCreatedAt().toString());
            out.add(m);
        }
        return out;
    }

    @Transactional
    public Map<String, Object> createCampaign(Map<String, Object> req) {
        String name = str(req.get("name"));
        if (name.isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "计划名称不能为空");
        PromoCampaign c = new PromoCampaign();
        applyCampaign(c, req);
        c.setName(name.length() > 100 ? name.substring(0, 100) : name);
        if (c.getTitle() == null || c.getTitle().isBlank()) c.setTitle(name);
        c = campaigns.save(c);
        return campaignView(c);
    }

    @Transactional
    public Map<String, Object> updateCampaign(Long id, Map<String, Object> req) {
        PromoCampaign c = campaigns.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "推广计划不存在"));
        if (req.containsKey("name")) {
            String name = str(req.get("name"));
            if (name.isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "计划名称不能为空");
            c.setName(name.length() > 100 ? name.substring(0, 100) : name);
        }
        applyCampaign(c, req);
        c = campaigns.save(c);
        return campaignView(c);
    }

    private void applyCampaign(PromoCampaign c, Map<String, Object> req) {
        if (req.containsKey("title")) c.setTitle(trim(str(req.get("title")), 200));
        if (req.containsKey("subtitle")) c.setSubtitle(trim(str(req.get("subtitle")), 300));
        if (req.containsKey("description")) c.setDescription(trim(str(req.get("description")), 1000));
        if (req.containsKey("ctaText")) {
            String cta = trim(str(req.get("ctaText")), 50);
            c.setCtaText(cta.isBlank() ? "立即提交" : cta);
        }
        if (req.containsKey("targetUrl")) c.setTargetUrl(normalizeTarget(str(req.get("targetUrl"))));
        if (req.containsKey("status")) {
            String st = str(req.get("status")).toUpperCase();
            c.setStatus("PAUSED".equals(st) ? "PAUSED" : "ACTIVE");
        }
    }

    private Map<String, Object> campaignView(PromoCampaign c) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", c.getId());
        m.put("name", c.getName());
        m.put("title", c.getTitle());
        m.put("subtitle", c.getSubtitle());
        m.put("description", c.getDescription());
        m.put("ctaText", c.getCtaText());
        m.put("targetUrl", c.getTargetUrl());
        m.put("status", c.getStatus());
        m.put("createdAt", c.getCreatedAt() == null ? null : c.getCreatedAt().toString());
        return m;
    }

    @Transactional
    public void deleteCampaign(Long id) {
        PromoCampaign c = campaigns.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "推广计划不存在"));
        for (PromoChannel ch : channels.findAll()) {
            if (id.equals(ch.getCampaignId())) {
                ch.setCampaignId(null);
                channels.save(ch);
            }
        }
        campaigns.deleteById(c.getId());
    }

    /** 一键多渠道分发：为计划在所选平台各建一个渠道，生成专属短链、二维码与平台化文案 */
    @Transactional
    public List<Map<String, Object>> distribute(Long campaignId, Map<String, Object> req) {
        PromoCampaign camp = campaigns.findById(campaignId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "推广计划不存在"));
        List<String> chosen = new ArrayList<>();
        Object plats = req.get("platforms");
        if (plats instanceof Collection<?> col) {
            for (Object o : col) {
                String p = str(o);
                if (!p.isBlank() && !chosen.contains(p)) chosen.add(p);
            }
        }
        if (chosen.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "请至少选择一个推广平台");
        double spend = num(req.get("spend"));
        double per = chosen.size() > 0 ? Math.round(spend / chosen.size() * 100.0) / 100.0 : 0.0;

        List<Map<String, Object>> out = new ArrayList<>();
        for (String platform : chosen) {
            PromoChannel ch = new PromoChannel();
            String baseName = camp.getName().length() > 80 ? camp.getName().substring(0, 80) : camp.getName();
            ch.setName(baseName + "·" + platform);
            ch.setPlatform(platform);
            ch.setCampaignId(camp.getId());
            ch.setSpend(per);
            ch.setTargetUrl(camp.getTargetUrl());
            ch.setNote("由推广计划「" + camp.getName() + "」分发");
            ch.setCode(generateCode());
            ch.setCopyText(buildCopy(camp, ch));
            ch = channels.save(ch);
            out.add(channelView(ch, new long[3], camp.getName()));
        }
        return out;
    }

    /** 按平台生成适配的推广文案（含短链与话题标签） */
    private String buildCopy(PromoCampaign camp, PromoChannel ch) {
        String title = camp != null && camp.getTitle() != null && !camp.getTitle().isBlank() ? camp.getTitle() : ch.getName();
        String subtitle = camp == null || camp.getSubtitle() == null ? "" : camp.getSubtitle();
        String desc = camp == null || camp.getDescription() == null ? "" : camp.getDescription();
        String cta = camp == null || camp.getCtaText() == null || camp.getCtaText().isBlank() ? "立即提交" : camp.getCtaText();
        String link = shortUrl(ch.getCode());
        String platform = ch.getPlatform() == null ? "其他" : ch.getPlatform();
        String name = ch.getName();
        String tags = "#同城活动 #周末去哪儿 #活动招募";
        return switch (platform) {
            case "视频号" -> "【" + title + "】" + subtitle + "\n" + cta + "：" + link + "\n" + tags;
            case "抖音" -> title + "｜" + subtitle + "\n" + cta + "：" + link + "\n" + tags;
            case "小红书" -> "标题：" + title + "\n正文：" + subtitle + (desc.isBlank() ? "" : "\n" + desc) + "\n" + cta + "：" + link + "\n#同城活动 #周末好去处 #活动推荐";
            case "朋友圈" -> title + (subtitle.isBlank() ? "" : "，" + subtitle) + "。" + cta + "：" + link;
            case "微信群" -> "📣 " + title + "\n" + (subtitle.isBlank() ? "" : subtitle + "\n") + cta + "：" + link;
            case "公众号" -> title + "｜" + subtitle + "\n阅读原文" + cta + "：" + link;
            case "微博" -> title + " " + subtitle + " " + cta + "：" + link + " #同城活动#";
            case "线下海报" -> title + "\n" + subtitle + "\n扫码" + cta + "：" + link;
            default -> title + (subtitle.isBlank() ? "" : "\n" + subtitle) + "\n" + cta + "：" + link;
        };
    }

    // ---------- 公开访问与线索 ----------

    public Map<String, Object> publicChannel(String code) {
        Map<String, Object> m = new LinkedHashMap<>();
        PromoChannel ch = code == null ? null : channels.findByCode(code.trim()).orElse(null);
        if (ch == null) {
            m.put("valid", false);
            return m;
        }
        m.put("valid", true);
        m.put("code", ch.getCode());
        m.put("name", ch.getName());
        m.put("channelName", ch.getName());
        PromoCampaign camp = ch.getCampaignId() == null ? null : campaigns.findById(ch.getCampaignId()).orElse(null);
        if (camp != null) {
            m.put("title", camp.getTitle());
            m.put("subtitle", camp.getSubtitle());
            m.put("description", camp.getDescription());
            m.put("ctaText", camp.getCtaText());
        }
        return m;
    }

    /** 记录一次短链/落地页访问；返回渠道（不存在返回 null） */
    @Transactional
    public PromoChannel trackVisit(String code) {
        if (code == null || code.isBlank()) return null;
        PromoChannel ch = channels.findByCode(code.trim()).orElse(null);
        if (ch == null) return null;
        PromoEvent e = new PromoEvent();
        e.setChannelCode(ch.getCode());
        e.setEventType("VISIT");
        events.save(e);
        return ch;
    }

    @Transactional
    public Map<String, Object> createLead(Map<String, Object> req) {
        String code = str(req.get("code"));
        String name = trim(str(req.get("name")), 50);
        String contact = trim(str(req.get("contact")), 100);
        String note = trim(str(req.get("note")), 500);
        if (code.isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "缺少渠道码");
        if (name.isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "请填写称呼");
        if (contact.isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "请填写联系方式");
        PromoChannel ch = channels.findByCode(code).orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "链接无效"));
        PromoLead lead = new PromoLead();
        lead.setChannelCode(ch.getCode());
        lead.setName(name);
        lead.setContact(contact);
        lead.setNote(note);
        lead.setStatus("NEW");
        lead = leads.save(lead);

        PromoEvent e = new PromoEvent();
        e.setChannelCode(ch.getCode());
        e.setEventType("LEAD");
        e.setLeadId(lead.getId());
        events.save(e);

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", lead.getId());
        return m;
    }

    public List<Map<String, Object>> listLeads(String status, int days) {
        LocalDateTime since = LocalDateTime.now().minusDays(Math.max(1, Math.min(days, 365)));
        String st = status == null ? "" : status.trim().toUpperCase();
        List<PromoLead> list = LEAD_STATUS.contains(st)
                ? leads.findByStatusAndCreatedAtAfterOrderByIdDesc(st, since)
                : leads.findByCreatedAtAfterOrderByIdDesc(since);
        Map<String, String> names = new HashMap<>();
        for (PromoChannel ch : channels.findAll()) names.put(ch.getCode(), ch.getName());
        List<Map<String, Object>> out = new ArrayList<>();
        for (PromoLead l : list) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", l.getId());
            m.put("channelCode", l.getChannelCode());
            m.put("channelName", names.getOrDefault(l.getChannelCode(), l.getChannelCode()));
            m.put("name", l.getName());
            m.put("contact", l.getContact());
            m.put("note", l.getNote());
            m.put("status", l.getStatus());
            m.put("createdAt", l.getCreatedAt() == null ? null : l.getCreatedAt().format(TS));
            out.add(m);
        }
        return out;
    }

    @Transactional
    public Map<String, Object> updateLeadStatus(Long id, String status) {
        String st = status == null ? "" : status.trim().toUpperCase();
        if (!LEAD_STATUS.contains(st)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "未知线索状态");
        PromoLead lead = leads.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "线索不存在"));
        boolean newlyConverted = "CONVERTED".equals(st) && !"CONVERTED".equals(lead.getStatus());
        lead.setStatus(st);
        lead = leads.save(lead);
        if (newlyConverted) {
            PromoEvent e = new PromoEvent();
            e.setChannelCode(lead.getChannelCode());
            e.setEventType("CONVERT");
            e.setLeadId(lead.getId());
            events.save(e);
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", lead.getId());
        m.put("status", lead.getStatus());
        return m;
    }

    @Transactional
    public void deleteLead(Long id) {
        if (!leads.existsById(id)) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "线索不存在");
        leads.deleteById(id);
    }

    // ---------- 数据看板 ----------

    public Map<String, Object> overview(int days) {
        int d = Math.max(1, Math.min(days, 180));
        LocalDateTime since = LocalDateTime.now().minusDays(d);
        List<PromoEvent> list = events.findByCreatedAtAfter(since);

        long visit = 0, lead = 0, convert = 0;
        Map<String, long[]> byChannel = new HashMap<>();
        Map<String, long[]> byDay = new LinkedHashMap<>();
        for (int i = d - 1; i >= 0; i--) {
            byDay.put(LocalDate.now().minusDays(i).format(DAY), new long[3]);
        }
        for (PromoEvent e : list) {
            int idx = idx(e.getEventType());
            if (idx == 0) visit++; else if (idx == 1) lead++; else convert++;
            long[] c = byChannel.computeIfAbsent(e.getChannelCode(), k -> new long[3]);
            c[idx]++;
            if (e.getCreatedAt() != null) {
                long[] day = byDay.get(e.getCreatedAt().format(DAY));
                if (day != null) day[idx]++;
            }
        }

        double totalSpend = 0;
        List<Map<String, Object>> rows = new ArrayList<>();
        Map<String, long[]> byPlatformCounts = new HashMap<>();
        Map<String, Double> byPlatformSpend = new HashMap<>();
        for (PromoChannel ch : channels.findAllByOrderByIdDesc()) {
            long[] cc = byChannel.getOrDefault(ch.getCode(), new long[3]);
            double spend = ch.getSpend() == null ? 0.0 : ch.getSpend();
            totalSpend += spend;
            rows.add(channelView(ch, cc, null));
            String p = ch.getPlatform() == null || ch.getPlatform().isBlank() ? "其他" : ch.getPlatform();
            long[] pc = byPlatformCounts.computeIfAbsent(p, k -> new long[4]);
            pc[0] += cc[0]; pc[1] += cc[1]; pc[2] += cc[2]; pc[3] += 1;
            byPlatformSpend.merge(p, spend, Double::sum);
        }
        rows.sort((a, b) -> Long.compare(((Number) b.get("lead")).longValue(), ((Number) a.get("lead")).longValue()));

        List<Map<String, Object>> platforms = new ArrayList<>();
        for (Map.Entry<String, long[]> en : byPlatformCounts.entrySet()) {
            long[] pc = en.getValue();
            double sp = byPlatformSpend.getOrDefault(en.getKey(), 0.0);
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("platform", en.getKey());
            m.put("channels", pc[3]);
            m.put("visit", pc[0]);
            m.put("lead", pc[1]);
            m.put("convert", pc[2]);
            m.put("spend", Math.round(sp * 100.0) / 100.0);
            m.put("costPerLead", pc[1] > 0 ? Math.round(sp / pc[1] * 100.0) / 100.0 : null);
            m.put("visitToLead", pc[0] > 0 ? Math.round(pc[1] * 1000.0 / pc[0]) / 10.0 : 0.0);
            platforms.add(m);
        }
        platforms.sort((a, b) -> Long.compare(((Number) b.get("lead")).longValue(), ((Number) a.get("lead")).longValue()));

        List<Map<String, Object>> daily = new ArrayList<>();
        for (Map.Entry<String, long[]> en : byDay.entrySet()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("date", en.getKey());
            m.put("visit", en.getValue()[0]);
            m.put("lead", en.getValue()[1]);
            m.put("convert", en.getValue()[2]);
            daily.add(m);
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("days", d);
        out.put("visit", visit);
        out.put("lead", lead);
        out.put("convert", convert);
        out.put("channels", channels.count());
        out.put("campaigns", campaigns.count());
        out.put("totalSpend", Math.round(totalSpend * 100.0) / 100.0);
        out.put("costPerLead", lead > 0 ? Math.round(totalSpend / lead * 100.0) / 100.0 : null);
        out.put("visitToLead", visit > 0 ? Math.round(lead * 1000.0 / visit) / 10.0 : 0.0);
        out.put("leadToConvert", lead > 0 ? Math.round(convert * 1000.0 / lead) / 10.0 : 0.0);
        out.put("rows", rows);
        out.put("platforms", platforms);
        out.put("daily", daily);
        return out;
    }

    // ---------- 工具 ----------

    private static String str(Object o) { return o == null ? "" : String.valueOf(o).trim(); }

    private static String trim(String s, int max) { return s == null ? "" : (s.length() > max ? s.substring(0, max) : s); }

    private static double num(Object o) {
        if (o == null) return 0.0;
        try { return Math.max(0.0, Double.parseDouble(String.valueOf(o))); } catch (Exception e) { return 0.0; }
    }

    private static Long longVal(Object o) {
        if (o == null || String.valueOf(o).isBlank()) return null;
        try { return Long.valueOf(String.valueOf(o)); } catch (Exception e) { return null; }
    }
}
