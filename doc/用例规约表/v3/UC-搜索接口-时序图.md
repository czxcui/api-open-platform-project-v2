# UC-搜索接口 时序图

## 1. 搜索接口完整流程时序图

```mermaid
sequenceDiagram
    participant User as 用户
    participant Frontend as 前端应用
    participant Backend as InterfaceInfoController<br/>后端控制器
    participant Service as InterfaceInfoService<br/>业务服务
    participant Elasticsearch as Elasticsearch<br/>搜索引擎
    participant Database as 数据库
    participant Cache as Redis缓存

    User->>Frontend: 1. 输入搜索关键词<br/>或选择筛选条件

    Frontend->>Frontend: 2. 构造查询参数<br/>InterfaceInfoQueryRequest

    Frontend->>Backend: 3. GET /api/interfaceInfo/search/list/page<br/>searchText, name, description等

    Backend->>Backend: 4. 参数验证<br/>interfaceInfoQueryRequest != null

    Backend->>Backend: 5. 获取登录用户<br/>userService.getLoginUser()

    Backend->>Backend: 6. 验证分页大小<br/>pageSize <= 30（防爬虫）

    alt 分页大小超过限制
        Backend-->>Frontend: 返回400<br/>参数错误
    end

    Backend->>Service: 7. 调用搜索服务<br/>searchFromEs(interfaceInfoQueryRequest)

    Service->>Service: 8. 提取查询参数<br/>searchText, name, description, url等

    Service->>Service: 9. 计算ES起始页<br/>current = current - 1（ES从0开始）

    Service->>Service: 10. 构造Bool查询<br/>BoolQueryBuilder

    Service->>Service: 11. 添加过滤条件<br/>isDelete = 0（只查未删除数据）

    alt 有ID条件
        Service->>Service: 12a. 添加ID精确匹配<br/>termQuery("id", id)
    end

    alt 有搜索关键词
        Service->>Service: 12b. 添加关键词搜索<br/>matchQuery("name", searchText)<br/>matchQuery("description", searchText)<br/>minimumShouldMatch = 1
    end

    alt 有名称条件
        Service->>Service: 12c. 添加名称搜索<br/>matchQuery("name", name)
    end

    alt 有描述条件
        Service->>Service: 12d. 添加描述搜索<br/>matchQuery("description", description)
    end

    Service->>Service: 13. 构造排序条件<br/>SortBuilder

    alt 有排序字段
        Service->>Service: 14a. 按指定字段排序<br/>fieldSort(sortField)<br/>order(ASC/DESC)
    else 无排序字段
        Service->>Service: 14b. 按相关度排序<br/>scoreSort()
    end

    Service->>Service: 15. 构造分页请求<br/>PageRequest.of(current, pageSize)

    Service->>Service: 16. 构造ES查询<br/>NativeSearchQuery

    Service->>Elasticsearch: 17. 执行ES查询<br/>elasticsearchRestTemplate.search()
    Note over Elasticsearch: 超时时间：3秒

    Elasticsearch->>Elasticsearch: 18. 执行全文搜索<br/>倒排索引检索

    Elasticsearch-->>Service: 19. 返回搜索结果<br/>SearchHits<InterfaceInfoEsDTO>

    Service->>Service: 20. 提取结果总数<br/>total = searchHits.getTotalHits()

    alt 搜索结果为空
        Service->>Service: 21a. 返回空页面<br/>Page.setRecords(empty list)
    else 搜索结果不为空
        Service->>Service: 21b. 提取接口ID列表<br/>interfaceIdList

        Service->>Database: 22. 批量查询接口信息<br/>selectBatchIds(interfaceIdList)
        Note over Service: 动静分离设计：<br/>• ES存储静态数据<br/>• 数据库存储动态数据<br/>• 先ES筛选，再DB查询

        Database-->>Service: 23. 返回接口信息列表

        Service->>Service: 24. 分组接口数据<br/>Map<Long, List<InterfaceInfo>>

        Service->>Service: 25. 对比ES和DB数据
        Note over Service: 遍历ES返回的ID列表：<br/>• 如果ID在DB中存在<br/>  → 使用DB数据<br/>• 如果ID在DB中不存在<br/>  → 删除ES中的数据

        alt 发现ES中有过期数据
            Service->>Elasticsearch: 26a. 删除过期数据<br/>elasticsearchRestTemplate.delete()
            Elasticsearch-->>Service: 27a. 删除完成
        end

        Service->>Service: 28. 构造返回结果<br/>Page.setRecords(resourceList)
    end

    Service-->>Backend: 29. 返回分页结果<br/>Page<InterfaceInfo>

    Backend-->>Frontend: 30. HTTP 200<br/>+ 分页数据

    Frontend->>Frontend: 31. 解析响应数据<br/>提取接口列表和总数

    Frontend->>Frontend: 32. 渲染搜索结果<br/>显示接口列表

    Frontend-->>User: 33. 显示搜索结果<br/>支持分页、排序
```

