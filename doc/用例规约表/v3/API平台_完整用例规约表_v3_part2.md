# API 开放平台 完整用例规约表 v3（第二部分）

---

# 个性化推荐

## UC-19 个性化推荐列表

| 字段 | 内容 |
| --- | --- |
| **用例编号** | UC-19 |
| **用例名称** | 个性化推荐列表 |
| **角色** | 用户 |
| **前置条件** | 已登录 |
| **基本事件流** | 1. 用户访问首页或推荐页面。<br>2. 系统获取登录用户 ID。<br>3. 调用 recommendService.recommendForUser(userId, topK)，执行推荐主流程：<br>   a. 查询用户近 60 天的成功调用日志（code=200）。<br>   b. 查询用户的有效收藏记录（status=1）。<br>   c. 构造用户偏好 Map：调用权重 W_CALL=1.0，收藏权重 W_FAV=6.0。<br>   d. 执行协同过滤（CF）召回：遍历用户偏好中的"种子接口"，查询其相似邻居表（ItemNeighbors），对邻居分数加权累加。<br>   e. 执行内容相似召回：取用户偏好 Top5 接口作为内容种子，使用 TF-IDF 余弦相似度查询相似接口。<br>   f. 热度兜底：使用近 7 天 EMA 热度表（itemPopularity）。<br>   g. 融合打分：score = W_CF*CF + W_CONTENT*Content + W_POP*Popularity。<br>   h. 过滤已使用/收藏的接口。<br>   i. 排序并截断 TopK。<br>4. 根据推荐 ID 列表查询接口基本信息（id、name、imageUrl）。<br>5. 返回推荐接口列表。 |
| **可选事件流** | 1. 用户未登录：getLoginUser 抛异常。<br>2. 用户无历史行为（冷启动）：使用热度榜兜底。<br>3. 无推荐结果：返回空数组。 |
| **后置条件** | 无 |
| **数据说明** | 入参：topK（返回数量，默认 10）。<br>出参：List<InterfaceInfo>（id、name、imageUrl）。 |
| **设计约束** | 1. 接口：GET /reco/list。<br>2. 推荐算法：ItemCF + TF-IDF + 热度融合。<br>3. 权重：W_CF=0.55, W_CONTENT=0.30, W_POP=0.10, W_FAV_BONUS=0.05。<br>4. 依赖：itemNeighbors、tfidf、itemPopularity。<br>5. 冷启动处理：无历史时返回热度 Top-K。 |

---

## UC-20 推荐模型重建

| 字段 | 内容 |
| --- | --- |
| **用例编号** | UC-20 |
| **用例名称** | 推荐模型重建 |
| **角色** | 管理员 |
| **前置条件** | 已登录；管理员权限 |
| **基本事件流** | 1. 管理员点击"重建推荐模型"。<br>2. 系统调用 recommendService.rebuildModels()（异步执行）。<br>3. 执行模型重建流程：<br>   a. 加载全部接口及其文本（name + description）。<br>   b. 使用 TF-IDF 工具训练向量模型。<br>   c. 保存接口 ID 全集（allInterfaceIds）。<br>   d. 查询近 30 天成功调用日志（code=200）。<br>   e. 查询全部有效收藏记录（status=1）。<br>   f. 构造用户-接口偏好矩阵：调用权重 W_CALL=1.0，收藏权重 W_FAV=6.0。<br>   g. 计算 ItemCF 共现矩阵：遍历每个用户的偏好，对其使用过的接口两两配对，累计共现强度（log 缩放）。<br>   h. 共现矩阵归一化：使用"伪向量余弦"相似度 sim(a,b) = co(a,b)/sqrt(norm(a)·norm(b))。<br>   i. 截断邻居表：每个接口保留相似度最高的 Top50 邻居。<br>   j. 更新内存邻居表（itemNeighbors）。<br>   k. 计算近 7 天 EMA 热度：EMA_t = α·x_t + (1-α)·EMA_{t-1}（α=0.3）。<br>   l. 收藏也计入热度（近 7 天新增/更新的收藏）。<br>   m. 更新内存热度表（itemPopularity）。<br>   n. 记录重建耗时，若超过 2 分钟发送告警邮件。<br>4. 返回 "ok"。 |
| **可选事件流** | 1. 重建过程异常：捕获异常，记录日志，发送告警邮件。<br>2. 重建耗时过长（>2 分钟）：发送性能告警邮件。 |
| **后置条件** | 推荐模型（邻居表、TF-IDF 向量、热度表）被重建。 |
| **数据说明** | 入参：无。<br>出参：String("ok")。 |
| **设计约束** | 1. 接口：POST /reco/rebuild。<br>2. @AuthCheck(mustRole="admin")。<br>3. 异步执行：@Async("recommendExecutor")。<br>4. 定时执行：每 5 分钟自动重建。<br>5. 告警：CommonAlertHelper（邮件通知）。 |

