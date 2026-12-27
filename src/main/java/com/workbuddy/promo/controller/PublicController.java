package com.workbuddy.promo.controller;

import com.workbuddy.promo.entity.PromoChannel;
import com.workbuddy.promo.service.PromoService;
import com.workbuddy.promo.util.ApiResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.net.URI;
import java.util.Map;

/** 公开入口：推广短链 /c/{code}、落地页 /l/{code}、落地页数据接口 */
@RestController
public class PublicController {
    private final PromoService promo;

    @Value("${promo.default-target-url:}")
    private String defaultTargetUrl;

    public PublicController(PromoService promo) {
        this.promo = promo;
    }

    /** 推广短链：记录一次访问，然后 302 跳转到渠道目标（未配置则跳到系统落地页） */
    @GetMapping("/c/{code}")
    public ResponseEntity<Void> shortLink(@PathVariable String code) {
        PromoChannel ch = promo.trackVisit(code);
        String target;
        if (ch != null && ch.getTargetUrl() != null && !ch.getTargetUrl().isBlank()) {
            target = ch.getTargetUrl().trim();
        } else if (defaultTargetUrl != null && !defaultTargetUrl.isBlank()) {
            target = defaultTargetUrl.trim();
        } else {
            target = "/l/" + code;
        }
        return ResponseEntity.status(HttpStatus.FOUND).location(URI.create(target)).build();
    }

    /** 系统自带落地页（静态页，通过路径里的 code 识别渠道） */
    @GetMapping("/l/{code}")
    public String landing() {
        return "forward:/landing.html";
    }

    @GetMapping("/api/public/channel/{code}")
    public Map<String, Object> channel(@PathVariable String code) {
        return ApiResponse.ok(promo.publicChannel(code));
    }

    @PostMapping("/api/public/lead")
    public Map<String, Object> lead(@RequestBody Map<String, Object> body) {
        return ApiResponse.ok(promo.createLead(body));
    }
}
