package com.api.apigateway.risk;

import com.google.gson.Gson;
import lombok.extern.slf4j.Slf4j;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * 风控服务
 * 运行逻辑：
 * 1) 提取特征（FeatureExtractor）
 * 2) 规则引擎打分（RulesEngine）
 * 3) 模型打分（ModelScorer）
 * 4) 融合为综合分（composite = w_rule*rule + w_model*model）
 * 5) 根据阈值返回：放行 / 加严 / 拦截
 */
@Slf4j
public class RiskService {

    private final FeatureExtractor extractor;
    private final RulesEngine rules;
    private final ModelScorer model;

    //
    /**
     * 权重与阈值（可配置）
     * 这几个参数定义了融合策略：
     *  规则和模型各占 50%。
     *  最终综合分 ≥0.85 → 拦截，≥0.6 → 加严，否则放行。
     * 都可以放配置中心，便于随时调节。
     */
//    private double wRule = 0.5;        // 规则分的权重（默认 50%）
    private double wRule = 0.7;        // 规则分的权重（默认 50%）
//    private double wModel = 0.5;       // 模型分的权重（默认 50%）
    private double wModel = 0.3;       // 模型分的权重（默认 50%）
    private double tightenThreshold = 0.6; // 加严阈值（综合分 ≥ 0.6 → 验证码/灰度）
    private double blockThreshold   = 0.7; // 拦截阈值（综合分 ≥ 0.7 → 直接拒绝）
//    private double blockThreshold   = 0.5 ; // 拦截阈值（综合分 ≥ 0.85 → 直接拒绝）

    // risk_meta tiers（raw score 越小越异常）
    private volatile Tiers tiers = null;

    /**
     * 只由这些标签导致的高分，默认不直接 403。
     * （典型都是“窗口累计型”或“弱信号”，容易在压测/轮询中误伤）
     */
    private static final Set<String> SOFT_ONLY_TAGS = new HashSet<>(Arrays.asList(
            "burst", "burst_trusted",
            "low_entropy", "low_entropy_trusted",
            "ua_suspect",
            "long_query",
            "get_with_body"
    ));

    public RiskService(FeatureExtractor extractor, RulesEngine rules, ModelScorer model){
        this.extractor = extractor;
        this.rules = rules;
        this.model = model;
    }

    /** 计算决策（主入口）  (0 表示正常、1 表示异常)*/
    public RiskDecision decide(RiskContext ctx) {
        ensureTiersLoaded();

        FeatureVector fv = extractor.extract(ctx);

        Map<String, String> tags = new HashMap<String, String>();
        double ruleRisk01 = rules.eval(ctx, fv, tags); // 0~1（越大越危险）

        double raw = model.score(fv);                 // raw decision_function（可为负）
        double modelRisk01 = rawToRisk01(raw, tiers); // 0~1（越大越危险）

        boolean hasHard = tags.keySet().stream().anyMatch(k -> k.startsWith("hard_"));
        boolean onlySoft = !tags.isEmpty() && tags.keySet().stream().allMatch(SOFT_ONLY_TAGS::contains);
        boolean trusted = fv.values.getOrDefault("has_access_key", 0.0) > 0.5;

        // 0) 模型极端异常：优先拦截（你可以按需改成 limit）
        if (tiers != null && raw < tiers.deny) {
            double comp = clamp01(wRule * ruleRisk01 + wModel * modelRisk01);
            String reason = composeReason(tags, ruleRisk01, modelRisk01, comp, raw);
            return RiskDecision.block(reason, comp, ruleRisk01, modelRisk01);
        }

        // 1) 单次强异常：直接拦截
        if (hasHard) {
            double comp = clamp01(wRule * ruleRisk01 + wModel * modelRisk01);
            String reason = composeReason(tags, ruleRisk01, modelRisk01, comp, raw);
            return RiskDecision.block(reason, comp, ruleRisk01, modelRisk01);
        }

        // 2) 常规融合
        double comp = clamp01(wRule * ruleRisk01 + wModel * modelRisk01);
        String reason = composeReason(tags, ruleRisk01, modelRisk01, comp, raw);

        if (comp >= blockThreshold) {
            // 只由 soft 标签导致的高分，或可信请求（accessKey 存在）导致的 burst/entropy：默认只加严，不 403
            if (onlySoft || trusted) {
                return RiskDecision.tighten(reason, comp, ruleRisk01, modelRisk01);
            }
            return RiskDecision.block(reason, comp, ruleRisk01, modelRisk01);
        } else if (comp >= tightenThreshold) {
            return RiskDecision.tighten(reason, comp, ruleRisk01, modelRisk01);
        } else {
            return RiskDecision.pass(reason, comp, ruleRisk01, modelRisk01);
        }
    }

