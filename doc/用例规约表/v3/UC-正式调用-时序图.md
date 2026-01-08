# UC-正式调用 时序图

## 1. 正式调用完整流程时序图

```mermaid
sequenceDiagram
    participant Client as 第三方客户端<br/>SDK/HTTP
    participant Gateway as API网关<br/>ApiGlobalFilter
    participant InnerUserService as InnerUserService<br/>用户查询服务
    participant Database as 数据库
    participant SignUtils as SignUtils<br/>签名验证
    participant InnerInterfaceService as InnerInterfaceService<br/>接口查询服务
    participant RiskControl as 风控系统<br/>CustomGlobalFilter
    participant RateLimiter as 限流系统<br/>DynamicRedisRateLimiter
    participant DownStream as 下游业务服务
    participant AccessLog as AccessLogManager<br/>访问日志

    Client->>Gateway: 1. 发送HTTP请求<br/>携带签名认证信息

    Gateway->>Gateway: 2. 提取请求头<br/>accessKey, nonce, timestamp<br/>sign, body

    Gateway->>Gateway: 3. 验证防重放攻击<br/>validNonce(nonce, timestamp)

    alt nonce或timestamp无效
        Gateway-->>Client: 返回403 Forbidden<br/>无权限
    end

    Gateway->>Gateway: 4. 验证时间戳<br/>currentTime - timestamp < 5分钟

    alt 时间戳过期（>5分钟）
        Gateway-->>Client: 返回403 Forbidden<br/>请求过期
    end

    Gateway->>InnerUserService: 5. 根据accessKey查询用户<br/>getInvokeUser(accessKey)

    InnerUserService->>Database: 6. SELECT * FROM user<br/>WHERE accessKey = ?

    Database-->>InnerUserService: 7. 返回用户信息<br/>User对象

    InnerUserService-->>Gateway: 8. 返回用户信息

    alt 用户不存在
        Gateway-->>Client: 返回403 Forbidden<br/>accessKey无效
    end

    Gateway->>Gateway: 9. 保存userId到exchange<br/>ATTR_USER_ID

    Gateway->>Gateway: 10. 从用户信息获取secretKey<br/>invokeUser.getSecretKey()

    Gateway->>SignUtils: 11. 验证签名<br/>genSign(body, secretKey)

    SignUtils->>SignUtils: 12. 生成签名<br/>SHA256(body + "." + secretKey)

    SignUtils-->>Gateway: 13. 返回服务端签名

    Gateway->>Gateway: 14. 对比签名<br/>sign == serverSign?

    alt 签名不匹配
        Gateway-->>Client: 返回403 Forbidden<br/>签名验证失败
    end

    Gateway->>Gateway: 15. 解析请求体<br/>Gson.fromJson(body, Map.class)

    Gateway->>Gateway: 16. 提取接口ID<br/>id = bodyMap.get("id")

    Gateway->>InnerInterfaceService: 17. 查询接口信息<br/>getInterfaceInfoById(id)

    InnerInterfaceService->>Database: 18. SELECT * FROM interface_info<br/>WHERE id = ?

    Database-->>InnerInterfaceService: 19. 返回接口信息

    InnerInterfaceService-->>Gateway: 20. 返回InterfaceInfo对象

    alt 接口不存在
        Gateway-->>Client: 返回403 Forbidden<br/>接口不存在
    end

    Gateway->>Gateway: 21. 保存interfaceInfoId到exchange<br/>ATTR_INTERFACE_INFO_ID

    Gateway->>RiskControl: 22. 执行风控检查<br/>CustomGlobalFilter.filter()

    RiskControl->>RiskControl: 23. 提取风控特征<br/>IP, UA, QPS等

    RiskControl->>RiskControl: 24. 执行风控决策<br/>规则引擎 + 模型评分

    alt 风控拦截
        RiskControl-->>Client: 返回403 Forbidden<br/>触发风控
    end

    Gateway->>RateLimiter: 25. 执行限流检查<br/>DynamicRedisRateLimiter.isAllowed()

    RateLimiter->>RateLimiter: 26. 令牌桶算法<br/>检查令牌是否充足

    alt 触发限流
        RateLimiter-->>Client: 返回429 Too Many Requests<br/>触发限流
    end

    Gateway->>DownStream: 27. 转发请求到下游服务<br/>chain.filter(exchange)

    DownStream->>DownStream: 28. 处理业务逻辑<br/>执行接口功能

    DownStream-->>Gateway: 29. 返回响应<br/>HTTP 200 + 业务数据

    Gateway->>AccessLog: 30. 记录访问日志<br/>sendMessage(log JSON)

    AccessLog->>AccessLog: 31. 异步保存日志<br/>发送到消息队列

    Gateway-->>Client: 32. 返回HTTP 200<br/>+ 业务响应数据
```

