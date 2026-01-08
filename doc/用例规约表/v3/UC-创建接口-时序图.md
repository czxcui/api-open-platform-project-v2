# UC-创建接口 时序图

## 1. 创建接口流程时序图

```mermaid
sequenceDiagram
    participant User as 用户
    participant Frontend as 前端应用
    participant Gateway as API网关
    participant Controller as InterfaceInfoController
    participant Service as InterfaceInfoService
    participant Mapper as InterfaceInfoMapper
    participant Database as 数据库
    participant RouteManager as ApiDynamicRouteManager
    participant MessageQueue as 消息队列

    User->>Frontend: 1. 填写接口信息表单
    Note over Frontend: 名称、描述、URL、请求头<br/>响应头、请求方法等

    Frontend->>Gateway: 2. POST /api/interface/add<br/>InterfaceInfoAddRequest
    Note over Gateway: 请求体包含接口信息

    Gateway->>Controller: 3. 路由到addInterfaceInfo()
    
    Controller->>Controller: 4. 参数检查<br/>interfaceInfoAddRequest != null
    
    Controller->>Controller: 5. BeanUtils.copyProperties()<br/>转换为InterfaceInfo对象
    
    Controller->>Service: 6. validInterfaceInfo(interfaceInfo, true)
    
    Service->>Service: 7. 校验接口信息
    Note over Service: • 检查必填字段非空<br/>• 检查名称长度 ≤ 50<br/>• 验证host格式(URL正则)<br/>• 验证url格式(路径正则)<br/>• 验证method有效性<br/>• 验证JSON格式

    alt 校验失败
        Service-->>Controller: 抛出BusinessException
        Controller-->>Gateway: ErrorCode返回
        Gateway-->>Frontend: 错误信息
        Frontend-->>User: 显示错误提示
    end

    Controller->>Service: 8. getLoginUser(request)
    Service-->>Controller: 返回User对象
    
    Controller->>Controller: 9. setUserId(loginUser.getId())
    Note over Controller: 设置接口所有者

    Controller->>Service: 10. save(interfaceInfo)
    
    Service->>Mapper: 11. insert(interfaceInfo)
    
    Mapper->>Database: 12. INSERT INTO interface_info
    
    Database-->>Mapper: 13. 返回插入结果
    
    Mapper-->>Service: 14. 返回保存结果
    
    alt 保存失败
        Service-->>Controller: 返回false
        Controller-->>Gateway: OPERATION_ERROR
        Gateway-->>Frontend: 操作失败
        Frontend-->>User: 显示失败提示
    end

    Controller->>Controller: 15. Gson.toJson(interfaceInfo)
    
    Controller->>RouteManager: 16. sendMessage(jsonString)
    Note over RouteManager: 发送接口信息到消息队列<br/>用于动态路由更新

    RouteManager->>MessageQueue: 17. 发送消息
    
    MessageQueue-->>RouteManager: 18. 消息入队成功

    Controller->>Controller: 19. 获取新创建的接口ID<br/>newInterfaceInfoId = interfaceInfo.getId()
    
    Controller-->>Gateway: 20. BaseResponse<Long>(newInterfaceInfoId)
    
    Gateway-->>Frontend: 21. HTTP 200 + 接口ID
    
    Frontend->>Frontend: 22. 解析响应
    
    Frontend-->>User: 23. 显示成功提示<br/>接口创建成功！
    
    User->>Frontend: 24. 跳转到接口详情页<br/>或接口列表页
```

## 2. 数据流转详解

### 2.1 请求数据结构

**InterfaceInfoAddRequest**

```json
{
  "name": "获取用户信息",
  "description": "根据用户ID获取用户详细信息",
  "url": "/api/v1/user/info",
  "host": "https://api.example.com",
  "method": "GET",
  "requestHeader": "{\"Content-Type\": \"application/json\"}",
  "requestParams": "{\"userId\": \"string\"}",
  "responseHeader": "{\"Content-Type\": \"application/json\"}",
  "result": "{\"code\": 0, \"data\": {...}}",
  "imageUrl": "https://example.com/image.png",
  "free": 0
}
```

