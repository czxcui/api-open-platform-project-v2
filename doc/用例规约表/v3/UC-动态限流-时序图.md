# UC-动态限流 时序图

## 1. 动态限流完整流程时序图

```mermaid
sequenceDiagram
    participant Scheduler as 定时调度器<br/>@Scheduled
    participant RateLimiterMgr as DynamicRateLimiterManager<br/>限流管理器
    participant ForecastService as InterfaceTrafficForecastService<br/>预测服务
    participant Database as 数据库
    participant Redis as Redis缓存
    participant Gateway as API网关<br/>DynamicRedisRateLimiter
    participant Client as 客户端

    Scheduler->>RateLimiterMgr: 1. 触发定时任务<br/>每5分钟执行<br/>cron: "0 */5 * * * ?"

    RateLimiterMgr->>RateLimiterMgr: 2. 初始化时间范围<br/>now = 当前时间<br/>oneHourLater = now + 1小时

    RateLimiterMgr->>ForecastService: 3. 查询未来1小时的流量预测<br/>lambdaQuery().between()

    ForecastService->>Database: 4. SELECT * FROM interface_traffic_forecast<br/>WHERE forecast_time BETWEEN now AND now+1h

    Database-->>ForecastService: 5. 返回预测数据列表<br/>List<InterfaceTrafficForecast>

    ForecastService-->>RateLimiterMgr: 6. 返回预测结果

    loop 遍历每个接口的预测数据
        RateLimiterMgr->>RateLimiterMgr: 7. 提取预测信息<br/>interfaceId, forecastRequestCount<br/>confidenceLower, confidenceUpper

        RateLimiterMgr->>RateLimiterMgr: 8. 转换为QPS<br/>predictedQps = forecastRequestCount / 3600<br/>lowerQps = confidenceLower / 3600<br/>upperQps = confidenceUpper / 3600

        RateLimiterMgr->>RateLimiterMgr: 9. 计算动态限流阈值<br/>calculateDynamicRateLimit()
        Note over RateLimiterMgr: 策略：<br/>• 使用置信下界 * 1.1<br/>• 最低不低于BASE_RATE_LIMIT(100)<br/>• 突发容量 = 限流阈值 * 1.4

        RateLimiterMgr->>Redis: 10. 更新Redis中的限流配置<br/>key: api:rate_limit:config:{interfaceId}<br/>field: replenishRate, burstCapacity

        Redis-->>RateLimiterMgr: 11. 配置更新完成

        RateLimiterMgr->>RateLimiterMgr: 12. 记录日志<br/>接口ID、预测QPS、限流阈值
    end

    RateLimiterMgr->>RateLimiterMgr: 13. 本轮更新完成<br/>所有接口限流配置已更新

    Note over Scheduler,RateLimiterMgr: 5分钟后重复执行
```

## 2. 请求限流检查流程时序图

```mermaid
sequenceDiagram
    participant Client as 客户端
    participant Gateway as API网关<br/>CustomGlobalFilter
    participant RateLimiter as DynamicRedisRateLimiter<br/>限流器
    participant Redis as Redis
    participant LuaScript as Redis Lua脚本<br/>令牌桶算法
    participant DownStream as 下游服务

    Client->>Gateway: 1. 发送API请求

    Gateway->>RateLimiter: 2. isAllowed(routeId, userId)

    RateLimiter->>Redis: 3. 获取动态配置<br/>getDynamicConfig()

    Redis->>Redis: 4. 读取Hash结构<br/>api:rate_limit:config:{interfaceId}

    Redis-->>RateLimiter: 5. 返回配置<br/>replenishRate, burstCapacity

    alt 配置存在
        RateLimiter->>RateLimiter: 6a. 使用Redis配置
    else 配置不存在或异常
        RateLimiter->>RateLimiter: 6b. 使用默认配置<br/>replenishRate=50, burstCapacity=100
    end

    RateLimiter->>RateLimiter: 7. 构造Lua脚本参数<br/>keys: [tokens_key, timestamp_key]<br/>args: [replenishRate, burstCapacity, now, requestedTokens]

    RateLimiter->>LuaScript: 8. 执行Redis Lua脚本<br/>令牌桶算法

    LuaScript->>LuaScript: 9. 令牌桶逻辑
    Note over LuaScript: 1. 计算时间差<br/>2. 补充令牌<br/>3. 检查令牌是否足够<br/>4. 消费令牌

    LuaScript-->>RateLimiter: 10. 返回结果<br/>[allowed, tokensLeft]

    alt 令牌充足 (allowed=1)
        RateLimiter->>RateLimiter: 11a. 构造响应头<br/>X-RateLimit-Remaining<br/>X-RateLimit-Burst-Capacity<br/>X-RateLimit-Replenish-Rate

        RateLimiter-->>Gateway: 12a. Response(allowed=true)

        Gateway->>DownStream: 13a. 转发请求到下游服务

        DownStream-->>Gateway: 14a. 返回响应

        Gateway-->>Client: 15a. HTTP 200 + 响应数据
    else 令牌不足 (allowed=0)
        RateLimiter->>RateLimiter: 11b. 记录限流日志<br/>routeId, userId, limit

        RateLimiter-->>Gateway: 12b. Response(allowed=false)

        Gateway->>Gateway: 13b. 设置HTTP 429<br/>Too Many Requests

        Gateway-->>Client: 14b. HTTP 429<br/>{"code":429,"msg":"Too Many Requests"}
    end
```