    private static String composeReason(Map<String, String> tags,
                                        double rule, double model, double comp, double raw) {
        return "rule=" + round(rule) +
                ",model=" + round(model) +
                ",comp=" + round(comp) +
                ",raw=" + round(raw) +
                ",tags=" + tags.keySet();
    }

    private static String round(double d) {
        return String.format(java.util.Locale.US, "%.3f", d);
    }

    private static double clamp01(double v) {
        return Math.max(0.0, Math.min(1.0, v));
    }

    /** 用 tiers 把 raw decision_function 映射到 0~1 风险分（越大越危险） */
    static double rawToRisk01(double raw, Tiers t) {
        if (t == null) {
            // 没 tiers 时：简单 sigmoid(-raw)
            double s = 1.0 / (1.0 + Math.exp(raw));
            return clamp01(s);
        }

        // raw 越大越正常：>=allow => 风险 0
        if (raw >= t.allow) return 0.0;

        // 分段线性（你可以在论文里解释为“分位点标定”）
        if (raw >= t.review) return lerp(raw, t.allow, t.review, 0.0, 0.4);
        if (raw >= t.limit)  return lerp(raw, t.review, t.limit, 0.4, 0.7);
        if (raw >= t.deny)   return lerp(raw, t.limit,  t.deny,  0.7, 0.9);
        return 1.0;
    }

    /** 线性插值（注意 a>b 时也能工作） */
    static double lerp(double x, double a, double b, double ya, double yb) {
        if (a == b) return yb;
        double t = (x - a) / (b - a);
        return clamp01(ya + t * (yb - ya));
    }

    /** 启动时从 classpath:/risk_meta.json 读取 tiers */
    private void ensureTiersLoaded() {
        if (tiers != null) return;
        synchronized (this) {
            if (tiers != null) return;
            try {
                InputStream in = RiskService.class.getResourceAsStream("/models/risk_meta.json");
                if (in == null) {
                    // 没找到就用默认（不影响运行，但建议一定放）
                    this.tiers = null;
                    return;
                }
                byte[] bs = readAll(in);
                String json = new String(bs, StandardCharsets.UTF_8);
                @SuppressWarnings("unchecked")
                Map<String, Object> m = new Gson().fromJson(json, Map.class);
                Object tiersObj = m.get("tiers");
                if (!(tiersObj instanceof Map)) {
                    this.tiers = null;
                    return;
                }
                @SuppressWarnings("unchecked")
                Map<String, Object> tm = (Map<String, Object>) tiersObj;

                Tiers t = new Tiers();
                t.allow = toDouble(tm.get("allow"));
                t.review = toDouble(tm.get("review"));
                t.limit = toDouble(tm.get("limit"));
                t.deny = toDouble(tm.get("deny"));
                this.tiers = t;
                log.info("risk_meta tiers loaded: allow={}, review={}, limit={}, deny={}", t.allow, t.review, t.limit, t.deny);

            } catch (Exception ignore) {
                this.tiers = null;
            }
        }
    }

    private static double toDouble(Object o) {
        if (o == null) return 0.0;
        if (o instanceof Number) return ((Number) o).doubleValue();
        try { return Double.parseDouble(String.valueOf(o)); } catch (Exception e) { return 0.0; }
    }

    private static byte[] readAll(InputStream in) throws Exception {
        try {
            java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream(2048);
            byte[] buf = new byte[2048];
            int n;
            while ((n = in.read(buf)) != -1) bos.write(buf, 0, n);
            return bos.toByteArray();
        } finally {
            try { in.close(); } catch (Exception ignore) {}
        }
    }

    static class Tiers {
        double allow;
        double review;
        double limit;
        double deny;
    }

}