## 2. 签名生成和验证流程

```mermaid
graph TD
    A["客户端构造请求"] --> B["准备请求参数<br/>body = JSON字符串"]
    B --> C["获取用户credentials<br/>accessKey, secretKey"]
    C --> D["生成签名<br/>SHA256(body + '.' + secretKey)"]
    D --> E["构造请求头"]
    E --> F["accessKey: 用户标识"]
    E --> G["nonce: 随机数"]
    E --> H["timestamp: 时间戳"]
    E --> I["sign: 签名"]
    E --> J["body: 请求体"]
    
    K["发送HTTP请求<br/>所有信息在请求头中"]
    
    L["网关接收请求"] --> M["提取请求头信息"]
    M --> N["验证nonce<br/>防重放攻击"]
    N --> O["验证timestamp<br/>不超过5分钟"]
    O --> P["根据accessKey查询用户<br/>获取secretKey"]
    P --> Q["生成服务端签名<br/>SHA256(body + '.' + secretKey)"]
    Q --> R["对比签名<br/>sign == serverSign?"]
    R -->|匹配| S["✅ 认证通过"]
    R -->|不匹配| T["❌ 认证失败"]
```

## 3. 请求数据结构

### 3.1 请求头结构

```
Header Name         | Value                    | 说明
--------------------|--------------------------|------------------
accessKey           | sk_xxx                   | 用户标识
nonce               | 1234567890123456         | 16位随机数
timestamp           | 1701432600               | 当前时间戳（秒）
sign                | abc123def456...          | SHA256签名
body                | {"id": "12345", ...}     | 请求体JSON
Content-Type        | application/json         | 内容类型
```

### 3.2 请求体结构

```json
{
  "id": "12345",
  "userId": "user123",
  "interfaceId": "interface456",
  "param1": "value1",
  "param2": "value2"
}
```

### 3.3 响应结构

**成功响应**
```json
{
  "code": 0,
  "data": {
    "result": "业务数据"
  },
  "message": "success"
}
```

**认证失败响应**
```json
{
  "code": 403,
  "data": null,
  "message": "无权限"
}
```

**限流响应**
```json
{
  "code": 429,
  "data": null,
  "message": "Too Many Requests"
}
```

## 4. 用户认证流程

### 4.1 accessKey和secretKey生成

**注册时生成**
```java
String accessKey = DigestUtil.md5Hex(SALT + userAccount + RandomUtil.randomNumbers(5));
String secretKey = DigestUtil.md5Hex(SALT + userAccount + userPassword + RandomUtil.randomNumbers(8));
```

**参数说明**
- `SALT`: 盐值（"cui123456"）
- `userAccount`: 用户账号
- `userPassword`: 用户密码
- `RandomUtil.randomNumbers()`: 随机数

### 4.2 accessKey查询流程

```
1. 客户端发送accessKey
   ↓
2. 网关从请求头提取accessKey
   ↓
3. 调用InnerUserService.getInvokeUser(accessKey)
   ↓
4. 从数据库查询：SELECT * FROM user WHERE accessKey = ?
   ↓
5. 返回User对象（包含secretKey）
   ↓
6. 用secretKey验证签名
```