## 2. 数据库查询流程（分页查询）

```mermaid
sequenceDiagram
    participant Frontend as 前端应用
    participant Backend as InterfaceInfoController
    participant Service as InterfaceInfoService
    participant Database as 数据库

    Frontend->>Backend: 1. GET /api/interfaceInfo/list/page<br/>description, sortField, sortOrder

    Backend->>Backend: 2. 参数验证

    Backend->>Backend: 3. 构造查询条件<br/>InterfaceInfo对象

    Backend->>Backend: 4. 清空description<br/>单独处理模糊搜索

    Backend->>Backend: 5. 构造QueryWrapper

    Backend->>Backend: 6. 添加模糊搜索<br/>like("description", description)

    Backend->>Backend: 7. 添加排序条件<br/>orderBy(sortField, sortOrder)

    Backend->>Service: 8. 调用分页查询<br/>page(Page, QueryWrapper)

    Service->>Database: 9. 执行SQL查询<br/>SELECT * FROM interface_info<br/>WHERE description LIKE ?<br/>ORDER BY ? ?<br/>LIMIT ? OFFSET ?

    Database-->>Service: 10. 返回分页结果

    Service-->>Backend: 11. 返回Page对象

    Backend-->>Frontend: 12. HTTP 200<br/>+ 分页数据
```

## 3. 查询参数详解

### 3.1 InterfaceInfoQueryRequest

```json
{
  "current": 1,
  "pageSize": 10,
  "sortField": "createTime",
  "sortOrder": "desc",
  "id": 12345,
  "name": "获取用户信息",
  "description": "根据用户ID获取用户详细信息",
  "searchText": "用户",
  "url": "/api/v1/user/info",
  "method": "GET",
  "status": 1,
  "userId": 123,
  "free": 0
}
```

### 3.2 查询参数说明

| 参数 | 类型 | 说明 | 备注 |
|------|------|------|------|
| current | Long | 当前页码 | 从1开始 |
| pageSize | Long | 每页大小 | 最大30 |
| sortField | String | 排序字段 | 如createTime |
| sortOrder | String | 排序顺序 | asc/desc |
| searchText | String | 全文搜索 | 搜索name和description |
| name | String | 接口名称 | 模糊匹配 |
| description | String | 接口描述 | 模糊匹配 |
| url | String | 接口地址 | 精确匹配 |
| method | String | HTTP方法 | GET/POST等 |
| status | Integer | 接口状态 | 0-关闭, 1-开启 |
| userId | Long | 创建者ID | 精确匹配 |
| free | Integer | 是否免费 | 0-免费, 1-付费 |

## 4. 搜索结果数据结构

### 4.1 分页响应

```json
{
  "code": 0,
  "data": {
    "records": [
      {
        "id": 12345,
        "name": "获取用户信息",
        "description": "根据用户ID获取用户详细信息",
        "url": "/api/v1/user/info",
        "method": "GET",
        "status": 1,
        "free": 0,
        "createTime": "2025-12-01T10:30:00Z"
      }
    ],
    "total": 100,
    "size": 10,
    "current": 1,
    "pages": 10
  },
  "message": "success"
}
```

### 4.2 Elasticsearch文档结构

**Index**: `interface_info_index`

```json
{
  "id": 12345,
  "name": "获取用户信息",
  "description": "根据用户ID获取用户详细信息",
  "url": "/api/v1/user/info",
  "requestHeader": "{\"Content-Type\": \"application/json\"}",
  "requestParams": "{\"userId\": \"string\"}",
  "responseHeader": "{\"Content-Type\": \"application/json\"}",
  "imageUrl": "https://example.com/image.png",
  "host": "https://api.example.com",
  "resultType": "json",
  "result": "{\"code\": 0, \"data\": {...}}",
  "status": 1,
  "method": "GET",
  "userId": 123,
  "free": 0,
  "createTime": "2025-12-01T10:30:00.000Z"
}
```

## 5. 动静分离设计详解

```mermaid
graph TD
    A["用户搜索"] --> B["Elasticsearch<br/>全文搜索"]
    B --> C["返回接口ID列表<br/>静态数据"]
    C --> D["数据库<br/>批量查询"]
    D --> E["返回完整接口信息<br/>动态数据"]
    E --> F["对比验证<br/>ES ID vs DB ID"]
    F --> G{ID是否<br/>存在?}
    G -->|存在| H["使用DB数据"]
    G -->|不存在| I["删除ES中的数据<br/>保持一致性"]
    H --> J["返回最终结果"]
    I --> J
```

**优势**
- 搜索快速：ES全文搜索性能优异
- 数据一致：DB存储最新数据
- 自动清理：发现过期数据自动删除
- 降低成本：减少DB查询压力

## 6. 核心代码位置