## 3. 令牌桶算法详解

```mermaid
graph TD
    A["请求到达"] --> B["获取当前令牌数<br/>tokens"]
    B --> C["获取上次更新时间<br/>lastRefillTime"]
    C --> D["计算时间差<br/>timePassed = now - lastRefillTime"]
    D --> E["计算补充令牌数<br/>tokensToAdd = timePassed * replenishRate"]
    E --> F["更新令牌数<br/>tokens = min(tokens + tokensToAdd, burstCapacity)"]
    F --> G["更新时间戳<br/>lastRefillTime = now"]
    G --> H{令牌数<br/>≥ 1?}
    H -->|是| I["消费1个令牌<br/>tokens--"]
    I --> J["返回 allowed=true<br/>tokensLeft"]
    H -->|否| K["返回 allowed=false<br/>tokensLeft=0"]
```

## 4. 数据结构详解

### 4.1 Redis配置存储

**Key**: `api:rate_limit:config:{interfaceId}`
**Type**: Hash

```redis
HSET api:rate_limit:config:12345 replenishRate 120
HSET api:rate_limit:config:12345 burstCapacity 168
```

**字段说明**
- `replenishRate`: 每秒补充的令牌数（QPS）
- `burstCapacity`: 令牌桶容量（允许的突发请求数）

### 4.2 Redis令牌桶状态

**Key**: `request_rate_limiter:{routeId}:{userId}`
**Type**: String (Lua脚本维护)

```redis
# 令牌数
request_rate_limiter:api_route_12345:user_789.tokens = 100

# 上次更新时间戳
request_rate_limiter:api_route_12345:user_789.timestamp = 1701432600
```

### 4.3 预测数据转换

```
InterfaceTrafficForecast:
  forecastRequestCount = 432000 (1小时内的请求数)
  confidenceLower = 360000
  confidenceUpper = 504000

转换为QPS:
  predictedQps = 432000 / 3600 = 120 QPS
  lowerQps = 360000 / 3600 = 100 QPS
  upperQps = 504000 / 3600 = 140 QPS

计算限流阈值:
  dynamicLimit = lowerQps * 1.1 = 100 * 1.1 = 110 QPS
  burstCapacity = dynamicLimit * 1.4 = 110 * 1.4 = 154
```

## 5. 限流策略详解

### 5.1 动态限流计算公式

```
dynamicLimit = max(lowerBound * 1.1, BASE_RATE_LIMIT)
burstCapacity = dynamicLimit * 1.4
```

**参数说明**
- `lowerBound`: 置信区间下界（保守估计）
- `1.1`: 10%缓冲系数
- `BASE_RATE_LIMIT`: 基础限流阈值（100 QPS）
- `1.4`: 突发容量系数（40%）

### 5.2 VIP用户特权

```
if (isVipUser(userId)) {
    rateLimit = rateLimit * 1.5  // VIP用户享受1.5倍额度
}
```

### 5.3 降级策略

```
if (Redis配置异常) {
    使用默认配置:
    replenishRate = 50 QPS
    burstCapacity = 100
}
```

## 6. 响应头标记

| 响应头 | 值 | 说明 |
|--------|-----|------|
| `X-RateLimit-Remaining` | 数字 | 剩余令牌数 |
| `X-RateLimit-Burst-Capacity` | 数字 | 令牌桶容量 |
| `X-RateLimit-Replenish-Rate` | 数字 | 每秒补充的令牌数（QPS） |

## 7. 异常处理流程

```mermaid
graph TD
    A["执行限流检查"] --> B{参数<br/>有效?}
    B -->|否| C["记录错误日志<br/>参数无效"]
    C --> D["返回 allowed=false"]
    B -->|是| E["执行Lua脚本"]
    E --> F{脚本<br/>执行成功?}
    F -->|否| G["记录异常日志"]
    G --> D
    F -->|是| H["返回限流结果"]
    D --> I["客户端收到限流响应"]
    H --> J{allowed?}
    J -->|true| K["请求通过"]
    J -->|false| L["请求被限流"]
```

## 8. 配置更新时间线