---

## UC-21 智能运营位

| 字段 | 内容 |
| --- | --- |
| **用例编号** | UC-21 |
| **用例名称** | 智能运营位（趋势/飙升/新品） |
| **角色** | 用户 |
| **前置条件** | 已登录 |
| **基本事件流** | 1. 用户访问首页或运营位展示页面。<br>2. 系统调用 placementService.placementsForUser(userId, eachTopK)。<br>3. 执行三类位的计算：<br>   **趋势榜**：近 7 天成功调用与收藏事件做 EMA（α=0.3），按热度降序 TopK。<br>   **飙升榜**：最近 24h 与前 24h 的调用次数做相对涨幅 (late-early)/(early+5)，降序 TopK。<br>   **新品**：按 interface_info.createTime 筛选近 14 天，时间倒序 TopK。<br>4. 合并三类位的结果。<br>5. 返回综合运营位列表（前端按 slot 分组展示）。 |
| **可选事件流** | 1. 某类位无数据：该类位为空。<br>2. 全部位无数据：返回空列表。 |
| **后置条件** | 无 |
| **数据说明** | 入参：eachTopK（每类位的数量，默认 5）。<br>出参：List<PlacementItem>（包含 trend、surge、new 三类）。 |
| **设计约束** | 1. 接口：GET /reco/placements。<br>2. 三类位独立计算，合并返回。<br>3. 前端按 slot 分组展示。 |

---

## UC-22 收藏/取消收藏

| 字段 | 内容 |
| --- | --- |
| **用例编号** | UC-22 |
| **用例名称** | 收藏/取消收藏接口 |
| **角色** | 用户/管理员 |
| **前置条件** | 已登录；anyRole={admin, default} |
| **基本事件流** | 1. 用户在接口详情页点击收藏/取消收藏按钮。<br>2. 前端发送 POST 请求，请求体包含：userId、interfaceId、enable（true=收藏, false=取消）。<br>3. 系统调用 recommendService.favorite(userId, interfaceId, enable)。<br>4. 执行幂等收藏逻辑：<br>   a. 按 userId + interfaceId 查询 UserInterfaceFavorite 表。<br>   b. 若无记录，插入新记录：status = enable ? 1 : 0。<br>   c. 若有记录，更新 status = enable ? 1 : 0。<br>5. 返回 "ok"。 |
| **可选事件流** | 1. userId 或 interfaceId 缺失：抛错。<br>2. 数据库操作异常：抛异常。 |
| **后置条件** | UserInterfaceFavorite 表更新；用户收藏状态变化；后续推荐会考虑新的收藏信息。 |
| **数据说明** | 入参：userId、interfaceId、enable。<br>出参：String("ok")。 |
| **设计约束** | 1. 接口：POST /reco/favorite/toggle。<br>2. @AuthCheck(anyRole={admin, default})。<br>3. 幂等设计：重复操作不会产生重复记录。<br>4. 权重：收藏权重 W_FAV=6.0（> 调用权重 W_CALL=1.0）。 |

---

# 流量预测与可视化

## UC-23 流量预测图表（历史+预测）

