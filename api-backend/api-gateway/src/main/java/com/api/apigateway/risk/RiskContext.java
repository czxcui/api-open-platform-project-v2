package com.api.apigateway.risk;

import java.util.Map;

/**
 * 请求上下文（供特征提取与规则引擎使用）
 * 运行逻辑：由 Filter 从请求中解析并填充关键字段。
 */
public class RiskContext {
    // —— 身份/路由 ——
    public Long userId;  // 账号侧

    public String ak; // AccessKey（如有）
    public String ip;
    public String ua;
    public String method;
    public String path; // 归一化后的路径模板
    public Long interfaceInfoId;          // 新增：用于 qps_user_path / delta_user_path 对齐训练

    // —— 请求体/参数 ——
    public Map<String, String> headers;
    public int querySizeBytes;
    public int bodySizeBytes;
    public int paramCount;
    public long nowMillis;

    // response（前置拦截时通常未知，默认中性）
    public int statusCode = 200;
    public long latencyMs = 0;
    public boolean success = true;





}
