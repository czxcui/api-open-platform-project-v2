package com.api.apigateway.config;


import com.api.apigateway.risk.*;
import com.google.gson.Gson;
import lombok.Data;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

@Configuration
@Data
public class RiskConfig {

    // ======= 规则阈值（保持你原配置 key 不变）=======
    @Value("${risk.rule.qps.threshold:3.0}")
    private double qpsThreshold;

    @Value("${risk.rule.qps.delta:3.0}")
    private double deltaThreshold;

    @Value("${risk.rule.ua.min-length:8}")
    private int uaMinLength;

    @Value("${risk.rule.size.body:0}")
    private int bodySize;

    @Value("${risk.rule.size.query:4096}")
    private int querySize;

    @Value("${risk.rule.entropy:0.3}")
    private double entropy;

    // 模型路径
    @Value("${risk.model.path:classpath:models/iforest.onnx}")
    private String modelPath;

    @Bean
    public SlidingWindowStats slidingWindowStats() {
        return new SlidingWindowStats(15);
    }

    @Scheduled(fixedRate = 60_000)
    public void cleanupStats() {
        slidingWindowStats().cleanup();
    }

    @Bean
    public FeatureExtractor featureExtractor(SlidingWindowStats w) {
        return new FeatureExtractor(w);
    }

    @Bean
    public RulesEngine rulesEngine() {
        return new RulesEngine();
    }

    @Bean
    public ModelScorer modelScorer() {
        String[] ORDER = loadFeatureOrderFromRiskMeta();
        // outputName 传 null：避免输出名不匹配导致取不到
        return new OnnxIsolationScorer(modelPath, ORDER, "scores", false);
    }

    @Bean
    public RiskService riskService(FeatureExtractor f, RulesEngine r, ModelScorer m) {
        return new RiskService(f, r, m);
    }

    @Bean
    public BanService banService(RedisTemplate<String, String> redisTemplate){
        return new BanService(redisTemplate,300,3,600);
    }

    /** 从 classpath:/risk_meta.json 读取 features 顺序；没有就 fallback 到硬编码 */
    private static String[] loadFeatureOrderFromRiskMeta() {
        try {
            InputStream in = RiskConfig.class.getResourceAsStream("/risk_meta.json");
            if (in == null) return fallbackOrder();
            byte[] bs = readAll(in);
            String json = new String(bs, StandardCharsets.UTF_8);

            @SuppressWarnings("unchecked")
            Map<String, Object> m = new Gson().fromJson(json, Map.class);
            Object fs = m.get("features");
            if (!(fs instanceof List)) return fallbackOrder();

            @SuppressWarnings("unchecked")
            List<Object> arr = (List<Object>) fs;
            String[] order = new String[arr.size()];
            for (int i = 0; i < arr.size(); i++) order[i] = String.valueOf(arr.get(i));
            return order;
        } catch (Exception e) {
            return fallbackOrder();
        }
    }

    private static String[] fallbackOrder() {
        return new String[] {
                "m_GET","m_POST","m_PUT","m_DELETE","m_PATCH","m_OTHER",
                "header_cnt","param_cnt","query_size","body_size","ua_len",
                "has_access_key","has_user",
                "qps_user_path","delta_user_path","entropy_ip",
                "latency_ms","success","is_4xx","is_5xx",
                "ip_hash_norm","ua_hash_norm"
        };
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
}