### 2.2 响应数据结构

**成功响应**
```json
{
  "code": 0,
  "data": 12345,
  "message": "success"
}
```

**失败响应**
```json
{
  "code": 40000,
  "data": null,
  "message": "参数错误"
}
```

## 3. 校验规则详解

| 字段 | 规则 | 错误码 |
|------|------|--------|
| name | 非空，长度 ≤ 50 | PARAMS_ERROR |
| url | 非空，匹配路径正则 `/^\/[a-zA-Z0-9/_-]*$/` | PARAMS_ERROR |
| host | 非空，匹配URL正则 | PARAMS_ERROR |
| method | 非空，必须在 [GET, POST, PUT, DELETE, PATCH] 中 | PARAMS_ERROR |
| requestHeader | 非空，有效JSON格式 | PARAMS_ERROR |
| responseHeader | 非空，有效JSON格式 | PARAMS_ERROR |
| requestParams | 可空，若非空则必须是有效JSON | PARAMS_ERROR |
| result | 可空，若非空则必须是有效JSON | PARAMS_ERROR |

## 4. 异常处理流程

```mermaid
graph TD
    A[接收请求] --> B{参数为null?}
    B -->|是| C[PARAMS_ERROR]
    B -->|否| D{校验接口信息}
    D -->|失败| E[BusinessException]
    D -->|成功| F{获取登录用户}
    F -->|失败| G[NO_AUTH_ERROR]
    F -->|成功| H{保存到数据库}
    H -->|失败| I[OPERATION_ERROR]
    H -->|成功| J[发送消息到队列]
    J --> K[返回接口ID]
    
    C --> L[返回错误响应]
    E --> L
    G --> L
    I --> L
    L --> M[前端显示错误]
```

## 5. 关键业务流程

### 5.1 参数验证流程
1. **空值检查**：创建时所有必填字段必须非空
2. **格式验证**：
   - 名称长度不超过50字符
   - Host必须是有效的URL格式（如 https://example.com）
   - URL必须是有效的路径格式（如 /api/v1/resource）
   - Method必须是HTTP标准方法
3. **JSON验证**：请求头、响应头、请求参数、返回结果必须是有效的JSON格式

### 5.2 权限管理
- 接口创建后自动关联到当前登录用户
- 用户ID通过 `userService.getLoginUser(request)` 获取
- 后续删除、修改操作需要验证权限

### 5.3 动态路由更新
- 接口创建成功后，通过 `ApiDynamicRouteManager` 发送消息
- 消息包含完整的接口信息（JSON格式）
- 消息进入队列，用于实时更新API网关的路由配置

## 6. 核心代码位置

| 组件 | 文件路径 |
|------|---------|
| Controller | `api-backend/api-service/src/main/java/com/cui/project/controller/InterfaceInfoController.java` |
| Service接口 | `api-backend/api-service/src/main/java/com/cui/project/service/InterfaceInfoService.java` |
| Service实现 | `api-backend/api-service/src/main/java/com/cui/project/service/impl/InterfaceInfoServiceImpl.java` |
| 请求DTO | `api-backend/api-service/src/main/java/com/cui/project/model/dto/interfaceInfo/InterfaceInfoAddRequest.java` |
| 实体类 | `api-backend/api-service/src/main/java/com/api/common/model/entity/InterfaceInfo.java` |

## 7. 性能考虑

- **数据库操作**：单条INSERT操作，性能良好
- **消息队列**：异步发送，不阻塞主流程
- **JSON验证**：使用Gson库进行验证，性能可控
- **缓存策略**：建议对热点接口进行缓存

## 8. 安全考虑

- ✅ 参数验证完整
- ✅ 权限检查（通过登录用户）
- ✅ SQL注入防护（使用ORM框架）
- ✅ JSON格式验证
- ⚠️ 建议添加：
  - 接口名称唯一性检查
  - 请求频率限制
  - 敏感信息加密存储
