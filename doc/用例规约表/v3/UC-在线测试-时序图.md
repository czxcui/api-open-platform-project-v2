# UC-在线测试 时序图

## 1. 在线测试完整流程时序图

```mermaid
sequenceDiagram
    participant User as 用户
    participant Frontend as 前端应用<br/>InterfaceInfo页面
    participant Backend as 后端服务<br/>InterfaceInfoController
    participant RateLimiter as RedisLimiterManager<br/>限流管理器
    participant Redis as Redis缓存
    participant AlertHelper as AlertHelper<br/>告警助手
    participant Gateway as API网关<br/>ServerDto
    participant ApiClient as ApiClient<br/>HTTP客户端
    participant TargetAPI as 目标接口服务

    User->>Frontend: 1. 进入接口详情页<br/>查看接口信息

    Frontend->>Frontend: 2. 填写测试参数<br/>userRequestParams

    User->>Frontend: 3. 点击"测试"按钮

    Frontend->>Backend: 4. POST /api/interfaceInfo/invoke<br/>InterfaceInfoInvokeRequest

    Backend->>Backend: 5. 参数验证<br/>interfaceInfoInvokeRequest != null

    Backend->>Backend: 6. 获取登录用户<br/>userService.getLoginUser()

    Backend->>Backend: 7. 提取接口ID<br/>id = interfaceInfoInvokeRequest.getId()

    alt 接口ID有效
        Backend->>Backend: 8a. 从数据库查询接口信息<br/>interfaceInfoService.getById(id)
    else 接口ID为空或无效
        Backend->>Backend: 8b. 使用请求中的接口信息<br/>新接口测试
    end

    Backend->>Backend: 9. 构造限流Key<br/>limiterKey = INTERFACEINFO_INVOKEINTERFACEINFO:{userId}

    Backend->>Backend: 10. 判断接口类型<br/>free=0(免费) or free=1(付费)

    alt 付费接口
        Backend->>RateLimiter: 11a. 限流检查<br/>doRateLimit(limiterKey, 100, 3小时, 1令牌)
        Note over RateLimiter: 付费接口：<br/>3小时内最多100次测试
    else 免费接口
        Backend->>RateLimiter: 11b. 限流检查<br/>doRateLimit(limiterKey, 10, 3秒, 1令牌)
        Note over RateLimiter: 免费接口：<br/>3秒内最多10次测试
    end

    RateLimiter->>Redis: 12. 检查令牌<br/>Redisson RRateLimiter

    alt 令牌充足
        Redis-->>RateLimiter: 13a. 令牌消费成功
        RateLimiter-->>Backend: 14a. 返回成功
    else 令牌不足（触发限流）
        Redis-->>RateLimiter: 13b. 令牌不足
        RateLimiter-->>Backend: 14b. 抛出BusinessException<br/>TOO_MANY_REQUEST

        Backend->>AlertHelper: 15. 发送告警<br/>apiRateLimit()
        Note over AlertHelper: 告警内容：<br/>• 事件：测试调用接口<br/>• 用户：user.getUserAccount()<br/>• 限制：10次/周期<br/>• 邮箱：user.getEmail()

        AlertHelper-->>Backend: 16. 告警发送完成

        Backend-->>Frontend: 17. HTTP 400<br/>{"code":429,"msg":"触发限流"}

        Frontend-->>User: 18. 显示限流提示<br/>请稍后再试
    end

    Backend->>Backend: 19. 获取可用网关<br/>getAvailableGateway()

    Backend->>Redis: 20. 读取网关列表<br/>SERVER_IP_LIST_KEY

    Redis-->>Backend: 21. 返回网关地址列表

    Backend->>Backend: 22. 选择第一个网关<br/>serverDtoList.get(0)

    Backend->>Backend: 23. 构造调用参数<br/>buildInvokeParams()
    Note over Backend: 参数包括：<br/>• url: 接口路径<br/>• method: HTTP方法<br/>• params: 请求参数<br/>• accessKey/secretKey

    Backend->>ApiClient: 24. 发送HTTP请求<br/>request(url, method, params, ak, sk)

    ApiClient->>TargetAPI: 25. HTTP请求<br/>GET/POST/PUT/DELETE等

    TargetAPI->>TargetAPI: 26. 处理请求<br/>执行业务逻辑

    TargetAPI-->>ApiClient: 27. 返回响应<br/>HTTP 200 + 响应体

    ApiClient-->>Backend: 28. 返回响应字符串

    Backend->>Backend: 29. 解析响应<br/>Gson.fromJson(result, BaseResponse.class)

    alt 解析成功
        Backend->>Backend: 30a. 返回BaseResponse对象
        Backend-->>Frontend: 31a. HTTP 200 + BaseResponse

        Frontend->>Frontend: 32a. 显示成功提示<br/>message.success('请求成功')

        Frontend->>Frontend: 33a. 显示响应数据<br/>setInvokeRes(res.data)

        Frontend-->>User: 34a. 显示接口响应结果
    else 解析失败
        Backend->>Backend: 30b. 返回原始字符串
        Backend-->>Frontend: 31b. HTTP 200 + 原始字符串

        Frontend->>Frontend: 32b. 显示原始响应<br/>setInvokeRes(result)

        Frontend-->>User: 34b. 显示原始响应数据
    end
```

