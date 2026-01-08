# UC-个性化推荐 时序图

## 1. 个性化推荐完整流程时序图

```mermaid
sequenceDiagram
    participant User as 用户
    participant Frontend as 前端应用
    participant Controller as RecommendController
    participant Service as RecommendService
    participant LogMapper as InterfaceInfoLogMapper<br/>调用日志查询
    participant FavMapper as UserInterfaceFavoriteMapper<br/>收藏查询
    participant ItemNeighbors as ItemNeighbors<br/>接口邻居表
    participant TfidfUtil as TfidfUtil<br/>TF-IDF工具
    participant ItemPopularity as ItemPopularity<br/>热度表
    participant Database as 数据库

    User->>Frontend: 1. 进入首页/推荐页面

    Frontend->>Controller: 2. GET /reco/list?topK=10

    Controller->>Controller: 3. 参数验证<br/>topK默认值10

    Controller->>Controller: 4. 获取登录用户<br/>userService.getLoginUser()

    Controller->>Service: 5. 调用推荐服务<br/>recommendForUser(userId, topK)

    Service->>LogMapper: 6. 查询用户近60天调用日志<br/>SELECT * FROM interface_info_log<br/>WHERE user_id = ? AND create_time >= now-60d

    LogMapper->>Database: 查询调用日志

    Database-->>LogMapper: 返回日志列表

    LogMapper-->>Service: 返回List<InterfaceInfoLog>

    Service->>Service: 7. 过滤成功调用<br/>code == 200

    Service->>Service: 8. 构造用户偏好<br/>Map<interfaceId, score>
    Note over Service: 成功调用权重：W_CALL = 1.0

    Service->>FavMapper: 9. 查询用户收藏<br/>SELECT * FROM user_interface_favorite<br/>WHERE user_id = ? AND status = 1

    FavMapper->>Database: 查询收藏记录

    Database-->>FavMapper: 返回收藏列表

    FavMapper-->>Service: 返回List<UserInterfaceFavorite>

    Service->>Service: 10. 更新用户偏好<br/>添加收藏权重
    Note over Service: 收藏权重：W_FAV = 6.0<br/>（权重大于调用）

    Service->>Service: 11. 记录已使用/收藏接口<br/>Set<Long> used

    Service->>Service: 12. 协同过滤召回（CF）
    Note over Service: 遍历用户偏好中的每个种子接口：<br/>• 查询接口邻居表<br/>• 累加邻居分数<br/>• 过滤已使用接口

    loop 遍历用户偏好的种子接口
        Service->>ItemNeighbors: 13a. 获取接口邻居表<br/>itemNeighbors.getIfPresent(interfaceId)

        ItemNeighbors-->>Service: 13b. 返回邻居表<br/>Map<Long, Double>

        Service->>Service: 13c. 计算权重<br/>weight = log(2 + preference)

        Service->>Service: 13d. 累加邻居分数<br/>CF_score += weight * similarity
    end

    Service->>Service: 14. 内容相似召回（TF-IDF）
    Note over Service: 取用户偏好Top5作为种子：<br/>• 使用TF-IDF计算相似接口<br/>• 取相似度Top50<br/>• 累加相似度分数

    loop 遍历偏好Top5种子
        Service->>TfidfUtil: 15a. 获取相似接口<br/>topKSimilar(seed, 50)

        TfidfUtil->>TfidfUtil: 15b. 计算余弦相似度<br/>cos(seed_vector, other_vector)

        TfidfUtil-->>Service: 15c. 返回相似接口<br/>Map<Long, Double>

        Service->>Service: 15d. 累加相似度分数<br/>content_score += similarity
    end

    Service->>Service: 16. 热度兜底（Popularity）
    Note over Service: 获取近7天EMA热度表：<br/>• 用于冷启动<br/>• 用于候选不足补充

    Service->>ItemPopularity: 17. 获取热度表<br/>itemPopularity

    ItemPopularity-->>Service: 18. 返回热度表<br/>Map<Long, Double>

    Service->>Service: 19. 融合打分
    Note over Service: score = W_CF*CF + W_CONTENT*Content<br/>+ W_POP*Popularity<br/>+ (有收藏史?W_FAV_BONUS:0)

    Service->>Service: 20. 过滤已使用接口<br/>去除used集合中的接口

    alt 融合分数为空（冷启动）
        Service->>Service: 21a. 返回热度榜Top-K<br/>热门推荐兜底
    else 融合分数不为空
        Service->>Service: 21b. 排序并截断<br/>按分数降序取Top-K
    end

    Service->>Service: 22. 构造推荐结果<br/>List<RecommendItem>
    Note over Service: 推荐理由：<br/>• "与你常用/收藏接口相似"<br/>• "内容相似"<br/>• "热门推荐"

    Service-->>Controller: 23. 返回推荐列表

    Controller->>Controller: 24. 提取接口ID列表<br/>List<Long> interfaceIds

    Controller->>Database: 25. 批量查询接口信息<br/>SELECT id, name, imageUrl<br/>WHERE id IN (...)

    Database-->>Controller: 26. 返回接口信息

    Controller-->>Frontend: 27. HTTP 200<br/>+ 推荐接口列表

    Frontend->>Frontend: 28. 渲染推荐结果<br/>显示接口卡片

    Frontend-->>User: 29. 显示个性化推荐
```

