package com.api.apigateway.risk;

import com.api.apiclientsdk.utils.SignUtils;
import com.api.apigateway.filter.ApiGlobalFilter;
import com.api.common.alert.CommonAlertHelper;
import com.api.common.manager.APIGatewayAccessLogManager;
import com.api.common.model.entity.GatewayAccessLog;
import com.api.common.model.entity.User;
import com.api.common.service.InnerUserService;
import com.google.gson.Gson;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.apache.dubbo.config.annotation.DubboReference;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import javax.annotation.Resource;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.TimeUnit;

/**
 * 全局风控过滤器（Gateway）
 * 运行逻辑：
 * - 位置：鉴权通过之后、转发下游服务之前；
 * - 动作：提取上下文 → 风控决策 → 写入审计头 / 加严头；必要时 403 拦截；
 * - 高风险但未拦截：标记 `X-Risk-NearBlock:1`，可在前端触发验证码/加强校验；
 * - 审计：把综合分/标签写到响应头（灰度/内网环境可用，线上可采日志）。
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class RiskGlobalFilter implements GlobalFilter, Ordered {
    @DubboReference
    private InnerUserService innerUserService;
    @Resource
    private CommonAlertHelper alertHelper;
    @Resource
    private RedisTemplate<String,String> redisTemplate;
    @Resource
    private BanService banService;

    public static final String ATTR_LAT_RECORDED = "risk.latRecorded";
    private static final String NONCE_PREFIX="api:gateway:nonce:";
    private static final Duration NONCE_EXPIRE = Duration.ofMinutes(10);
    private static final int MIN_NONCE_LENGTH = 16;
    private static final long TS_WINDOW_SEC = 300; // 5分钟
    private static final int MAX_NONCE_LENGTH = 64;

    private final SlidingWindowStats windowStats;

    private final RiskService riskService;

    private final APIGatewayAccessLogManager apiGatewayAccessLogManager;

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        log.info("-----------------RiskGlobalFilter-----------------");
        ServerHttpRequest request = exchange.getRequest();
        HttpHeaders headers = request.getHeaders();

        //校验nonce和timestamp
        String nonce = headers.getFirst("nonce");
        String timestamp = headers.getFirst("timestamp");
        String accessKey = headers.getFirst("accessKey");

        // 先校验 timestamp（±5分钟），解析失败直接拒绝
        if (!validTimestamp(timestamp)) {
            // 如果时间戳与当前时间相差五分钟或以上，调用handleNoAuth(response)方法进行处理
            log.warn("timestamp差值大于5分钟");
            return handleNoAuth(exchange.getResponse());
        }

        // 直接校验如果随机数大于1万，则抛出异常，并提示"无权限"
        if(!validNonce(accessKey,nonce,timestamp)){
            String ip = Optional.ofNullable(request.getRemoteAddress())
                    .map(addr -> addr.getAddress().getHostAddress())
                    .orElse("unknown");
            log.warn("ip={}，检测到重放攻击",ip);
            alertHelper.suspiciousIp(ip, "检测到重放攻击", 1);
            return handleNoAuth(exchange.getResponse());
        }

        String headerBody = headers.getFirst("body");
        if(StringUtils.isBlank(headerBody)){
            log.warn("请求头中缺少 body 参数，跳过风控检测");
            return chain.filter(exchange);
        }
        Gson gson = new Gson();
        Map<String, String> bodyJson ;
        try {
            bodyJson = gson.fromJson(headerBody, Map.class);
        }catch (Exception e){
            log.error("解析请求体失败:{}",e.getMessage());
            return chain.filter(exchange);
        }
        if(bodyJson==null){
            log.warn("请求体为空，跳过风控检测");
            return chain.filter(exchange);
        }

        String interfaceId = bodyJson.get("id");

        // —— 1) 组装 RiskContext（仅示例：真实场景请从你的鉴权/网关上下文读取）——
        RiskContext ctx = new RiskContext();
        ctx.nowMillis = System.currentTimeMillis();
        ctx.ip = request.getHeaders().getFirst("X-Real-IP");
        if (ctx.ip == null) ctx.ip = exchange.getRequest().getRemoteAddress() == null ? null
                : exchange.getRequest().getRemoteAddress().getAddress().getHostAddress();
        ctx.ua = request.getHeaders().getFirst("User-Agent");
        ctx.method = request.getMethodValue();
        String rawPath = request.getPath().value();
        ctx.path = FeatureExtractor.normalizePath(rawPath);
        ctx.ak = accessKey;

        // 粗略参数统计（Query + 体积）
        String q = request.getURI().getRawQuery();
        ctx.querySizeBytes = q == null ? 0 : q.length();
        ctx.paramCount = q == null ? 0 : Math.max(1, q.split("&").length);
        // Body 大小（若需要精确体尺寸，可在 ReadBodyFilter 中获取后塞到 exchange attribute）
        ctx.bodySizeBytes = bodyJson != null ? headerBody.getBytes(StandardCharsets.UTF_8).length : 0;
        // 头部快照（可选）
        Map<String, String> hs = new HashMap<String, String>();
        request.getHeaders().forEach((k, v) -> hs.put(k, v == null || v.isEmpty() ? "" : v.get(0)));
        ctx.headers = hs;

        //获取接口id
        ctx.interfaceInfoId = interfaceId == null ? 0L : Long.parseLong(interfaceId);

        //是否被拉黑
        if (banService.isBanned(ctx.ip, ctx.interfaceInfoId)) {
            log.warn("ip={},interfaceId={} 已经被拉黑",ctx.ip,ctx.interfaceInfoId);
            return forbidWithBody(exchange.getResponse(), "banned ip+interfaceId");
        }

        //获取用户信息
        User invokeUser = null;
        try {
            invokeUser = innerUserService.getInvokeUser(ctx.ak );
            exchange.getAttributes().put(ApiGlobalFilter.ATTR_USER_ID,invokeUser.getId());
        } catch (Exception e) {
            log.error("获取用户信息失败", e);
        }
        Object uid =exchange.getAttribute(ApiGlobalFilter.ATTR_USER_ID);//用户id
        ctx.userId = Long.valueOf(invokeUser.getId());

        //签名校验
        String sign = headers.getFirst("sign");
        if (!validSign(invokeUser,headerBody,sign)) {
            log.warn("sign 不一致");
            return handleNoAuth(exchange.getResponse());
        }

        // —— 2) 时序计数打点（在风控之前，让本次也纳入滑窗统计）——
        windowStats.mark(ctx);

        // —— 3) 风控决策 —— iforest.onnx
        RiskDecision d = riskService.decide(ctx);

        boolean hardHit = d.reason != null && d.reason.contains("hard_");
        if (hardHit) {
            long n = banService.recordHardHitAndMaybeBan(ctx.ip, ctx.interfaceInfoId, d.reason);
            // 可选：把当前 hard 命中次数写到响应头便于调试
            exchange.getResponse().getHeaders().set("X-Risk-HardCount", String.valueOf(n));
        }

        // —— 4) 审计与加严 —— 
        exchange.getResponse().getHeaders().set("X-Risk-Score", String.valueOf(d.score));
        exchange.getResponse().getHeaders().set("X-Risk-Reason", d.reason);
        if (d.nearBlock) {
            // 给前端/下游一个提示：需要二次验证/更严配额
            exchange.getResponse().getHeaders().set("X-Risk-NearBlock", "1");
        }
        GatewayAccessLog gatewayAccessLog = new GatewayAccessLog();
        gatewayAccessLog.setRequestId(exchange.getAttribute(ApiGlobalFilter.ATTR_REQUEST_ID));
        Object cat = exchange.getAttribute(ApiGlobalFilter.ATTR_CREATE_AT);
        if (cat != null) {
            gatewayAccessLog.setCreatedAt(new Date((Long) cat));  // 直接使用时间戳
        }
        gatewayAccessLog.setUserId(ctx.userId);
        gatewayAccessLog.setAk(ctx.ak);
        gatewayAccessLog.setInterfaceInfoId(Long.parseLong(interfaceId));
        gatewayAccessLog.setPath(ctx.path);
        gatewayAccessLog.setMethod(ctx.method);
        gatewayAccessLog.setIp(ctx.ip);
        gatewayAccessLog.setUa(ctx.ua);
        gatewayAccessLog.setHeaderCnt(ctx.headers.size());
        gatewayAccessLog.setParamCnt(ctx.paramCount);
        gatewayAccessLog.setQuerySize(ctx.querySizeBytes);
        gatewayAccessLog.setBodySize(ctx.bodySizeBytes);



        // —— 5) 拦截：超过拦截阈值 ——
        if (!d.allow) {
            exchange.getResponse().setStatusCode(HttpStatus.FORBIDDEN);
            byte[] body = ("{\"code\":403,\"msg\":\"Blocked by risk control\",\"reason\":\"" + d.reason + "\"}")
                    .getBytes(StandardCharsets.UTF_8);

            //进入黑名单
            banService.recordHardHitAndMaybeBan(ctx.ip,ctx.interfaceInfoId,d.reason);
            return exchange.getResponse().writeWith(Mono.just(exchange.getResponse()
                            .bufferFactory().wrap(body)))
                    .doFinally(signalType -> {
                        log.warn("用户 {} 触发风控拦截，d={}",uid,d);
                        //避免重复记录
                        if (Boolean.TRUE.equals(exchange.getAttribute(ATTR_LAT_RECORDED))) return;
                        exchange.getAttributes().put(ATTR_LAT_RECORDED, Boolean.TRUE);

                        long start =System.nanoTime();
                        long costMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
                        if (costMs < 0) costMs = 0;

                        // 写一个响应头方便观察（可选）
//                        exchange.getResponse().getHeaders().set("X-Latency-MS", String.valueOf(costMs));

                        if(gatewayAccessLog.getRequestId()==null){
                            Object requestId = exchange.getAttribute(ApiGlobalFilter.ATTR_REQUEST_ID);
                            gatewayAccessLog.setRequestId(String.valueOf(requestId));
                        }

                        gatewayAccessLog.setCode(403);
                        gatewayAccessLog.setSuccess(0);
                        gatewayAccessLog.setLatencyMs((int) costMs);
                        String json = gson.toJson(gatewayAccessLog);
                        apiGatewayAccessLogManager.sendMessage(json);

                    });
        }

        // —— 6) 放行到下游（可能携带 NearBlock 头用于下游加严流程）——
        return chain.filter(exchange)
                .doFinally(signalType -> {
                    //避免重复记录
                    if (Boolean.TRUE.equals(exchange.getAttribute(ATTR_LAT_RECORDED))) return;
                    exchange.getAttributes().put(ATTR_LAT_RECORDED, Boolean.TRUE);

                    Object userId = exchange.getAttribute(ApiGlobalFilter.ATTR_USER_ID);
                    Object requestId = exchange.getAttribute(ApiGlobalFilter.ATTR_REQUEST_ID);
                    long start = exchange.getAttribute(ApiGlobalFilter.ATTR_START_NANOS);
                    long costMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
                    if (costMs < 0) costMs = 0;
                    // 写一个响应头方便观察（可选）
//                    exchange.getResponse().getHeaders().set("X-Latency-MS", String.valueOf(costMs));

                    gatewayAccessLog.setUserId((Long) userId);
                    gatewayAccessLog.setRequestId(String.valueOf(requestId));
                    gatewayAccessLog.setLatencyMs((int) costMs);
                    gatewayAccessLog.setCode(200);
                    gatewayAccessLog.setSuccess(1);
                    String json = gson.toJson(gatewayAccessLog);
                    apiGatewayAccessLogManager.sendMessage(json);

                });
    }


    /**
     * 校验nonce是否已经被使用（防重放攻击）
     *
     * @param nonce
     * @param timestamp
     * @return false 被使用， true未被使用
     */
    private boolean validNonce(String accessKey,String nonce, String timestamp) {
        if (StringUtils.isBlank(accessKey)) return false;
        if (StringUtils.isBlank(nonce)) return false;

        String n = nonce.trim();
        if (n.length() < MIN_NONCE_LENGTH || n.length() > MAX_NONCE_LENGTH) return false;

        // 可选：限制格式（数字/字母数字）
        if (!n.matches("^[0-9]{16,64}$")) { // 如果你 nonce 只用数字
            return false;
        }

        String cachedKey = NONCE_PREFIX + accessKey + ":" + n;
        Boolean ok = redisTemplate.opsForValue()
                .setIfAbsent(cachedKey, timestamp, NONCE_EXPIRE);

        return Boolean.TRUE.equals(ok);
    }

    private boolean validTimestamp(String timestamp) {
        if (StringUtils.isBlank(timestamp)) return false;
        long ts;
        try {
            ts = Long.parseLong(timestamp);
        } catch (Exception e) {
            return false;
        }
        // 时间和当前时间不能超过 5 分钟
        // 首先,获取当前时间的时间戳,以秒为单位
        // System.currentTimeMillis()返回当前时间的毫秒数，除以1000后得到当前时间的秒数。
        long now = System.currentTimeMillis() / 1000;

        // 判断当前时间与传入的时间戳是否相差五分钟或以上
        // Long.parseLong(timestamp)将传入的时间戳转换成长整型
        // 然后计算当前时间与传入时间戳之间的差值(以秒为单位),如果差值大于等于五分钟,则返回true,否则返回false
        return Math.abs(now - ts) <= TS_WINDOW_SEC;
    }

    private boolean validSign(User user,String body,String sign){

        String secretKey = user.getSecretKey();
        String serverSign = SignUtils.genSign(body, secretKey);
        if (StringUtils.isBlank(sign) || StringUtils.isBlank(serverSign)) {
            return false;
        }
        String a = sign.toLowerCase(Locale.ROOT);
        String b = serverSign.toLowerCase(Locale.ROOT);
        if (!MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8))) {

            return false;
        }
        return true;
    }
    private Mono<Void> forbidWithBody(ServerHttpResponse response, String reason) {
        response.setStatusCode(HttpStatus.FORBIDDEN);
        byte[] body = ("{\"code\":403,\"msg\":\"Blocked\",\"reason\":\"" + reason + "\"}")
                .getBytes(StandardCharsets.UTF_8);
        return response.writeWith(Mono.just(response.bufferFactory().wrap(body)));
    }

    public Mono<Void> handleNoAuth(ServerHttpResponse response) {
        response.setStatusCode(HttpStatus.FORBIDDEN);
        return response.setComplete();
    }
    @Override
    public int getOrder() {
        // 越小越靠前，放在限流/熔断之前或之后按需调整
        return -10;
    }
}