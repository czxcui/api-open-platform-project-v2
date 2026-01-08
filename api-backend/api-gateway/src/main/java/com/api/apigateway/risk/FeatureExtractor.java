package com.api.apigateway.risk;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * 特征提取
 * 运行逻辑：把请求上下文 + 时序统计转换为稳定的数值特征，供模型与规则使用。
 * 特征提取（必须与 risk_meta.json.features 完全一致）
 * 输出 22 维：
 * m_GET,m_POST,m_PUT,m_DELETE,m_PATCH,m_OTHER,
 * header_cnt,param_cnt,query_size,body_size,ua_len,
 * has_access_key,has_user,
 * qps_user_path,delta_user_path,entropy_ip,
 * latency_ms,success,is_4xx,is_5xx,
 * ip_hash_norm,ua_hash_norm
 */
public class FeatureExtractor {
    private static final long HASH_MOD = 2_147_483_647L;
    private final SlidingWindowStats win;

    public FeatureExtractor(SlidingWindowStats win){ this.win = win; }

    /** 统一提取特征（顺序需与训练保持一致） */
    public FeatureVector extract(RiskContext c){
        FeatureVector fv = new FeatureVector();

        // ---------- method one-hot ----------
        String method = (c.method == null) ? "OTHER" : c.method.trim().toUpperCase();
        fv.put("m_GET", "GET".equals(method) ? 1 : 0);
        fv.put("m_POST", "POST".equals(method) ? 1 : 0);
        fv.put("m_PUT", "PUT".equals(method) ? 1 : 0);
        fv.put("m_DELETE", "DELETE".equals(method) ? 1 : 0);
        fv.put("m_PATCH", "PATCH".equals(method) ? 1 : 0);
        fv.put("m_OTHER", (!("GET".equals(method) || "POST".equals(method) || "PUT".equals(method)
                || "DELETE".equals(method) || "PATCH".equals(method))) ? 1 : 0);

        // ---------- request structure ----------
        int headerCnt = (c.headers == null) ? 0 : c.headers.size();
        fv.put("header_cnt", clamp(headerCnt, 0, 500));
        fv.put("param_cnt", clamp(c.paramCount, 0, 5000));
        fv.put("query_size", clamp(c.querySizeBytes, 0, 1_000_000));
        fv.put("body_size", clamp(c.bodySizeBytes, 0, 10_000_000));

        String ua = (c.ua == null) ? "" : c.ua;
        fv.put("ua_len", Math.min(ua.length(), 5000));

        fv.put("has_access_key", (c.ak != null && !c.ak.isEmpty()) ? 1 : 0);
        fv.put("has_user", (c.userId != null && c.userId != 0L) ? 1 : 0);

        // ---------- behavior (aligned to training) ----------
        long now = c.nowMillis;
        long userId = (c.userId == null) ? 0L : c.userId;
        long ifaceId = (c.interfaceInfoId == null) ? 0L : c.interfaceInfoId;

        long cnt1m = win.getCount1m(userId, ifaceId, now);                // 每分钟计数
        long delta1m = win.getDeltaCount1m(userId, ifaceId, now);         // 当前分钟-上一分钟
        double entropyIp = win.getEntropyIp(userId, now);                 // user+minute 的 IP 熵

        fv.put("qps_user_path", cnt1m);
        fv.put("delta_user_path", delta1m);
        fv.put("entropy_ip", entropyIp);

        // ---------- response signal ----------
        // 注意：你目前是“前置拦截”，通常拿不到真实响应，因此这里默认中性值。
        long latency = (c.latencyMs > 0) ? c.latencyMs : 0L;
        boolean success = c.success; // 默认 true（见 RiskContext 的默认值建议）
        int code = c.statusCode;

        fv.put("latency_ms", clamp((int) Math.min(latency, Integer.MAX_VALUE), 0, 60_000));
        fv.put("success", success ? 1 : 0);
        fv.put("is_4xx", (code >= 400 && code < 500) ? 1 : 0);
        fv.put("is_5xx", (code >= 500 && code < 600) ? 1 : 0);

        // ---------- stable hash (MD5 first 8 bytes, normalized) ----------
        double ipNorm = stableHashMod(c.ip, HASH_MOD) / (double) HASH_MOD;
        double uaNorm = stableHashMod(ua, HASH_MOD) / (double) HASH_MOD;
        fv.put("ip_hash_norm", ipNorm);
        fv.put("ua_hash_norm", uaNorm);

        return fv;
    }

    /** MD5 前 8 字节 -> 无符号 long -> % mod（与训练脚本一致） */
    public static long stableHashMod(String s, long mod) {
        if (s == null || s.isEmpty()) return 0L;
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] dig = md.digest(s.getBytes(StandardCharsets.UTF_8));
            long v = 0L;
            for (int i = 0; i < 8; i++) v = (v << 8) | (dig[i] & 0xFFL);
            return v % mod;
        } catch (Exception e) {
            return 0L;
        }
    }

    private static int clamp(int v, int lo, int hi) {
        if (v < lo) return lo;
        if (v > hi) return hi;
        return v;
    }

    /** 路径模板归一（可保留你原逻辑） */
    public static String normalizePath(String raw) {
        if (raw == null) return "/";
        return raw.replaceAll("/[0-9]+", "/{num}")
                .replaceAll("/[0-9a-fA-F\\-]{8,}", "/{id}")
                .replaceAll("/[A-Z][A-Za-z0-9_]*", "/{var}");
    }
}