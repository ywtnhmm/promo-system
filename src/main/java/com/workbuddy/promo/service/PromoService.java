package com.workbuddy.promo.service;

import com.workbuddy.promo.entity.PromoChannel;
import com.workbuddy.promo.entity.PromoEvent;
import com.workbuddy.promo.entity.PromoLead;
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
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("MM-dd");
    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final SecureRandom RND = new SecureRandom();

    private final PromoChannelRepository channels;
    private final PromoEventRepository events;
    private final PromoLeadRepository leads;

    @Value("${promo.public-base-url:}")
    private String publicBaseUrl;

    public PromoService(PromoChannelRepository channels, PromoEventRepository events, PromoLeadRepository leads) {
        this.channels = channels;
        this.events = events;
        this.leads = leads;
    }

    // ---------- 渠道管理 ----------

    public List<Map<String, Object>> listChannels(int days) {
        LocalDateTime since = LocalDateTime.now().minusDays(Math.max(1, days));
        Map<String, long[]> counts = new HashMap<>();
        for (PromoEvent e : events.findByCreatedAtAfter(since)) {
            long[] c = counts.computeIfAbsent(e.getChannelCode(), k -> new long[3]);
            c[idx(e.getEventType())]++;
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (PromoChannel ch : channels.findAllByOrderByIdDesc()) {
            out.add(channelView(ch, counts.getOrDefault(ch.getCode(), new long[3])));
        }
        return out;
    }

    private int idx(String type) {
        return "VISIT".equals(type) ? 0 : "LEAD".equals(type) ? 1 : 2;
    }

    private String shortUrl(String code) {
        String base = publicBaseUrl == null ? "" : publicBaseUrl.trim();
        if (base.endsWith("/")) base = base.substring(0, base.length() - 1);
        return (base.isBlank() ? "" : base) + "/c/" + code;
    }

    private Map<String, Object> channelView(PromoChannel ch, long[] c) {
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
        m.put("targetUrl", ch.getTargetUrl());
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
        ch.setCode(generateCode());
        ch = channels.save(ch);
        return channelView(ch, new long[3]);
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
        ch = channels.save(ch);
        return channelView(ch, new long[3]);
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
        for (PromoChannel ch : channels.findAllByOrderByIdDesc()) {
            totalSpend += ch.getSpend() == null ? 0.0 : ch.getSpend();
            rows.add(channelView(ch, byChannel.getOrDefault(ch.getCode(), new long[3])));
        }
        rows.sort((a, b) -> Long.compare(((Number) b.get("lead")).longValue(), ((Number) a.get("lead")).longValue()));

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
        out.put("totalSpend", Math.round(totalSpend * 100.0) / 100.0);
        out.put("costPerLead", lead > 0 ? Math.round(totalSpend / lead * 100.0) / 100.0 : null);
        out.put("visitToLead", visit > 0 ? Math.round(lead * 1000.0 / visit) / 10.0 : 0.0);
        out.put("leadToConvert", lead > 0 ? Math.round(convert * 1000.0 / lead) / 10.0 : 0.0);
        out.put("rows", rows);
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
}