| 组件 | 文件路径 |
|------|---------|
| 搜索控制器 | `api-backend/api-service/src/main/java/com/cui/project/controller/InterfaceInfoController.java` |
| 搜索服务 | `api-backend/api-service/src/main/java/com/cui/project/service/impl/InterfaceInfoServiceImpl.java` |
| 查询请求DTO | `api-backend/api-service/src/main/java/com/cui/project/model/dto/interfaceInfo/InterfaceInfoQueryRequest.java` |
| ES文档DTO | `api-backend/api-service/src/main/java/com/cui/project/model/dto/interfaceInfo/InterfaceInfoEsDTO.java` |
| 前端API调用 | `api-frontend/src/services/api-backend/interfaceInfoController.ts` |

## 7. 搜索类型对比

| 搜索方式 | 适用场景 | 性能 | 功能 |
|---------|---------|------|------|
| **ES全文搜索** | 复杂查询、模糊搜索 | 高 | 支持分词、相关度排序 |
| **数据库LIKE** | 简单查询、精确匹配 | 中 | 支持模糊匹配、排序 |
| **缓存查询** | 热点数据、频繁访问 | 最高 | 支持快速查询 |

## 8. 异常处理流程

```mermaid
graph TD
    A["接收搜索请求"] --> B{参数<br/>有效?}
    B -->|否| C["返回400<br/>参数错误"]
    B -->|是| D{用户<br/>已登录?}
    D -->|否| E["返回401<br/>未登录"]
    D -->|是| F{pageSize<br/>≤ 30?}
    F -->|否| G["返回400<br/>防爬虫限制"]
    F -->|是| H["执行ES查询"]
    H --> I{查询<br/>成功?}
    I -->|否| J["返回500<br/>查询失败"]
    I -->|是| K["返回200<br/>搜索结果"]
```

## 9. 性能优化

### 9.1 查询优化

| 优化策略 | 说明 | 效果 |
|---------|------|------|
| **ES全文搜索** | 使用倒排索引 | 快速检索 |
| **批量查询** | 使用selectBatchIds | 减少DB查询次数 |
| **动静分离** | ES存静态，DB存动态 | 降低DB压力 |
| **分页限制** | 最大30条/页 | 防止大量数据传输 |
| **查询超时** | 3秒超时 | 防止长时间等待 |

### 9.2 缓存策略

- 接口信息缓存：热点接口缓存到Redis
- 搜索结果缓存：热门搜索词缓存结果
- 用户信息缓存：减少数据库查询

## 10. 监控指标

| 指标 | 说明 | 告警阈值 |
|------|------|---------|
| 搜索响应时间 | 平均搜索耗时 | > 1秒 |
| ES查询失败率 | 查询失败 / 总查询 | > 1% |
| 数据库查询耗时 | 批量查询平均耗时 | > 500ms |
| 搜索结果准确率 | 用户满意度 | < 90% |
| 爬虫攻击检测 | pageSize超限请求 | > 0 |

## 11. 防爬虫机制

```
请求限制：
  • 单次pageSize最大30
  • 防止一次性获取大量数据

速率限制：
  • 可配合限流系统
  • 防止频繁搜索

日志记录：
  • 记录异常搜索行为
  • 便于事后分析
```

## 12. 数据一致性保证

```mermaid
graph TD
    A["ES中有数据"] --> B["DB中查询"]
    B --> C{ID是否<br/>存在?}
    C -->|存在| D["✅ 数据一致<br/>使用DB数据"]
    C -->|不存在| E["❌ 数据不一致<br/>ES中为过期数据"]
    E --> F["删除ES中的数据"]
    F --> G["保持一致性"]
```

## 13. 搜索最佳实践

### 13.1 用户搜索建议

- 使用关键词搜索获得更好结果
- 利用筛选条件精确查询
- 查看搜索结果的相关度排序
- 保存常用搜索

### 13.2 开发者集成建议

```javascript
// 构造搜索请求
const params = {
  current: 1,
  pageSize: 10,
  searchText: "用户信息",
  sortField: "createTime",
  sortOrder: "desc"
};

// 发送搜索请求
const response = await searchListInterfaceInfoByPageUsingGet(params);

// 处理搜索结果
if (response.code === 0) {
  const { records, total, pages } = response.data;
  // 显示接口列表
  // 显示分页信息
}
```

### 13.3 性能调优建议

- 定期优化ES索引
- 监控查询性能
- 清理过期数据
- 调整分页大小
- 使用缓存

## 14. 故障恢复

| 故障 | 表现 | 恢复方案 |
|------|------|---------|
| ES不可用 | 搜索失败 | 降级到数据库查询 |
| 数据库连接失败 | 无法获取动态数据 | 返回ES结果 |
| 索引不存在 | 搜索返回空 | 重建索引 |
| 数据不一致 | 搜索结果异常 | 自动删除过期数据 |

## 15. 扩展功能建议

- 支持高级搜索语法
- 支持搜索建议/自动完成
- 支持搜索历史记录
- 支持个性化搜索排序
- 支持搜索分析和统计
- 支持接口分类浏览
- 支持热门接口推荐
- 支持搜索结果导出
