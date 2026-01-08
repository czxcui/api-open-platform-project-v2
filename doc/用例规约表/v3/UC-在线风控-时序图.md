# UC-在线风控 时序图

## 1. 在线风控完整流程时序图

```mermaid
sequenceDiagram
    participant Client as 客户端
    participant Gateway as API网关
    participant GlobalFilter as CustomGlobalFilter<br/>全局风控过滤器
    participant SlidingWindow as SlidingWindowStats<br/>滑动窗口统计
    participant FeatureExtractor as FeatureExtractor<br/>特征提取
    participant RulesEngine as RulesEngine<br/>规则引擎
    participant ModelScorer as ModelScorer<br/>模型评分器<br/>iforest.onnx
    participant RiskService as RiskService<br/>风控服务
    participant DownStream as 下游服务
    participant LogManager as AccessLogManager<br/>日志管理
    participant MessageQueue as 消息队列

    Client->>Gateway: 1. 发送API请求<br/>携带accessKey、User-Agent等

    Gateway->>GlobalFilter: 2. 路由到风控过滤器<br/>CustomGlobalFilter.filter()
    Note over GlobalFilter: 位置：鉴权之后、<br/>转发下游之前

    GlobalFilter->>GlobalFilter: 3. 解析请求头<br/>提取body参数

    GlobalFilter->>GlobalFilter: 4. 组装RiskContext<br/>userId, ak, ip, ua, method,<br/>path, headers, query/body大小

    GlobalFilter->>SlidingWindow: 5. mark(userId, ak, ip, path)<br/>记录本次调用到滑动窗口

    SlidingWindow->>SlidingWindow: 6. 更新计数器<br/>minuteCnt, last5MinCnt

    GlobalFilter->>FeatureExtractor: 7. extract(RiskContext)<br/>提取特征向量

    FeatureExtractor->>SlidingWindow: 8. getQps(userId, ak, ip, path)<br/>获取1分钟QPS

    SlidingWindow-->>FeatureExtractor: 9. 返回QPS值<br/>计数/60

    FeatureExtractor->>SlidingWindow: 10. getDelta(userId, ak, ip, path)<br/>获取5分钟vs1分钟增长率

    SlidingWindow-->>FeatureExtractor: 11. 返回增长率<br/>(cur1 - avg1) / max(1, avg1)

    FeatureExtractor->>SlidingWindow: 12. getEntropyApprox(ip)<br/>获取IP路径多样性熵

    SlidingWindow-->>FeatureExtractor: 13. 返回熵值<br/>-Σ(p*ln(p))

    FeatureExtractor->>FeatureExtractor: 14. 组装特征向量<br/>method_get, ua_len, query_size,<br/>body_size, qps_user_path等

    FeatureExtractor-->>GlobalFilter: 15. 返回FeatureVector

    GlobalFilter->>RiskService: 16. decide(RiskContext)

    RiskService->>RulesEngine: 17. eval(ctx, fv, tags)<br/>规则引擎评分

    RulesEngine->>RulesEngine: 18. 执行规则检查
    Note over RulesEngine: • IP秒级突增检查<br/>• UA缺失/过短检查<br/>• GET带body检查<br/>• 超长query检查<br/>• IP熵过低检查<br/>• 未登录访问敏感路径检查

    RulesEngine-->>RiskService: 19. 返回规则分(0~1)<br/>+ 命中标签

    RiskService->>ModelScorer: 20. score(FeatureVector)<br/>ONNX模型评分

    ModelScorer->>ModelScorer: 21. 加载iforest.onnx模型<br/>执行推理

    ModelScorer-->>RiskService: 22. 返回模型分(0~1)<br/>Isolation Forest异常分

    RiskService->>RiskService: 23. 融合评分<br/>composite = w_rule*ruleScore<br/>+ w_model*modelScore

    RiskService->>RiskService: 24. 决策判断
    Note over RiskService: if composite ≥ 0.85<br/>  → block()<br/>else if composite ≥ 0.6<br/>  → tighten()<br/>else<br/>  → pass()

    RiskService-->>GlobalFilter: 25. 返回RiskDecision<br/>allow, nearBlock, reason, score

    alt 决策：直接拦截 (composite ≥ 0.85)
        GlobalFilter->>GlobalFilter: 26. 设置响应头<br/>X-Risk-Score, X-Risk-Reason
        GlobalFilter->>GlobalFilter: 27. 设置HTTP 403 Forbidden
        GlobalFilter->>GlobalFilter: 28. 组装GatewayAccessLog<br/>code=403, success=0
        GlobalFilter->>LogManager: 29. sendMessage(log JSON)<br/>发送拦截日志
        LogManager->>MessageQueue: 30. 消息入队
        GlobalFilter-->>Client: 31. 返回403错误响应<br/>{"code":403,"msg":"Blocked by risk control"}
    else 决策：加严处理 (0.6 ≤ composite < 0.85)
        GlobalFilter->>GlobalFilter: 32. 设置响应头<br/>X-Risk-Score, X-Risk-Reason<br/>X-Risk-NearBlock: 1
        GlobalFilter->>DownStream: 33. 继续转发到下游服务<br/>chain.filter(exchange)
        DownStream-->>GlobalFilter: 34. 返回响应
        GlobalFilter->>GlobalFilter: 35. 组装GatewayAccessLog<br/>code=200, success=1
        GlobalFilter->>LogManager: 36. sendMessage(log JSON)<br/>发送加严日志
        LogManager->>MessageQueue: 37. 消息入队
        GlobalFilter-->>Client: 38. 返回200响应<br/>+ X-Risk-NearBlock头提示前端
    else 决策：正常放行 (composite < 0.6)
        GlobalFilter->>GlobalFilter: 39. 设置响应头<br/>X-Risk-Score, X-Risk-Reason
        GlobalFilter->>DownStream: 40. 继续转发到下游服务<br/>chain.filter(exchange)
        DownStream-->>GlobalFilter: 41. 返回响应
        GlobalFilter->>GlobalFilter: 42. 组装GatewayAccessLog<br/>code=200, success=1
        GlobalFilter->>LogManager: 43. sendMessage(log JSON)<br/>发送正常日志
        LogManager->>MessageQueue: 44. 消息入队
        GlobalFilter-->>Client: 45. 返回200响应<br/>正常业务流程
    end
```

