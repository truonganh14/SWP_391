package com.dineaura.dto.response;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public record PageResult<T>(List<T> items, long total, int page, int limit) {

    public Map<String, Object> pagination() {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("page", page);
        p.put("limit", limit);
        p.put("total", total);
        p.put("totalPages", limit <= 0 ? 1 : (int) Math.ceil((double) total / limit));
        return p;
    }

    public static int safePage(Integer page) {
        return page == null || page < 1 ? 1 : page;
    }

    public static int safeLimit(Integer limit) {
        if (limit == null || limit < 1) return 20;
        return Math.min(limit, 200);
    }
}