## 2. 快速测试流程时序图

```mermaid
sequenceDiagram
    participant User as 用户
    participant Frontend as 前端应用<br/>FastTest组件
    participant Backend as 后端服务
    participant TargetAPI as 目标接口

    User->>Frontend: 1. 点击"快速测试"按钮

    Frontend->>Frontend: 2. 显示加载动画<br/>setFastTestSpining(true)

    Frontend->>Backend: 3. POST /api/interfaceInfo/invoke<br/>使用默认requestParams

    Backend->>Backend: 4. 执行测试调用<br/>同上述完整流程

    Backend-->>Frontend: 5. 返回响应<br/>BaseResponse

    Frontend->>Frontend: 6. 提取响应码<br/>setFastTestCode(res.code)

    Frontend->>Frontend: 7. 等待2秒<br/>setTimeout(2000)

    Frontend->>Frontend: 8. 隐藏加载动画<br/>setFastTestSpining(false)

    Frontend->>Frontend: 9. 显示测试结果

    alt 响应码 = 0（成功）
        Frontend->>Frontend: 10a. 显示成功图标<br/>CheckCircleFilled
        Frontend->>Frontend: 11a. 显示成功消息<br/>"接口正常，可调用"
    else 响应码 ≠ 0（失败）
        Frontend->>Frontend: 10b. 显示失败图标<br/>CloseCircleFilled
        Frontend->>Frontend: 11b. 显示失败消息<br/>"接口异常，请重新调用"
    end

    Frontend-->>User: 12. 显示测试结果
```

## 3. 数据结构详解

### 3.1 测试请求数据结构

**InterfaceInfoInvokeRequest**
```json
{
  "id": 12345,
  "userRequestParams": "{\"userId\": \"123\", \"name\": \"test\"}",
  "url": "/api/v1/user/info",
  "requestHeader": "{\"Content-Type\": \"application/json\"}",
  "requestParams": "{\"userId\": \"string\"}",
  "responseHeader": "{\"Content-Type\": \"application/json\"}",
  "host": "https://api.example.com",
  "method": "GET"
}
```

### 3.2 测试响应数据结构

**成功响应**
```json
{
  "code": 0,
  "data": "{\"userId\": 123, \"name\": \"test\", \"email\": \"test@example.com\"}",
  "message": "success"
}
```

**失败响应**
```json
{
  "code": 500,
  "data": null,
  "message": "Internal Server Error"
}
```

### 3.3 限流配置

**付费接口**
- 限制：3小时内最多100次测试
- 限流Key：`INTERFACEINFO_INVOKEINTERFACEINFO:{userId}`

**免费接口**
- 限制：3秒内最多10次测试
- 限流Key：`INTERFACEINFO_INVOKEINTERFACEINFO:{userId}`

## 4. 限流机制详解

### 4.1 限流规则

| 接口类型 | 时间周期 | 次数限制 | 说明 |
|---------|---------|--------|------|
| 付费接口 | 3小时 | 100次 | 保证付费用户充分测试 |
| 免费接口 | 3秒 | 10次 | 防止免费用户滥用 |

### 4.2 触发限流时的处理

```
1. 检查异常类型
   ↓
2. 如果是TOO_MANY_REQUEST
   ↓
3. 发送告警邮件
   ↓
4. 返回错误响应
```

### 4.3 告警内容

| 字段 | 值 | 说明 |
|------|-----|------|
| 事件名称 | 测试调用接口 | 触发的事件类型 |
| 用户账号 | user.getUserAccount() | 触发限流的用户 |
| 限制次数 | 10 | 限流阈值 |
| 邮箱 | user.getEmail() | 告警接收邮箱 |

## 5. 接口调用参数构造

### 5.1 已存在的接口（id有效）

```
从数据库查询接口信息：
  ↓
验证接口状态（是否离线）
  ↓
提取接口配置：
  • url: 接口路径
  • host: 服务器地址
  • method: HTTP方法
  • requestHeader: 请求头
  • responseHeader: 响应头
  ↓
合并用户输入参数
  ↓
添加接口ID到参数
  ↓
序列化为JSON
```

### 5.2 新接口测试（id为空）

```
使用请求中的接口信息：
  • url: 用户输入的路径
  • host: 用户输入的服务器
  • method: 用户选择的方法
  • requestHeader: 用户输入的请求头
  • requestParams: 用户输入的参数
  ↓
直接使用，无需数据库查询
```

## 6. 网关选择机制

```mermaid
graph TD
    A["获取可用网关"] --> B["从Redis读取<br/>SERVER_IP_LIST_KEY"]
    B --> C{网关列表<br/>是否为空?}
    C -->|是| D["抛出异常<br/>网关服务器不可用"]
    C -->|否| E["选择第一个网关<br/>serverDtoList.get0"]
    E --> F["获取网关URL<br/>gateway.getUrl"]
    F --> G["构造完整请求URL<br/>gateway.getUrl + params.getUrl"]
```