## 2. 模型重建流程时序图

```mermaid
sequenceDiagram
    participant Scheduler as 定时调度器<br/>@Scheduled
    participant Service as RecommendService<br/>rebuildModels()
    participant InfoMapper as InterfaceInfoMapper
    participant LogMapper as InterfaceInfoLogMapper
    participant FavMapper as UserInterfaceFavoriteMapper
    participant TfidfUtil as TfidfUtil
    participant Database as 数据库
    participant AlertHelper as AlertHelper<br/>告警助手

    Scheduler->>Service: 1. 触发模型重建<br/>每5分钟执行一次

    Service->>Service: 2. 初始化时间范围<br/>t30d = now - 30天<br/>t7d = now - 7天

    Service->>InfoMapper: 3. 查询所有接口<br/>SELECT * FROM interface_info

    InfoMapper->>Database: 查询接口列表

    Database-->>InfoMapper: 返回接口列表

    InfoMapper-->>Service: 返回List<InterfaceInfo>

    Service->>Service: 4. 构造TF-IDF文档<br/>name + description

    Service->>TfidfUtil: 5. 训练TF-IDF<br/>fit(docs)

    TfidfUtil->>TfidfUtil: 6. 分词处理<br/>中文逐字/英文按词

    TfidfUtil->>TfidfUtil: 7. 统计DF<br/>文档频次

    TfidfUtil->>TfidfUtil: 8. 计算TF-IDF向量<br/>tfidf(t,d) = tf(t,d) * log((N+1)/df(t))

    TfidfUtil->>TfidfUtil: 9. L2归一化<br/>normalize(vector)

    TfidfUtil-->>Service: 10. 训练完成

    Service->>LogMapper: 11. 查询近30天调用日志<br/>SELECT * FROM interface_info_log<br/>WHERE create_time >= now-30d

    LogMapper->>Database: 查询日志

    Database-->>LogMapper: 返回日志列表

    LogMapper-->>Service: 返回List<InterfaceInfoLog>

    Service->>Service: 12. 过滤成功调用<br/>code == 200

    Service->>FavMapper: 13. 查询所有有效收藏<br/>SELECT * FROM user_interface_favorite<br/>WHERE status = 1

    FavMapper->>Database: 查询收藏

    Database-->>FavMapper: 返回收藏列表

    FavMapper-->>Service: 返回List<UserInterfaceFavorite>

    Service->>Service: 14. 构造用户-接口偏好矩阵<br/>Map<userId, Map<interfaceId, score>>

    Service->>Service: 15. 添加调用权重<br/>score += W_CALL

    Service->>Service: 16. 添加收藏权重<br/>score += W_FAV

    Service->>Service: 17. ItemCF共现统计<br/>遍历用户偏好矩阵

    Service->>Service: 18. 计算共现矩阵<br/>co[a][b] = Σ(log(2+pref_a) * log(2+pref_b))

    Service->>Service: 19. 计算自范数<br/>norm[a] = Σ(log(2+pref_a)²)

    Service->>Service: 20. 相似度归一化<br/>sim(a,b) = co[a][b] / sqrt(norm[a]*norm[b])

    Service->>Service: 21. 截断Top50<br/>保留相似度最高的50个邻居

    Service->>Service: 22. 更新邻居表<br/>itemNeighbors.putAll(neigh)

    Service->>LogMapper: 23. 查询近7天调用日志<br/>SELECT * FROM interface_info_log<br/>WHERE create_time >= now-7d

    LogMapper->>Database: 查询日志

    Database-->>LogMapper: 返回日志列表

    LogMapper-->>Service: 返回List<InterfaceInfoLog>

    Service->>Service: 24. 按时间排序<br/>sort by create_time ASC

    Service->>Service: 25. 计算EMA热度<br/>EMA_t = α*x_t + (1-α)*EMA_{t-1}
    Note over Service: α = 0.3（平滑系数）<br/>x_t = 1（调用或收藏）

    Service->>FavMapper: 26. 查询近7天收藏<br/>SELECT * FROM user_interface_favorite<br/>WHERE update_time >= now-7d

    FavMapper->>Database: 查询收藏

    Database-->>FavMapper: 返回收藏列表

    FavMapper-->>Service: 返回List<UserInterfaceFavorite>

    Service->>Service: 27. 累加收藏热度<br/>EMA += α*1.0

    Service->>Service: 28. 更新热度表<br/>itemPopularity.putAll(ema)

    Service->>Service: 29. 记录模型规模<br/>items数量、neighbors数量

    alt 重建耗时 > 2分钟
        Service->>AlertHelper: 30a. 发送告警<br/>模型重建过慢
        AlertHelper-->>Service: 告警发送完成
    end

    Service->>Service: 31. 模型重建完成
```

