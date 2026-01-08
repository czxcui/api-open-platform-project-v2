package com.api.apigateway.risk;

import com.api.apigateway.config.RiskConfig;
import com.api.common.utils.SpringContextUtils;

import lombok.extern.slf4j.Slf4j;

import java.util.*;
import java.util.regex.Pattern;

/**
 * 规则引擎（轻量）
 * 运行逻辑：
 * - 基于特征与上下文的启发式规则产出风险分（0~1）与命中标签；
 * - 尽量保守（宁愿提示加严，不要直接拦截）。
 *
 * rulesEngine 针对突增、UA 异常、GET 带 body、长 query、低熵、匿名访问敏感路径等打风险分（越可疑分越高）。与“分高=风险高”的约定一致。
 */
@Slf4j
public class RulesEngine {

    private volatile RiskConfig riskConfig;
    // === 黑名单：建议后续从配置文件注入，这里先写死，论文/演示足够 ===
    private static final Set<String> IP_BLACKLIST;
    static {
        Set<String> tmp = new HashSet<String>(Arrays.asList(
                "10.10.10.10"
        ));
        IP_BLACKLIST = Collections.unmodifiableSet(tmp);
    }

    // 常见扫描/脚本 UA 特征（按需增删）
    private static final Pattern UA_BAD =
            Pattern.compile("(curl|wget|python-requests|httpclient|okhttp|libwww-perl|scrapy|selenium|phantomjs|headless|postman|apifox|insomnia|sqlmap|nmap|masscan|nikto|zgrab|scan|crawler|spider|bot)",
                    Pattern.CASE_INSENSITIVE);

    // 仅字母数字与少量符号，且很短：常见脚本/伪造 UA
    private static final Pattern UA_SHORT_TOKEN =
            Pattern.compile("^[a-zA-Z0-9._\\-]{1,10}$");

    private static final List<String> SENSITIVE_MARKERS = Arrays.asList(
            "/actuator", "/swagger", "/api-docs", "/v2/api-docs", "/v3/api-docs",
            "/swagger-ui", "/druid", "/admin", "/.git", "/env", "/beans", "/metrics"
    );

    // JSON 复杂度阈值（单次防护）
    private static final int MAX_JSON_DEPTH = 20;
    private static final int MAX_JSON_KEYS  = 300;
    private static final int MAX_JSON_STR   = 2048;
    private static final int MAX_JSON_ARR   = 200;

    // 扫描/DoS 阈值（上一窗口：近60秒）
    private static final int SCAN_404_HARD = 60;
    private static final int SCAN_UNIQPATH_HARD = 80;
    private static final int SLOW_SOFT = 30;
    private static final int ERR5XX_SOFT = 20;