| 字段 | 内容 |
| --- | --- |
| **用例编号** | UC-23 |
| **用例名称** | 流量预测图表 |
| **角色** | 用户/管理员 |
| **前置条件** | 已登录；接口存在；权限符合 type |
| **基本事件流** | 1. 用户在接口详情页或分析页面请求预测图表。<br>2. 系统接收查询请求，包含：interfaceId、type、queryType、timeGranularity、modelType、includeConfidence。<br>3. 执行参数校验。<br>4. 校验权限：<br>   - type=0（use）：查询当前用户使用过的接口。<br>   - type=1（upload）：查询当前用户上传的接口。<br>   - type=2（all）：查询全部接口（需管理员权限）。<br>5. 设置查询时间范围：<br>   - 历史数据：startTime（默认 7 天前）到 now。<br>   - 预测数据：now 到 endTime（默认 1 天后）。<br>6. 根据 type 选择查询维度。<br>7. 查询历史流量数据（按 queryType 过滤）。<br>8. 查询预测流量数据（按 modelType 过滤，若指定）。<br>9. 构造图表数据（TrafficForecastChartVO）。<br>10. 返回图表数据。 |
| **可选事件流** | 1. 参数非法：抛 PARAMS_ERROR。<br>2. 接口不存在：抛 NOT_FOUND_ERROR。<br>3. 权限不足：抛 NO_AUTH_ERROR。<br>4. 用户未上传过该接口（type=0/1）：抛 NOT_FOUND_ERROR。<br>5. 无历史数据：返回空历史序列。<br>6. 无预测数据：返回空预测序列。 |
| **后置条件** | 无 |
| **数据说明** | 入参：TrafficForecastQueryRequest（interfaceId、type、queryType、timeGranularity、modelType、includeConfidence、startTime、endTime）。<br>出参：TrafficForecastChartVO（时间序列、历史数据、预测数据、置信区间）。 |
| **设计约束** | 1. 接口：POST /traffic/forecast/chart。<br>2. 支持用户维度和全局维度查询。<br>3. 支持多种查询类型和时间粒度。<br>4. 支持多种预测模型。<br>5. 可选置信区间展示。 |

---

## UC-24 热门接口预测排行

| 字段 | 内容 |
| --- | --- |
| **用例编号** | UC-24 |
| **用例名称** | 热门接口预测排行 |
| **角色** | 用户/管理员 |
| **前置条件** | 已登录；权限符合 type |
| **基本事件流** | 1. 用户在首页 Dashboard 或分析页面请求热门接口预测排行。<br>2. 系统接收查询请求，包含：topN（默认 10）、hours（默认 24）、type。<br>3. 参数校验。<br>4. 计算查询时间范围：startTime = now，endTime = now + hours。<br>5. 根据 type 选择查询维度。<br>6. 查询预测数据（按接口 ID 范围）。<br>7. 按接口 ID 分组，计算每个接口的总预测流量（求和）。<br>8. 排序并获取 Top-N。<br>9. 查询接口详细信息。<br>10. 构造 TrafficForecastVo 列表。<br>11. 返回排行列表。 |
| **可选事件流** | 1. 参数非法：抛 PARAMS_ERROR。<br>2. 权限不足：抛 NO_AUTH_ERROR。<br>3. 用户无接口：返回空列表。<br>4. 无预测数据：返回空列表。 |
| **后置条件** | 无 |
| **数据说明** | 入参：topN（默认 10）、hours（默认 24）、type。<br>出参：List<TrafficForecastVo>（interfaceId、interfaceName、predictedRequestCount、timeLabel、modelType、accuracyScore、confidenceLower、confidenceUpper）。 |
| **设计约束** | 1. 接口：GET /traffic/forecast/top。<br>2. 支持用户维度和全局维度查询。<br>3. 按预测流量总和排序。<br>4. 返回 TopN 接口。 |

---

## UC-25 流量统计摘要