```
时间点          操作
00:00:00        首次更新
00:05:00        第二次更新
00:10:00        第三次更新
...
每5分钟执行一次

每次更新：
1. 查询未来1小时的流量预测
2. 为每个接口计算新的限流阈值
3. 更新Redis配置
4. 记录日志
```

## 9. 核心代码位置

| 组件 | 文件路径 |
|------|---------|
| 动态限流器 | `api-backend/api-gateway/src/main/java/com/api/apigateway/ratelimit/DynamicRedisRateLimiter.java` |
| 限流管理器 | `api-backend/api-service/src/main/java/com/cui/project/manager/DynamicRateLimiterManager.java` |
| 限流配置 | `api-backend/api-gateway/src/main/java/com/api/apigateway/config/RateLimiterConfig.java` |
| 限流测试 | `api-backend/api-gateway/src/test/java/com/api/apigateway/RateLimiterTest.java` |

## 10. 配置参数

```properties
# 基础限流阈值
rate.limit.base=100                     # 基础QPS限制

# 动态限流系数
rate.limit.buffer.ratio=1.1             # 缓冲系数（10%）
rate.limit.burst.ratio=1.4              # 突发容量系数（40%）
rate.limit.vip.ratio=1.5                # VIP用户倍数

# 定时任务配置
rate.limit.update.cron=0 */5 * * * ?    # 每5分钟更新一次

# Redis配置
redis.rate.limit.config.key=api:rate_limit:config:%s
redis.rate.limit.state.key=request_rate_limiter:%s:%s
```

## 11. 工作流程总结

### 11.1 配置更新流程（每5分钟）

```
1. 定时任务触发
   ↓
2. 查询未来1小时的流量预测
   ↓
3. 遍历每个接口的预测数据
   ↓
4. 计算动态限流阈值
   ↓
5. 更新Redis配置
   ↓
6. 记录日志
```

### 11.2 请求限流流程（实时）

```
1. 客户端发送请求
   ↓
2. 网关调用限流器
   ↓
3. 从Redis读取动态配置
   ↓
4. 执行令牌桶算法
   ↓
5. 返回限流结果
   ↓
6. 允许/拒绝请求
```

## 12. 性能指标

| 指标 | 值 | 说明 |
|------|-----|------|
| 配置更新频率 | 5分钟 | 平衡实时性和性能 |
| 令牌补充速率 | 动态 | 根据预测QPS调整 |
| 突发容量 | 限流阈值*1.4 | 允许短时突发 |
| Redis操作延迟 | <10ms | 不影响请求延迟 |
| Lua脚本执行时间 | <5ms | 原子操作 |

## 13. 监控指标

| 指标 | 说明 | 告警阈值 |
|------|------|---------|
| 限流触发率 | 被限流请求 / 总请求 | > 5% |
| 配置更新失败率 | 更新失败次数 / 总次数 | > 1% |
| 预测准确度 | 预测值 vs 实际值 | MAPE > 15% |
| Redis连接失败 | 连接异常次数 | > 0 |
| 令牌补充延迟 | 配置生效延迟 | > 1分钟 |

## 14. 优势分析

### 14.1 相比固定限流

| 方面 | 固定限流 | 动态限流 |
|------|---------|---------|
| 低峰期体验 | 严格限制 | 宽松放行 |
| 高峰期保护 | 可能不足 | 精准限制 |
| 资源利用 | 浪费 | 最大化 |
| 用户满意度 | 低 | 高 |
| 系统稳定性 | 一般 | 优秀 |

### 14.2 业务价值

- **提升用户体验**：低峰期不限流，用户可自由使用
- **保障系统稳定**：高峰期精准限流，防止过载
- **资源利用最大化**：根据实际流量动态调整
- **成本优化**：减少不必要的服务器扩容

## 15. 故障恢复

| 故障 | 表现 | 恢复方案 |
|------|------|---------|
| Redis不可用 | 无法读取配置 | 使用默认配置降级 |
| 预测服务异常 | 无法获取预测 | 保持上一次配置 |
| 配置更新失败 | 限流配置过期 | 重试或手动更新 |
| 网络延迟高 | Lua脚本执行慢 | 增加超时时间 |

## 16. 最佳实践

### 16.1 配置建议

- **基础限流**：设置为平时平均QPS的1.2倍
- **缓冲系数**：10%缓冲足以应对预测误差
- **突发容量**：40%突发容量适合大多数场景
- **VIP倍数**：1.5倍适合核心用户

### 16.2 监控建议

- 定期对比预测值与实际值
- 监控限流触发率，异常时告警
- 跟踪用户投诉，及时调整策略
- 定期审查配置参数有效性

### 16.3 优化建议

- 使用机器学习优化预测模型
- 支持按用户等级的差异化限流
- 支持按时间段的预设限流规则
- 支持手动临时调整限流阈值
