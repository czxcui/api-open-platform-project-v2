# API 开放平台 用例规约表 v3（第二部分）

---

## UC-18 接口调用日志分页

| 字段 | 内容 |
| --- | --- |
| **用例编号** | UC-18 |
| **用例名称** | 接口调用日志分页查询 |
| **角色** | 用户 |
| **前置条件** | 已登录 |
| **基本事件流** | 1. 请求调用日志，传入分页参数。<br>2. 校验分页参数与上限（PageConstants.MAX_PAGE_SIZE）。<br>3. 构造查询条件与排序。<br>4. 返回分页结果。 |
| **可选事件流** | 1. 入参为空：抛 PARAMS_ERROR。<br>2. pageSize 超限：抛 PARAMS_ERROR。 |
| **后置条件** | 无 |
| **数据说明** | 入参：current、pageSize、sortField、sortOrder。出参：Page<InterfaceInfoLog>。 |
| **设计约束** | 接口 GET /interface_info_log/list/page。 |

---

## UC-19 接口调用历史统计与列表

| 字段 | 内容 |
| --- | --- |
| **用例编号** | UC-19 |
| **用例名称** | 接口调用历史统计与列表 |
| **角色** | 用户 |
| **前置条件** | 已登录；提供 interfaceInfoId |
| **基本事件流** | 1. 请求历史统计，传入 interfaceInfoId。<br>2. 校验 interfaceInfoId 非空。<br>3. 获取登录用户。<br>4. 调用 interfaceInfoLogService.listInterfaceInfoLogHistoryById(interfaceInfoId, user)。<br>5. 返回统计与历史清单。 |
| **可选事件流** | 1. interfaceInfoId 为空：抛 PARAMS_ERROR。 |
| **后置条件** | 无 |
| **数据说明** | 入参：interfaceInfoId。出参：InterfaceInfoLogListVo（含统计与历史列表）。 |
| **设计约束** | 接口 GET /interface_info_log/list/history。 |

---

## UC-20 流量预测图表（历史+预测）

| 字段 | 内容 |
| --- | --- |
| **用例编号** | UC-20 |
| **用例名称** | 流量预测图表 |
| **角色** | 用户/管理员 |
| **前置条件** | 已登录；接口存在；type=all 需管理员 |
| **基本事件流** | 1. 请求预测图表，传入 interfaceId、type、可选的 queryType/timeGranularity/modelType。<br>2. 校验 interfaceId 非空。<br>3. 校验可选枚举参数合法性。<br>4. 校验权限（type=all 需管理员）。<br>5. 根据 type 选择用户维度或全局维度。<br>6. 查询历史流量数据（InterfaceTrafficMetrics 或 UserInterfaceTrafficMetrics）。<br>7. 查询预测数据（InterfaceTrafficForecast 或 UserInterfaceTrafficForecast）。<br>8. 组装 TrafficForecastChartVO（历史序列、预测序列、置信区间可选）。<br>9. 返回图表数据。 |
| **可选事件流** | 1. interfaceId 为空：抛 PARAMS_ERROR。<br>2. 枚举非法：抛 PARAMS_ERROR。<br>3. 权限不足：抛 NO_AUTH_ERROR。<br>4. 用户未上传过该接口：抛 NOT_FOUND_ERROR。 |
| **后置条件** | 无 |
| **数据说明** | 入参：interfaceId、type、queryType(ALL/HISTORICAL/FORECAST)、timeGranularity、modelType、includeConfidence。出参：TrafficForecastChartVO。 |
| **设计约束** | 接口 POST /traffic/forecast/chart；支持多维度查询。 |

---

## UC-21 热门接口预测排行

| 字段 | 内容 |
| --- | --- |
| **用例编号** | UC-21 |
| **用例名称** | 热门接口预测排行 |
| **角色** | 用户/管理员 |
| **前置条件** | 已登录；type 检查权限 |
| **基本事件流** | 1. 请求预测排行，传入 topN、hours、type。<br>2. 计算查询时间窗口（当前到未来 hours 小时）。<br>3. 根据 type 选择查询维度。<br>4. 查询预测数据并按接口 ID 分组，求和预测请求数。<br>5. 排序并取 TopN。<br>6. 查询接口详细信息并关联。<br>7. 返回排行列表。 |
| **可选事件流** | 1. 无预测数据：返回空列表。<br>2. 权限不足：抛 NO_AUTH_ERROR。 |
| **后置条件** | 无 |
| **数据说明** | 入参：topN（默认 10）、hours（默认 24）、type。出参：List<TrafficForecastVo>。 |
| **设计约束** | 接口 GET /traffic/forecast/top。 |

---

## UC-22 指定接口流量统计摘要

| 字段 | 内容 |
| --- | --- |
| **用例编号** | UC-22 |
| **用例名称** | 流量统计摘要 |
| **角色** | 用户/管理员 |
| **前置条件** | 已登录；接口存在；权限符合 type |
| **基本事件流** | 1. 请求统计摘要，传入 interfaceId、days、type。<br>2. 校验参数合法性。<br>3. 根据 type 校验权限。<br>4. 查询近 days 天的历史流量数据。<br>5. 查询未来 days 天的预测数据。<br>6. 计算统计指标：<br>   - 历史平均流量、最大流量。<br>   - 预测平均流量、最大流量、峰值时间。<br>   - 流量增长率。<br>7. 返回摘要。 |
| **可选事件流** | 1. 参数非法或权限不足：抛错。<br>2. 无数据：返回默认摘要。 |
| **后置条件** | 无 |
| **数据说明** | 入参：interfaceId、days（默认 7）、type。出参：TrafficForecastChartVO.TrafficSummary。 |
| **设计约束** | 接口 GET /traffic/forecast/summary/{interfaceId}。 |