## 2. 风控决策流程详解

### 2.1 评分融合策略

```mermaid
graph TD
    A[RiskContext] --> B[特征提取]
    B --> C[规则引擎评分]
    B --> D[ONNX模型评分]
    C --> E["规则分: ruleScore<br/>0~1"]
    D --> F["模型分: modelScore<br/>0~1"]
    E --> G["融合评分<br/>composite = 0.5*ruleScore<br/>+ 0.5*modelScore"]
    F --> G
    G --> H{综合分判断}
    H -->|≥ 0.85| I["🚫 BLOCK<br/>直接拒绝<br/>HTTP 403"]
    H -->|0.6~0.85| J["⚠️ TIGHTEN<br/>加严处理<br/>验证码/二次验证"]
    H -->|< 0.6| K["✅ PASS<br/>正常放行"]
    I --> L[拦截日志]
    J --> M[加严日志]
    K --> N[正常日志]
    L --> O[消息队列]
    M --> O
    N --> O
```

### 2.2 规则引擎详细规则

| 规则 | 条件 | 加分 | 标签 | 说明 |
|------|------|------|------|------|
| **IP秒级突增** | qps > 3.0 && delta > 3.0 | +0.5 | burst | 同一用户/IP/路径在1分钟内QPS突增 |
| **UA异常** | ua_len < 8 | +0.2 | ua_suspect | User-Agent缺失或过短（爬虫特征） |
| **GET带Body** | method=GET && body_size > 0 | +0.2 | get_with_body | 异常请求特征 |
| **超长Query** | query_size > 4096 | +0.3 | long_query | 参数注入风险 |
| **低熵访问** | entropy_ip < 0.3 | +0.3 | low_entropy | IP集中打一个接口（刷单） |
| **未登录敏感路径** | !userId && path=/api/pay/* | +0.4 | anon_sensitive | 未认证用户访问支付/财务接口 |

### 2.3 特征向量详解

**请求侧特征**
- `method_get`: GET方法标记 (0/1)
- `method_post`: POST方法标记 (0/1)
- `header_cnt`: 请求头数量
- `ua_len`: User-Agent长度
- `query_size`: URL查询字符串大小（字节）
- `body_size`: 请求体大小（字节）
- `param_cnt`: 参数个数

**账号侧特征**
- `has_user`: 是否登录 (0/1)
- `user_mod_10`: userId % 10（粗暴离散）
- `path_hash_mod_100`: 路径哈希模100

**时序侧特征**（关键）
- `qps_user_path`: 1分钟QPS（计数/60）
- `delta_user_path`: 5分钟vs1分钟增长率
- `entropy_ip`: IP路径多样性熵

**指纹特征**
- `ip_hash_mod_1000`: IP哈希模1000
- `ua_hash_mod_1000`: UA哈希模1000

## 3. 滑动窗口统计机制

```mermaid
graph LR
    A["请求到达<br/>mark()"] --> B["minuteCnt++<br/>1分钟计数"]
    A --> C["last5MinCnt++<br/>5分钟计数"]
    B --> D["getQps()<br/>计数/60"]
    C --> E["getDelta()<br/>增长率计算"]
    B --> F["getEntropyApprox()<br/>路径多样性"]
    D --> G["特征向量"]
    E --> G
    F --> G
    G --> H["规则/模型评分"]
    
    I["定时衰减<br/>@Scheduled"]
    I --> J["每分钟执行<br/>decay()"]
    J --> K["minuteCnt *= 0.5<br/>last5MinCnt *= 0.5"]
    K --> L["防止内存膨胀"]
```

**维度设计**
```
key = "u:{userId}|ak:{ak}|ip:{ip}|p:{pathTpl}"
```
- 支持多维度统计：用户、AccessKey、IP、路径
- 路径模板归一化：`/api/weather/shanghai` → `/api/weather/{city}`
- 数字、UUID、大写字母段视为变量

## 4. 响应头标记

| 响应头 | 值 | 说明 |
|--------|-----|------|
| `X-Risk-Score` | 0.0~1.0 | 综合风险分 |
| `X-Risk-Reason` | 字符串 | 决策原因（如 rule=0.400,model=0.220,tags=[burst, ua_suspect]） |
| `X-Risk-NearBlock` | 1 | 仅在加严时设置，提示前端需要二次验证 |
| `X-Latency-MS` | 毫秒 | 请求处理耗时 |

## 5. 访问日志记录

**GatewayAccessLog 字段**
```json
{
  "requestId": "uuid",
  "createdAt": "2024-12-01T15:30:00Z",
  "userId": 12345,
  "ak": "sk_xxx",
  "interfaceInfoId": 67890,
  "path": "/api/weather/{city}",
  "method": "GET",
  "ip": "192.168.1.100",
  "ua": "Mozilla/5.0...",
  "headerCnt": 12,
  "paramCnt": 3,
  "querySize": 256,
  "bodySize": 0,
  "code": 200,
  "success": 1,
  "latencyMs": 45
}
```

## 6. 配置参数

```properties
# 规则引擎硬阈值
risk.rule.qps.threshold=3.0              # QPS阈值
risk.rule.qps.delta=3.0                  # 增长率阈值
risk.rule.ua.min-length=8                # UA最小长度
risk.rule.size.body=0                    # GET请求Body大小限制
risk.rule.size.query=4096                # Query大小限制
risk.rule.entropy=0.3                    # 熵值阈值

# 融合权重与决策阈值
risk.weight.rule=0.5                     # 规则分权重
risk.weight.model=0.5                    # 模型分权重
risk.threshold.tighten=0.6               # 加严阈值
risk.threshold.block=0.85                # 拦截阈值
```

## 7. 异常处理流程

```mermaid
graph TD
    A[请求进入风控过滤器] --> B{body参数<br/>是否存在?}
    B -->|否| C["跳过风控检测<br/>直接转发"]
    B -->|是| D{解析body<br/>成功?}
    D -->|否| E["记录错误日志<br/>跳过风控"]
    D -->|是| F{风控决策}
    F -->|拦截| G["HTTP 403<br/>记录拦截日志"]
    F -->|加严| H["HTTP 200<br/>+ X-Risk-NearBlock头<br/>记录加严日志"]
    F -->|放行| I["HTTP 200<br/>记录正常日志"]
    C --> J[转发到下游]
    E --> J
    H --> J
    I --> J
```

## 8. 核心代码位置

| 组件 | 文件路径 |
|------|---------|
| 全局过滤器 | `api-backend/api-gateway/src/main/java/com/api/apigateway/risk/CustomGlobalFilter.java` |
| 风控服务 | `api-backend/api-gateway/src/main/java/com/api/apigateway/risk/RiskService.java` |
| 规则引擎 | `api-backend/api-gateway/src/main/java/com/api/apigateway/risk/RulesEngine.java` |
| 特征提取 | `api-backend/api-gateway/src/main/java/com/api/apigateway/risk/FeatureExtractor.java` |
| 模型评分 | `api-backend/api-gateway/src/main/java/com/api/apigateway/risk/OnnxIsolationScorer.java` |
| 滑动窗口 | `api-backend/api-gateway/src/main/java/com/api/apigateway/risk/SlidingWindowStats.java` |
| 风控配置 | `api-backend/api-gateway/src/main/java/com/api/apigateway/config/RiskConfig.java` |
| 决策结果 | `api-backend/api-gateway/src/main/java/com/api/apigateway/risk/RiskDecision.java` |

## 9. 性能优化建议

### 9.1 滑动窗口优化
- **当前**：内存中维护计数器
- **生产建议**：
  - 使用 Redis INCR + EXPIRE 替代内存
  - 使用 ClickHouse/TSDB 做实时聚合
  - 支持分布式部署

### 9.2 模型推理优化
- **ONNX Runtime**：轻量级推理引擎
- **批量推理**：可考虑异步队列批处理
- **模型缓存**：避免重复加载

### 9.3 日志处理优化
- **异步发送**：使用消息队列解耦
- **批量写入**：减少数据库压力
- **日志采样**：高流量场景可采样记录

## 10. 安全考虑

### 10.1 防护覆盖
- ✅ 爬虫/脚本检测（UA、熵值）
- ✅ DDoS/刷单检测（QPS、突增）
- ✅ 参数注入检测（Query长度、Body大小）
- ✅ 未授权访问检测（敏感路径）

### 10.2 建议增强
- ⚠️ 地理位置异常检测
- ⚠️ 设备指纹识别
- ⚠️ 行为序列分析
- ⚠️ 黑名单/白名单管理
- ⚠️ 实时告警机制

## 11. 监控指标

| 指标 | 说明 | 告警阈值 |
|------|------|---------|
| 拦截率 | 被拦截请求 / 总请求 | > 5% |
| 加严率 | 被加严请求 / 总请求 | > 10% |
| 误杀率 | 正常用户被拦截 / 拦截总数 | > 1% |
| 风控延迟 | 风控决策耗时 | > 100ms |
| 模型推理耗时 | ONNX推理时间 | > 50ms |
| 规则引擎耗时 | 规则评分时间 | > 10ms |

## 12. 灰度与AB测试

```mermaid
graph LR
    A[请求] --> B{灰度<br/>配置?}
    B -->|旧规则| C["使用旧阈值<br/>0.85/0.6"]
    B -->|新规则| D["使用新阈值<br/>0.80/0.55"]
    C --> E["记录实验组<br/>便于对比"]
    D --> E
    E --> F[决策执行]
```

- 通过 `userId % 100` 或其他维度分流
- 记录实验组标记到日志
- 对比新旧规则的拦截率/误杀率
- 逐步灰度上线新策略