## 3. 推荐算法详解

### 3.1 ItemCF（基于物品的协同过滤）

```
步骤1：构造用户-接口偏好矩阵
  用户1: {接口A: 7, 接口B: 1, 接口C: 1}
  用户2: {接口A: 1, 接口D: 6}
  用户3: {接口B: 6, 接口C: 1, 接口E: 1}

步骤2：计算接口共现
  接口A和B共现于用户1
  接口A和C共现于用户1
  接口B和C共现于用户1和用户3
  ...

步骤3：计算相似度
  sim(A,B) = co(A,B) / sqrt(norm(A)*norm(B))

步骤4：生成邻居表
  接口A: {B: 0.8, C: 0.7, D: 0.5, ...}（Top50）
  接口B: {A: 0.8, C: 0.9, E: 0.6, ...}（Top50）
  ...

步骤5：推荐时查询
  用户偏好: {接口A: 7, 接口B: 1}
  从A的邻居表查询: {C: 0.7, D: 0.5, ...}
  从B的邻居表查询: {C: 0.9, E: 0.6, ...}
  累加分数: C = 0.7*log(9) + 0.9*log(2) = ...
```

### 3.2 TF-IDF内容相似

```
步骤1：分词
  接口A: "获取用户信息" → ["获", "取", "用", "户", "信", "息"]
  接口B: "用户详情查询" → ["用", "户", "详", "情", "查", "询"]

步骤2：计算TF-IDF
  TF(词, 文档) = 词频 / 文档长度
  IDF(词) = log((N+1) / DF(词))
  TF-IDF = TF * IDF

步骤3：L2归一化
  vector_A = normalize([tfidf_获, tfidf_取, ...])

步骤4：计算余弦相似度
  cos(A, B) = (A·B) / (|A|*|B|)

步骤5：取Top50相似接口
  相似度排序，取前50个
```

### 3.3 热度计算（EMA）

```
EMA（指数滑动平均）
  EMA_t = α * x_t + (1-α) * EMA_{t-1}
  
其中：
  α = 0.3（平滑系数）
  x_t = 1（调用或收藏）
  EMA_{t-1} = 上一时刻的热度

示例：
  时刻1：x=1, EMA = 0.3*1 + 0.7*0 = 0.3
  时刻2：x=0, EMA = 0.3*0 + 0.7*0.3 = 0.21
  时刻3：x=1, EMA = 0.3*1 + 0.7*0.21 = 0.447
  ...
```

## 4. 推荐权重配置

| 权重 | 默认值 | 说明 |
|------|--------|------|
| W_CF | 0.55 | 协同过滤权重 |
| W_CONTENT | 0.30 | 内容相似权重 |
| W_POP | 0.10 | 热度权重 |
| W_FAV_BONUS | 0.05 | 有收藏史用户加成 |
| W_CALL | 1.0 | 成功调用权重 |
| W_FAV | 6.0 | 收藏权重（>调用） |

## 5. 推荐结果数据结构

### 5.1 RecommendItem

```json
{
  "interfaceId": 12345,
  "score": 8.5,
  "reason": "与你常用/收藏接口相似",
  "tag": "similar"
}
```

### 5.2 推荐理由和标签

| 理由 | 标签 | 说明 |
|------|------|------|
| 与你常用/收藏接口相似 | similar | CF或内容相似 |
| 内容相似 | similar | TF-IDF相似 |
| 热门推荐 | hot | 热度兜底 |

## 6. 冷启动处理

```
场景1：新用户（无调用/收藏）
  → CF和内容相似都为空
  → 返回热度榜Top-K
  → 推荐理由："热门推荐"

场景2：轻度用户（少量调用/收藏）
  → CF和内容相似候选有限
  → 热度兜底补充候选
  → 混合推荐

场景3：活跃用户（大量调用/收藏）
  → CF和内容相似候选丰富
  → 热度兜底作为备选
  → 个性化推荐
```

## 7. 核心代码位置