    /** 返回规则风险分（0~1），命中严重规则可直接抬分到 0.8+  (0 表示正常、1 表示异常)*/
    public double eval(RiskContext c, FeatureVector fv, Map<String,String> tagsOut){
        RiskConfig cfg =getRiskConfig();

        // 配置未注入时的兜底默认值（与 RiskConfig 的 @Value 默认保持一致）
        double qpsThreshold   = (cfg==null?3.0:cfg.getQpsThreshold());
        double deltaThreshold = (cfg==null?3.0:cfg.getDeltaThreshold());
        int uaMinLen          = (cfg==null?8:cfg.getUaMinLength());
        int bodySizeLimit     = (cfg==null?0:cfg.getBodySize());
        int querySizeLimit    = (cfg==null?4096:cfg.getQuerySize());
        double entropyMin     = (cfg==null?0.3:cfg.getEntropy());

        double score = 0.0;

        // ========= A. 单次请求即可判定的 hard rules（命中即“强异常”） =========
        int uaLen   = (int)Math.round(fv.values.getOrDefault("ua_len", 0.0));
        int query   = (int)Math.round(fv.values.getOrDefault("query_size", 0.0));
        int body    = (int)Math.round(fv.values.getOrDefault("body_size", 0.0));
        int params  = (int)Math.round(fv.values.getOrDefault("param_cnt", 0.0));
        int headers = (int)Math.round(fv.values.getOrDefault("header_cnt", 0.0));

        String ua = (c == null || c.ua == null) ? "" : c.ua.trim();


        // 1) UA 极短：几乎不可能是正常浏览器/SDK
        if (uaLen > 0 && uaLen <= 2) {
            tagsOut.put("hard_ua_tiny", "1");
            return 1.0;
        }

        // 2) UA 明显脚本/扫描器：一次请求直接拦
        // - 命中黑名单关键词
        // - 或者 UA 很短且像 token（例如 bot123 / scanner01 / test）
        if (!ua.isEmpty()) {
            if (UA_BAD.matcher(ua).find()) {
                tagsOut.put("hard_ua_anomaly", "1");
                return 1.0;
            }
            if (uaLen <= 10 && UA_SHORT_TOKEN.matcher(ua).matches() && uaLen < uaMinLen) {
                tagsOut.put("hard_ua_anomaly", "1");
                return 1.0;
            }
        }

        // 2) query 超长：典型 fuzz / 注入扫描
        if (query >= 8192) {
            tagsOut.put("hard_query_huge", "1");
            return 1.0;
        }
        // 3) body 超大：单次大包攻击
        if (body >= 1_000_000) { // 1MB
            tagsOut.put("hard_body_huge", "1");
            return 1.0;
        }
        // 4) 参数/头部洪泛：单次就足够危险
        if (params >= 200) {
            tagsOut.put("hard_param_flood", "1");
            return 1.0;
        }
        if (headers >= 120) {
            tagsOut.put("hard_header_flood", "1");
            return 1.0;
        }

        // ========= B. soft rules（可疑但尽量不要直接 403） =========
        // “可信请求”判定：有 accessKey 即认为更可信（论文里也好解释）
        boolean hasAk = fv.values.getOrDefault("has_access_key", 0.0) > 0.5;
        boolean trusted = hasAk;

        // 1) QPS 突增（qps_user_path 是近似 QPS：分钟计数/60；delta_user_path 是相对增长率近似）
        double qps = fv.values.getOrDefault("qps_user_path", 0.0);
        double delta = fv.values.getOrDefault("delta_user_path", 0.0);
        if (qps > qpsThreshold && delta > deltaThreshold) {
            if (trusted) {
                score += 0.2;
                tagsOut.put("burst_trusted", "1");
            } else {
                score += 0.5;
                tagsOut.put("burst", "1");
            }
        }

        // 2) UA 太短（但没到 hard 的程度）
        if (uaLen > 0 && uaLen < uaMinLen) {
            score += 0.2;
            tagsOut.put("ua_suspect", "1");
        }

        // 3) body/query 体积异常（偏扫描/探测）
        boolean isGet = fv.values.getOrDefault("m_GET", 0.0) > 0.5;
        if (isGet && body > bodySizeLimit) {
            score += 0.2;
            tagsOut.put("get_with_body", "1");
        }
        if (query > querySizeLimit) {
            score += 0.3;
            tagsOut.put("long_query", "1");
        }

        // 4) IP 熵过低（集中刷一个/少数接口）——窗口特征：建议只加严，不直接 403
        double H = fv.values.getOrDefault("entropy_ip", 1.0);
        if (H < entropyMin) {
            if (trusted) {
                score += 0.1;
                tagsOut.put("low_entropy_trusted", "1");
            } else {
                score += 0.3;
                tagsOut.put("low_entropy", "1");
            }
        }

        // 5) 未登录但访问敏感路径
        boolean noUser = fv.values.getOrDefault("has_user", 0.0) < 0.5;
        if (noUser && c != null && c.path != null
                && (c.path.startsWith("/api/pay/") || c.path.startsWith("/api/finance/"))) {
            score += 0.4;
            tagsOut.put("anon_sensitive", "1");
        }

        // 限幅 0~1
        if (score > 1.0) score = 1.0;
        return score;
    }

    private static double val(FeatureVector fv, String k) {
        Double v = fv.values.get(k);
        return v == null ? 0.0 : v;
    }
    public RiskConfig getRiskConfig(){
        if(riskConfig==null){
            synchronized (this){
                try {
                    riskConfig= SpringContextUtils.getBean(RiskConfig.class);
                    log.info("已加载 RiskConfig：{}",riskConfig.getClass().getSimpleName());
                }catch (Exception e){
                    log.warn("未找到 RiskConfig");
                }
            }
        }

        return riskConfig;
    }
}