## 5. 签名验证详解

### 5.1 签名生成算法

```
签名 = SHA256(body + "." + secretKey)

示例：
body = '{"id": "12345", "userId": "user123"}'
secretKey = "abc123def456"
content = '{"id": "12345", "userId": "user123"}.abc123def456'
sign = SHA256(content)
```

### 5.2 防重放攻击机制

| 防护方式 | 说明 | 有效期 |
|---------|------|--------|
| **nonce** | 16位随机数，每次请求必须不同 | 一次性 |
| **timestamp** | 请求时间戳 | 5分钟 |

### 5.3 时间戳验证

```
currentTime = System.currentTimeMillis() / 1000  // 当前秒级时间戳
FIVE_MINUTES = 60 * 5 = 300秒

if (currentTime - timestamp >= FIVE_MINUTES) {
    return 403 Forbidden  // 请求过期
}
```

## 6. 核心代码位置

| 组件 | 文件路径 |
|------|---------|
| 网关全局过滤器 | `api-backend/api-gateway/src/main/java/com/api/apigateway/filter/ApiGlobalFilter.java` |
| 签名工具 | `api-backend/api-client-sdk/src/main/java/com/api/apiclientsdk/utils/SignUtils.java` |
| API客户端 | `api-backend/api-client-sdk/src/main/java/com/api/apiclientsdk/client/ApiClient.java` |
| 内部用户服务 | `api-backend/api-service/src/main/java/com/cui/project/service/impl/inner/InnerUserServiceImpl.java` |
| 用户实体 | `api-backend/api-common/src/main/java/com/api/common/model/entity/User.java` |

## 7. 异常处理流程

```mermaid
graph TD
    A["接收请求"] --> B{nonce/timestamp<br/>有效?}
    B -->|否| C["返回403<br/>防重放检查失败"]
    B -->|是| D{时间戳<br/>有效?}
    D -->|否| E["返回403<br/>请求过期"]
    D -->|是| F{accessKey<br/>有效?}
    F -->|否| G["返回403<br/>用户不存在"]
    F -->|是| H{签名<br/>匹配?}
    H -->|否| I["返回403<br/>签名验证失败"]
    H -->|是| J{接口<br/>存在?}
    J -->|否| K["返回403<br/>接口不存在"]
    J -->|是| L["执行风控检查"]
    L --> M{风控<br/>通过?}
    M -->|否| N["返回403<br/>触发风控"]
    M -->|是| O["执行限流检查"]
    O --> P{限流<br/>通过?}
    P -->|否| Q["返回429<br/>触发限流"]
    P -->|是| R["转发到下游"]
    R --> S["返回200<br/>业务响应"]
```

## 8. 安全机制详解

### 8.1 三层安全防护

```
第一层：身份认证
  ├─ accessKey识别用户
  ├─ secretKey生成签名
  └─ 签名验证请求合法性

第二层：防重放攻击
  ├─ nonce随机数（一次性）
  └─ timestamp时间戳（5分钟有效期）

第三层：风控和限流
  ├─ 风控系统检测异常行为
  └─ 限流系统防止滥用
```

### 8.2 secretKey安全传输

```
❌ 不安全的方式：
   在URL中传递secretKey
   在请求体中明文传递secretKey
   在日志中记录secretKey

✅ 安全的方式：
   使用secretKey生成签名
   只在请求头中传递签名
   secretKey永不离开客户端
```

## 9. 访问日志记录

**GatewayAccessLog字段**
```json
{
  "requestId": "uuid",
  "userId": 12345,
  "accessKey": "sk_xxx",
  "interfaceInfoId": 67890,
  "path": "/api/weather/{city}",
  "method": "GET",
  "ip": "192.168.1.100",
  "ua": "Mozilla/5.0...",
  "headerCnt": 12,
  "paramCnt": 3,
  "querySize": 256,
  "bodySize": 512,
  "code": 200,
  "success": 1,
  "latencyMs": 45,
  "createdAt": "2025-12-01 20:30:00"
}
```

