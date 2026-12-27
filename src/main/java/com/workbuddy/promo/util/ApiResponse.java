package com.workbuddy.promo.util;

import java.util.LinkedHashMap;
import java.util.Map;

public class ApiResponse {
    public static Map<String, Object> ok() { return ok(null); }
    public static Map<String, Object> ok(Object data) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("code", 0);
        m.put("message", "ok");
        m.put("data", data);
        return m;
    }
    public static Map<String, Object> fail(String message) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("code", 1);
        m.put("message", message);
        return m;
    }
}