| 字段 | 内容 |
| --- | --- |
| **用例编号** | UC-25 |
| **用例名称** | 流量统计摘要 |
| **角色** | 用户/管理员 |
| **前置条件** | 已登录；接口存在；权限符合 type |
| **基本事件流** | 1. 用户在接口详情页的统计卡片请求流量摘要。<br>2. 系统接收查询请求，包含：interfaceId、days（默认 7）、type。<br>3. 参数校验。<br>4. 权限校验。<br>5. 计算查询时间范围：<br>   - 历史：startTime = now - days，endTime = now。<br>   - 预测：startTime = now，endTime = now + days。<br>6. 查询历史流量数据。<br>7. 查询预测流量数据。<br>8. 计算统计指标：<br>   - avgHistorical：历史平均流量。<br>   - maxHistorical：历史最大流量。<br>   - avgForecast：预测平均流量。<br>   - maxForecast：预测最大流量。<br>   - peakTime：预测峰值时间。<br>   - growthRate：流量增长率 = (avgForecast - avgHistorical) / avgHistorical * 100%。<br>9. 返回摘要。 |
| **可选事件流** | 1. 参数非法：抛 PARAMS_ERROR。<br>2. 接口不存在：抛 NOT_FOUND_ERROR。<br>3. 权限不足：抛 NO_AUTH_ERROR。<br>4. 用户未上传过该接口（type=0/1）：抛 NOT_FOUND_ERROR。<br>5. 无历史数据：avgHistorical、maxHistorical 为 0。<br>6. 无预测数据：avgForecast、maxForecast、peakTime 为 0/null。 |
| **后置条件** | 无 |
| **数据说明** | 入参：interfaceId、days（默认 7）、type。<br>出参：TrafficForecastChartVO.TrafficSummary（avgHistorical、maxHistorical、avgForecast、maxForecast、peakTime、growthRate）。 |
| **设计约束** | 1. 接口：GET /traffic/forecast/summary/{interfaceId}。<br>2. 支持用户维度和全局维度查询。<br>3. 统计指标精度：2 位小数。<br>4. 增长率计算：避免分母为 0。 |

---

## UC-26 实时流量监控

| 字段 | 内容 |
| --- | --- |
| **用例编号** | UC-26 |
| **用例名称** | 实时流量监控 |
| **角色** | 用户/管理员 |
| **前置条件** | 已登录；权限符合 type |
| **基本事件流** | 1. 用户在实时监控页面请求最近 1 小时的流量数据。<br>2. 系统接收查询请求，包含：interfaceId（可选）、type。<br>3. 参数校验。<br>4. 计算查询时间范围：startTime = now - 1 hour，endTime = now。<br>5. 根据 type 选择查询维度。<br>6. 查询实际流量数据（按接口 ID 范围和时间范围）。<br>7. 查询预测流量数据（按接口 ID 范围和时间范围）。<br>8. 构造时间-实际流量映射（按时间分组，HH:mm 格式）。<br>9. 构造时间-预测流量映射（按时间分组，HH:mm 格式）。<br>10. 合并实际与预测数据（遍历所有时间点和接口）。<br>11. 返回对比列表。 |
| **可选事件流** | 1. 参数非法：抛 PARAMS_ERROR。<br>2. 权限不足：抛 NO_AUTH_ERROR。<br>3. 用户无接口：返回空列表。<br>4. 无实际数据：返回空列表。<br>5. 无预测数据：返回空列表。 |
| **后置条件** | 无 |
| **数据说明** | 入参：interfaceId（可选）、type。<br>出参：List<TrafficForecastVo>（包含实际和预测流量对比）。 |
| **设计约束** | 1. 接口：GET /traffic/forecast/realtime。<br>2. 时间范围：最近 1 小时。<br>3. 时间粒度：分钟级（HH:mm）。<br>4. 支持按接口过滤（可选）。<br>5. 支持用户维度和全局维度查询。 |

---

# 管理员功能

## UC-27 分页获取接口列表（管理员）

| 字段 | 内容 |
| --- | --- |
| **用例编号** | UC-27 |
| **用例名称** | 分页获取接口列表 |
| **角色** | 管理员 |
| **前置条件** | 已登录；管理员权限 |
| **基本事件流** | 1. 管理员请求接口列表，传入分页参数。<br>2. 校验分页参数与上限。<br>3. 构造查询条件。<br>4. 返回分页结果。 |
| **可选事件流** | 1. 非管理员访问：抛 NO_AUTH_ERROR。<br>2. 参数超限：抛 PARAMS_ERROR。 |
| **后置条件** | 无 |
| **数据说明** | 入参：current、pageSize、sortField、sortOrder。出参：Page<InterfaceInfo>。 |
| **设计约束** | 接口 GET /interfaceInfo/list/page；@AuthCheck(mustRole=admin)。 |

---

## UC-28 添加用户接口信息（管理员）