## 10. 性能优化

| 方面 | 优化策略 |
|------|---------|
| 用户查询 | 缓存accessKey→User的映射 |
| 签名验证 | 使用高效的SHA256算法 |
| 接口查询 | 缓存接口信息 |
| 日志记录 | 异步发送到消息队列 |

## 11. 监控指标

| 指标 | 说明 | 告警阈值 |
|------|------|---------|
| 认证失败率 | 认证失败请求 / 总请求 | > 1% |
| 签名验证失败 | 签名不匹配的请求 | > 0 |
| 防重放触发 | nonce/timestamp检查失败 | > 0 |
| 风控拦截率 | 被风控拦截的请求 | > 5% |
| 限流触发率 | 被限流的请求 | > 5% |
| 平均响应时间 | 请求平均延迟 | > 1秒 |

## 12. 故障恢复

| 故障 | 表现 | 恢复方案 |
|------|------|---------|
| 用户查询失败 | 无法获取secretKey | 返回403，记录错误日志 |
| 接口查询失败 | 无法验证接口 | 返回403，记录错误日志 |
| 签名验证异常 | 签名计算错误 | 返回403，记录异常 |
| 数据库连接失败 | 无法查询用户/接口 | 返回500，告警 |

## 13. 最佳实践

### 13.1 客户端调用建议

```java
// 1. 获取用户credentials
String accessKey = user.getAccessKey();
String secretKey = user.getSecretKey();

// 2. 准备请求参数
String body = "{\"id\": \"12345\", ...}";

// 3. 生成签名
String sign = SignUtils.genSign(body, secretKey);

// 4. 构造请求头
Map<String, String> headers = new HashMap<>();
headers.put("accessKey", accessKey);
headers.put("nonce", RandomUtil.randomNumbers(16));
headers.put("timestamp", String.valueOf(System.currentTimeMillis() / 1000));
headers.put("sign", sign);
headers.put("body", body);

// 5. 发送请求
HttpResponse response = HttpRequest.post(url)
    .addHeaders(headers)
    .body(body)
    .execute();
```

### 13.2 secretKey管理建议

- 定期更新secretKey
- 不要在代码中硬编码secretKey
- 使用环境变量或配置中心存储
- 定期审计secretKey使用日志
- 发现泄露立即更新

### 13.3 错误处理建议

- 捕获所有可能的异常
- 记录详细的错误日志
- 返回有意义的错误消息
- 实现重试机制
- 监控错误率

## 14. SDK使用示例

### 14.1 Java SDK

```java
// 创建API客户端
ApiClient apiClient = new ApiClient();

// 构造调用参数
InterfaceInfoInvokeParams params = InterfaceInfoInvokeParams.builder()
    .url("http://api.example.com/api/v1/user/info")
    .method("GET")
    .params("{\"userId\": \"123\"}")
    .accessKey("sk_xxx")
    .secretKey("sk_yyy")
    .build();

// 发送请求
String result = apiClient.request(params);
```

### 14.2 HTTP请求示例

```bash
curl -X POST http://api.example.com/api/v1/user/info \
  -H "accessKey: sk_xxx" \
  -H "nonce: 1234567890123456" \
  -H "timestamp: 1701432600" \
  -H "sign: abc123def456..." \
  -H "body: {\"userId\": \"123\"}" \
  -H "Content-Type: application/json" \
  -d '{"userId": "123"}'
```

## 15. 扩展功能建议

- 支持OAuth 2.0认证
- 支持JWT令牌认证
- 支持IP白名单
- 支持请求签名算法选择
- 支持请求加密
- 支持API版本管理
- 支持调用配额管理
- 支持API密钥轮换