---

## UC-23 实时流量监控（最近1小时）

| 字段 | 内容 |
| --- | --- |
| **用例编号** | UC-23 |
| **用例名称** | 实时流量监控 |
| **角色** | 用户/管理员 |
| **前置条件** | 已登录；按 type 校验权限 |
| **基本事件流** | 1. 请求实时监控，传入 interfaceId（可选）、type。<br>2. 计算查询时间范围（最近 1 小时）。<br>3. 根据 type 校验权限。<br>4. 查询最近 1 小时的实际流量数据。<br>5. 查询最近 1 小时的预测数据。<br>6. 构造时间-接口映射。<br>7. 合并形成实际 vs 预测对比序列。<br>8. 返回对比数据。 |
| **可选事件流** | 1. 无数据：返回空列表。<br>2. 权限不足：抛 NO_AUTH_ERROR。 |
| **后置条件** | 无 |
| **数据说明** | 入参：interfaceId（可选）、type。出参：List<TrafficForecastVo>。 |
| **设计约束** | 接口 GET /traffic/forecast/realtime。 |

---

## UC-24 刷新 AccessKey

| 字段 | 内容 |
| --- | --- |
| **用例编号** | UC-24 |
| **用例名称** | 刷新 AccessKey |
| **角色** | 用户 |
| **前置条件** | 已登录 |
| **基本事件流** | 1. 用户在账户设置页点击"刷新签名"。<br>2. 系统获取登录用户。<br>3. 调用 userService.refreshAccessKey(user)。<br>4. 返回新的 AccessKey。 |
| **可选事件流** | 1. request 为空：抛 PARAMS_ERROR。 |
| **后置条件** | 用户的 AccessKey 与 SecretKey 更新 |
| **数据说明** | 入参：无。出参：String（新 AccessKey）。 |
| **设计约束** | 接口 POST /user/refresh。 |

---

## UC-25 获取当前登录用户

| 字段 | 内容 |
| --- | --- |
| **用例编号** | UC-25 |
| **用例名称** | 获取当前登录用户 |
| **角色** | 用户 |
| **前置条件** | 已登录 |
| **基本事件流** | 1. 前端请求当前用户信息。<br>2. 调用 userService.getLoginUser(request)。<br>3. 复制到 UserVO（脱敏）。<br>4. 返回用户信息。 |
| **可选事件流** | 1. 未登录：抛异常。 |
| **后置条件** | 无 |
| **数据说明** | 入参：无。出参：UserVO（id、userAccount、userRole 等）。 |
| **设计约束** | 接口 GET /user/get/login。 |

---

## UC-26 分页获取接口列表（管理员）

| 字段 | 内容 |
| --- | --- |
| **用例编号** | UC-26 |
| **用例名称** | 分页获取接口列表 |
| **角色** | 管理员 |
| **前置条件** | 已登录；管理员权限 |
| **基本事件流** | 1. 管理员请求接口列表，传入分页参数。<br>2. 校验分页参数与上限。<br>3. 构造查询条件。<br>4. 返回分页结果。 |
| **可选事件流** | 1. 非管理员访问：抛 NO_AUTH_ERROR。<br>2. 参数超限：抛 PARAMS_ERROR。 |
| **后置条件** | 无 |
| **数据说明** | 入参：current、pageSize、sortField、sortOrder。出参：Page<InterfaceInfo>。 |
| **设计约束** | 接口 GET /interfaceInfo/list/page；@AuthCheck(mustRole=admin)。 |

---

## UC-27 获取接口列表（管理员）

| 字段 | 内容 |
| --- | --- |
| **用例编号** | UC-27 |
| **用例名称** | 获取接口列表 |
| **角色** | 管理员 |
| **前置条件** | 已登录；管理员权限 |
| **基本事件流** | 1. 管理员请求全部接口列表。<br>2. 构造查询条件。<br>3. 返回接口列表。 |
| **可选事件流** | 1. 非管理员访问：抛 NO_AUTH_ERROR。 |
| **后置条件** | 无 |
| **数据说明** | 入参：查询条件（可选）。出参：List<InterfaceInfo>。 |
| **设计约束** | 接口 GET /interfaceInfo/list；@AuthCheck(mustRole=admin)。 |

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

## 附注

- **访问控制**：由 @AuthCheck 注解与 userService.isAdmin() 实现。
- **用户身份**：由 userService.getLoginUser(request) 提供。
- **网关与路由**：依赖 APIDynamicRouteManager、RedisRouteDefinitionRepository、RabbitMQ 广播。
- **限流与告警**：由 RedisLimiterManager 与 CommonAlertHelper 实现。
- **推荐系统**：由 recommendService 与 placementService 实现。
- **流量预测**：由 InterfaceTrafficMetricsService、InterfaceTrafficForecastService 及其用户维度版本实现。