| 字段 | 内容 |
| --- | --- |
| **用例编号** | UC-28 |
| **用例名称** | 添加用户接口信息 |
| **角色** | 管理员 |
| **前置条件** | 已登录；管理员权限 |
| **基本事件流** | 1. 管理员为用户分配接口调用次数。<br>2. 校验入参非空。<br>3. 调用 validUserInterfaceInfo 校验。<br>4. 记录 userId 并保存。<br>5. 返回新记录 ID。 |
| **可选事件流** | 1. 参数为空：抛 PARAMS_ERROR。<br>2. 校验失败：抛异常。 |
| **后置条件** | 用户接口调用次数记录创建 |
| **数据说明** | 入参：userId、interfaceInfoId、totalNum 等。出参：新记录 ID。 |
| **设计约束** | 接口 POST /userInterfaceInfo/add；@AuthCheck(mustRole=admin)。 |

---

## UC-29 更新用户接口信息（管理员）

| 字段 | 内容 |
| --- | --- |
| **用例编号** | UC-29 |
| **用例名称** | 更新用户接口信息 |
| **角色** | 管理员 |
| **前置条件** | 已登录；管理员权限；记录存在 |
| **基本事件流** | 1. 管理员修改用户接口调用次数。<br>2. 校验 id>0。<br>3. 调用 validUserInterfaceInfo 校验。<br>4. 查询原记录，校验权限。<br>5. 更新持久化。<br>6. 返回成功。 |
| **可选事件流** | 1. id≤0：抛 PARAMS_ERROR。<br>2. 不存在：抛 NOT_FOUND_ERROR。<br>3. 无权限：抛 NO_AUTH_ERROR。 |
| **后置条件** | 用户接口调用次数更新 |
| **数据说明** | 入参：id 及可修改字段。出参：Boolean。 |
| **设计约束** | 接口 POST /userInterfaceInfo/update；@AuthCheck(mustRole=admin)。 |

---

## UC-30 删除用户接口信息（管理员）

| 字段 | 内容 |
| --- | --- |
| **用例编号** | UC-30 |
| **用例名称** | 删除用户接口信息 |
| **角色** | 管理员 |
| **前置条件** | 已登录；管理员权限；记录存在 |
| **基本事件流** | 1. 管理员删除用户接口调用次数记录。<br>2. 校验 id>0。<br>3. 查询记录，校验权限。<br>4. 删除记录。<br>5. 返回成功。 |
| **可选事件流** | 1. id≤0：抛 PARAMS_ERROR。<br>2. 不存在：抛 NOT_FOUND_ERROR。<br>3. 无权限：抛 NO_AUTH_ERROR。 |
| **后置条件** | 用户接口调用次数记录删除 |
| **数据说明** | 入参：id。出参：Boolean。 |
| **设计约束** | 接口 POST /userInterfaceInfo/delete；@AuthCheck(mustRole=admin)。 |

---

## UC-31 重建推荐模型（管理员）

| 字段 | 内容 |
| --- | --- |
| **用例编号** | UC-31 |
| **用例名称** | 重建推荐模型 |
| **角色** | 管理员 |
| **前置条件** | 已登录；管理员权限 |
| **基本事件流** | 1. 管理员在后台管理页面点击"重建模型"。<br>2. 调用 recommendService.rebuildModels()。<br>3. 返回 "ok"。 |
| **可选事件流** | 1. 模型构建失败：记录日志但返回成功（异步处理）。 |
| **后置条件** | 推荐离线/在线模型被重建 |
| **数据说明** | 入参：无。出参：String("ok")。 |
| **设计约束** | 接口 POST /reco/rebuild；@AuthCheck(mustRole=admin)。 |

---

## 总结

本规约表涵盖 API 开放平台的全部核心功能，共 31 个用例，包括：

- **用户与认证**（5 个）：注册、登录、注销、刷新签名、获取用户
- **接口管理**（10 个）：搜索、详情、新增、更新、删除、上线、下线、测试调用、随机、清单
- **接口分析**（1 个）：调用榜单
- **调用日志**（2 个）：分页查询、历史统计
- **个性化推荐**（4 个）：推荐列表、模型重建、运营位、收藏
- **流量预测与可视化**（4 个）：图表、排行、摘要、实时监控
- **管理员功能**（5 个）：接口列表、用户配额管理、模型重建

所有用例均严格基于代码实现分析，包含详细的事件流、参数校验、权限控制、数据说明和设计约束。