## 7. 核心代码位置

| 组件 | 文件路径 |
|------|---------|
| 测试接口 | `api-backend/api-service/src/main/java/com/cui/project/controller/InterfaceInfoController.java` |
| 测试请求DTO | `api-backend/api-service/src/main/java/com/cui/project/model/dto/interfaceInfo/InterfaceInfoInvokeRequest.java` |
| 前端页面 | `api-frontend/src/pages/InterfaceInfo/index.tsx` |
| 快速测试组件 | `api-frontend/src/pages/InterfaceInfo/components/FastTest.tsx` |
| 前端API调用 | `api-frontend/src/services/api-backend/interfaceInfoController.ts` |

## 8. 异常处理流程

```mermaid
graph TD
    A["执行测试调用"] --> B{参数<br/>有效?}
    B -->|否| C["抛出PARAMS_ERROR"]
    B -->|是| D["获取登录用户"]
    D --> E{用户<br/>存在?}
    E -->|否| F["抛出NO_AUTH_ERROR"]
    E -->|是| G["检查限流"]
    G --> H{触发<br/>限流?}
    H -->|是| I["发送告警"]
    I --> J["返回TOO_MANY_REQUEST"]
    H -->|否| K["获取网关"]
    K --> L{网关<br/>可用?}
    L -->|否| M["返回SYSTEM_ERROR"]
    L -->|是| N["调用接口"]
    N --> O{调用<br/>成功?}
    O -->|否| P["返回错误信息"]
    O -->|是| Q["解析响应"]
    Q --> R["返回结果"]
```

## 9. 性能考虑

| 方面 | 说明 | 优化建议 |
|------|------|---------|
| 网络延迟 | 调用目标接口的延迟 | 使用异步调用，设置超时 |
| 限流检查 | Redis操作延迟 | 缓存限流配置 |
| 参数构造 | JSON序列化/反序列化 | 使用高效的JSON库 |
| 数据库查询 | 查询接口信息 | 使用缓存减少查询 |

## 10. 安全考虑

### 10.1 参数验证
- ✅ 接口ID验证
- ✅ 用户认证检查
- ✅ 接口状态检查（是否离线）
- ✅ 请求参数格式验证

### 10.2 限流保护
- ✅ 付费/免费接口差异化限流
- ✅ 用户级别限流
- ✅ 触发限流时告警

### 10.3 建议增强
- ⚠️ 添加请求签名验证
- ⚠️ 记录所有测试调用日志
- ⚠️ 添加IP白名单检查
- ⚠️ 支持自定义请求头注入

## 11. 用户体验优化

### 11.1 快速测试功能
- 一键测试，无需填写参数
- 显示加载动画，提示用户等待
- 2秒延迟后显示结果
- 成功/失败图标清晰展示

### 11.2 完整测试功能
- 支持自定义所有参数
- 实时显示响应数据
- 支持复制响应结果
- 显示详细错误信息

### 11.3 反馈机制
- 成功提示：`message.success('请求成功')`
- 失败提示：`message.error('操作失败')`
- 限流提示：`message.error('当前访问量较大，请稍后再试')`

## 12. 监控指标

| 指标 | 说明 | 告警阈值 |
|------|------|---------|
| 测试调用量 | 每小时测试调用次数 | > 10000 |
| 限流触发率 | 触发限流的请求比例 | > 5% |
| 平均响应时间 | 测试调用的平均延迟 | > 5秒 |
| 成功率 | 测试调用成功比例 | < 95% |
| 网关可用性 | 网关服务可用性 | < 99% |

## 13. 故障恢复

| 故障 | 表现 | 恢复方案 |
|------|------|---------|
| 网关不可用 | 无法获取网关地址 | 返回SYSTEM_ERROR，提示用户 |
| 目标接口超时 | 调用响应超时 | 设置合理超时时间，返回错误 |
| Redis不可用 | 限流检查失败 | 降级处理，允许请求通过 |
| 数据库查询失败 | 无法获取接口信息 | 返回错误，提示用户 |

## 14. 最佳实践

### 14.1 测试建议
- 先使用快速测试验证接口可用性
- 再使用完整测试验证业务逻辑
- 保存成功的测试参数供后续使用
- 定期测试已发布的接口

### 14.2 参数填写
- 使用有效的JSON格式
- 填写必填参数
- 使用真实的测试数据
- 避免使用敏感信息

### 14.3 错误处理
- 查看详细错误信息
- 检查接口文档
- 验证请求参数
- 联系接口提供者

## 15. 扩展功能建议

- 支持请求历史记录
- 支持保存常用测试用例
- 支持批量测试
- 支持性能测试（压力测试）
- 支持请求/响应对比
- 支持自动化测试脚本
- 支持WebSocket接口测试
- 支持文件上传测试