| 组件 | 文件路径 |
|------|---------|
| 推荐控制器 | `api-backend/api-service/src/main/java/com/cui/project/controller/RecommendController.java` |
| 推荐服务 | `api-backend/api-service/src/main/java/com/cui/project/recommend/service/impl/RecommendServiceImpl.java` |
| TF-IDF工具 | `api-backend/api-service/src/main/java/com/cui/project/recommend/util/TfidfUtil.java` |
| 推荐项DTO | `api-backend/api-service/src/main/java/com/cui/project/recommend/model/dto/RecommendItem.java` |

## 8. 性能优化

### 8.1 内存优化

| 优化策略 | 说明 |
|---------|------|
| 邻居表Top50截断 | 减少内存占用 |
| 内容相似Top50截断 | 限制计算量 |
| 缓存过期时间 | 邻居表10分钟过期 |
| 并发哈希表 | 线程安全，读多写少 |

### 8.2 计算优化

| 优化策略 | 说明 |
|---------|------|
| 异步重建 | 使用专用线程池 |
| 定时重建 | 5分钟更新一次 |
| Log缩放 | 抑制重度用户影响 |
| 权重融合 | 多源融合提高准确度 |

## 9. 监控指标

| 指标 | 说明 | 告警阈值 |
|------|------|---------|
| 模型重建耗时 | 重建所需时间 | > 2分钟 |
| 推荐准确率 | 用户点击率 | < 10% |
| 冷启动比例 | 新用户占比 | > 30% |
| 推荐多样性 | 推荐接口种类 | < 5种 |
| 模型规模 | 接口数、邻居数 | 监控增长 |

## 10. 收藏功能

### 10.1 收藏/取消收藏

```
POST /reco/favorite/toggle
{
  "userId": 123,
  "interfaceId": 456,
  "enable": true  // true=收藏, false=取消
}
```

### 10.2 幂等性保证

```
逻辑：
  1. 查询是否已有记录
  2. 无记录 → 插入新记录
  3. 有记录 → 更新status字段
  
结果：
  • 多次收藏 = 一次收藏
  • 多次取消 = 一次取消
  • 收藏后取消 = 最终取消
```

## 11. 异常处理

```mermaid
graph TD
    A["推荐请求"] --> B{用户<br/>已登录?}
    B -->|否| C["返回401<br/>未登录"]
    B -->|是| D["调用推荐服务"]
    D --> E{查询<br/>成功?}
    E -->|否| F["返回500<br/>查询失败"]
    E -->|是| G["构造推荐结果"]
    G --> H{结果<br/>为空?}
    H -->|是| I["返回空列表"]
    H -->|否| J["返回推荐列表"]
```

## 12. 最佳实践

### 12.1 用户体验

- 推荐理由清晰：告诉用户为什么推荐
- 多样性保证：避免重复推荐
- 个性化程度：根据用户行为调整
- 冷启动处理：新用户也有推荐

### 12.2 开发者集成

```javascript
// 获取推荐列表
const response = await getRecommendationList(topK);

// 处理推荐结果
if (response.code === 0) {
  const recommendations = response.data;
  // 显示推荐接口
  recommendations.forEach(item => {
    console.log(`${item.name} - ${item.reason}`);
  });
}

// 收藏接口
await toggleFavorite({
  userId: user.id,
  interfaceId: interface.id,
  enable: true
});
```

### 12.3 性能调优

- 定期监控模型重建耗时
- 调整权重参数优化效果
- 监控推荐准确率
- 分析用户反馈

## 13. 故障恢复

| 故障 | 表现 | 恢复方案 |
|------|------|---------|
| 模型重建失败 | 推荐结果过期 | 使用上一次模型 |
| 数据库查询失败 | 无法获取用户偏好 | 返回热度榜 |
| TF-IDF计算异常 | 内容相似失败 | 跳过内容召回 |
| 内存不足 | 邻居表加载失败 | 清理过期缓存 |

## 14. 扩展功能建议

- 支持多种推荐策略切换
- 支持A/B测试对比
- 支持用户反馈学习
- 支持实时推荐更新
- 支持推荐原因解释
- 支持推荐多样性控制
- 支持推荐排序自定义
- 支持推荐去重和去噪

## 15. 算法对比

| 算法 | 优点 | 缺点 | 适用场景 |
|------|------|------|---------|
| **ItemCF** | 推荐多样性好 | 冷启动差 | 活跃用户 |
| **TF-IDF** | 内容相关性强 | 依赖文本质量 | 新接口推广 |
| **热度** | 简单高效 | 个性化差 | 冷启动/新用户 |
| **混合** | 综合优势 | 参数调优复杂 | 生产环境 |
