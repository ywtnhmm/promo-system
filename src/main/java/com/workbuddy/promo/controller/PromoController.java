package com.workbuddy.promo.controller;

import com.workbuddy.promo.service.PromoService;
import com.workbuddy.promo.util.ApiResponse;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
public class PromoController {
    private final PromoService promo;

    public PromoController(PromoService promo) {
        this.promo = promo;
    }

    // ---------- 管理端（需 ADMIN，见 SecurityConfig /api/admin/**） ----------

    @GetMapping("/api/admin/promo/overview")
    public Map<String, Object> overview(@RequestParam(defaultValue = "7") int days) {
        return ApiResponse.ok(promo.overview(days));
    }

    @GetMapping("/api/admin/promo/platforms")
    public Map<String, Object> platforms() {
        return ApiResponse.ok(promo.platforms());
    }

    @GetMapping("/api/admin/promo/channels")
    public Map<String, Object> channels(@RequestParam(defaultValue = "30") int days) {
        return ApiResponse.ok(promo.listChannels(days));
    }

    @PostMapping("/api/admin/promo/channels")
    public Map<String, Object> createChannel(@RequestBody Map<String, Object> body) {
        return ApiResponse.ok(promo.createChannel(body));
    }

    @PutMapping("/api/admin/promo/channels/{id}")
    public Map<String, Object> updateChannel(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        return ApiResponse.ok(promo.updateChannel(id, body));
    }

    @DeleteMapping("/api/admin/promo/channels/{id}")
    public Map<String, Object> deleteChannel(@PathVariable Long id) {
        promo.deleteChannel(id);
        return ApiResponse.ok();
    }

    // ---------- 推广计划与多渠道分发 ----------

    @GetMapping("/api/admin/promo/campaigns")
    public Map<String, Object> campaigns(@RequestParam(defaultValue = "30") int days) {
        return ApiResponse.ok(promo.listCampaigns(days));
    }

    @PostMapping("/api/admin/promo/campaigns")
    public Map<String, Object> createCampaign(@RequestBody Map<String, Object> body) {
        return ApiResponse.ok(promo.createCampaign(body));
    }

    @PutMapping("/api/admin/promo/campaigns/{id}")
    public Map<String, Object> updateCampaign(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        return ApiResponse.ok(promo.updateCampaign(id, body));
    }

    @DeleteMapping("/api/admin/promo/campaigns/{id}")
    public Map<String, Object> deleteCampaign(@PathVariable Long id) {
        promo.deleteCampaign(id);
        return ApiResponse.ok();
    }

    @PostMapping("/api/admin/promo/campaigns/{id}/distribute")
    public Map<String, Object> distribute(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        List<Map<String, Object>> list = promo.distribute(id, body);
        return ApiResponse.ok(list);
    }

    // ---------- 线索 ----------

    @GetMapping("/api/admin/promo/leads")
    public Map<String, Object> leads(@RequestParam(defaultValue = "") String status,
                                     @RequestParam(defaultValue = "30") int days) {
        return ApiResponse.ok(promo.listLeads(status, days));
    }

    @PutMapping("/api/admin/promo/leads/{id}")
    public Map<String, Object> updateLead(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        return ApiResponse.ok(promo.updateLeadStatus(id, body.get("status") == null ? null : String.valueOf(body.get("status"))));
    }

    @DeleteMapping("/api/admin/promo/leads/{id}")
    public Map<String, Object> deleteLead(@PathVariable Long id) {
        promo.deleteLead(id);
        return ApiResponse.ok();
    }
}
