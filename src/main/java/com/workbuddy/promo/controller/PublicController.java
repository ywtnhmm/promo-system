package com.workbuddy.promo.controller;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import com.workbuddy.promo.entity.PromoChannel;
import com.workbuddy.promo.repository.PromoChannelRepository;
import com.workbuddy.promo.service.PromoService;
import com.workbuddy.promo.util.ApiResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.util.Map;

/** 公开入口：推广短链 /c/{code}、落地页 /l/{code}、二维码 /qr/{code}.png、落地页数据接口 */
@RestController
public class PublicController {
    private final PromoService promo;
    private final PromoChannelRepository channels;

    @Value("${promo.default-target-url:}")
    private String defaultTargetUrl;

    @Value("${promo.public-base-url:}")
    private String publicBaseUrl;

    public PublicController(PromoService promo, PromoChannelRepository channels) {
        this.promo = promo;
        this.channels = channels;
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

    /** 渠道短链二维码（PNG），可直接下载打印用于海报/线下物料 */
    @GetMapping(value = "/qr/{code}.png", produces = MediaType.IMAGE_PNG_VALUE)
    public ResponseEntity<byte[]> qr(@PathVariable String code) throws Exception {
        PromoChannel ch = channels.findByCode(code).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "渠道不存在"));
        String base = publicBaseUrl == null ? "" : publicBaseUrl.trim();
        if (base.endsWith("/")) base = base.substring(0, base.length() - 1);
        String link = (base.isBlank() ? "" : base) + "/c/" + ch.getCode();
        Map<EncodeHintType, Object> hints = Map.of(
                EncodeHintType.CHARACTER_SET, "UTF-8",
                EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M,
                EncodeHintType.MARGIN, 2);
        BitMatrix matrix = new QRCodeWriter().encode(link, BarcodeFormat.QR_CODE, 480, 480, hints);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        MatrixToImageWriter.writeToStream(matrix, "PNG", out);
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_PNG)
                .header("Cache-Control", "public, max-age=3600")
                .body(out.toByteArray());
    }
}
