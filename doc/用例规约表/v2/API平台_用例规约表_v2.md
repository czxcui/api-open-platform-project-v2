# API 开放平台 用例规约表 v2

说明：本规约表严格基于代码实现抽取（api-backend/api-service 下各 Controller、Service），不参考 doc 目录的任何文件。结构参照图片中的用例规约表样式。

---

## UC-01 用户注册

| 项 | 内容 |
| --- | --- |
| 用例编号 | UC-01 |
| 用例名称 | 用户注册 |
| 角色 | 游客 |
| 前置条件 | 无 |
| 基本事件流 | 1. 游客提交账号、密码、校验密码 2. 系统校验非空 3. 调用 userService.userRegister 完成注册 4. 返回新用户 ID |
| 可选事件流 | 1. 任一参数为空抛 PARAMS_ERROR |
| 后置条件 | 生成用户记录 |
| 数据说明 | userAccount、userPassword、checkPassword |
| 设计约束 | POST /user/register；异常通过 BusinessException+ErrorCode 返回 |

---

## UC-02 用户登录

| 项 | 内容 |
| --- | --- |
| 用例编号 | UC-02 |
| 用例名称 | 用户登录 |
| 角色 | 游客 |
| 前置条件 | 无 |
| 基本事件流 | 1. 用户提交账号、密码 2. 校验非空 3. 调用 userService.userLogin 建立会话 4. 返回 UserVO |
| 可选事件流 | 1. 参数为空抛 PARAMS_ERROR |
| 后置条件 | 会话建立 |
| 数据说明 | userAccount、userPassword |
| 设计约束 | POST /user/login |

---

## UC-03 用户注销

| 项 | 内容 |
| --- | --- |
| 用例编号 | UC-03 |
| 用例名称 | 用户注销 |
| 角色 | 用户 |
| 前置条件 | 已登录 |
| 基本事件流 | 1. 发起注销 2. 调用 userService.userLogout 3. 返回成功状态 |
| 可选事件流 | 1. request 为空抛 PARAMS_ERROR |
| 后置条件 | 会话失效 |
| 数据说明 | 无 |
| 设计约束 | POST /user/logout |

---

## UC-04 搜索接口（ES）

| 项 | 内容 |
| --- | --- |
| 用例编号 | UC-04 |
| 用例名称 | 搜索接口 |
| 角色 | 用户 |
| 前置条件 | 已登录 |
| 基本事件流 | 1. 用户输入关键字与分页条件 2. 校验 pageSize≤30 3. 调用 interfaceInfoService.searchFromEs 4. 返回分页结果 |
| 可选事件流 | 1. 未登录或参数异常抛错 |
| 后置条件 | 无 |
| 数据说明 | current、pageSize、description、sortField、sortOrder |
| 设计约束 | GET /interfaceInfo/search/list/page；依赖 Elasticsearch |

---

## UC-05 获取接口详情

| 项 | 内容 |
| --- | --- |
| 用例编号 | UC-05 |
| 用例名称 | 获取接口详情 |
| 角色 | 用户 |
| 前置条件 | 已登录；接口存在 |
| 基本事件流 | 1. 依据 id 查询接口 2. 复制到 InterfaceInfoVO 3. 查询用户剩余次数/收藏状态 4. 从 Redis 读取网关地址填充 host 5. 返回 VO |
| 可选事件流 | 1. id≤0 或不存在抛错 2. 网关列表为空抛 SYSTEM_ERROR |
| 后置条件 | 无 |
| 数据说明 | id；VO 含 host、liked、totalNum 等 |
| 设计约束 | GET /interfaceInfo/get；Redis Key: SERVER_IP_LIST_KEY |

---

## UC-06 新增接口

| 项 | 内容 |
| --- | --- |
| 用例编号 | UC-06 |
| 用例名称 | 新增接口 |
| 角色 | 用户 |
| 前置条件 | 已登录 |
| 基本事件流 | 1. 提交接口信息 2. validInterfaceInfo 校验 3. 记录 userId 并保存 4. 发送路由刷新消息到网关 |
| 可选事件流 | 1. 参数/校验失败抛 PARAMS_ERROR 2. 保存失败抛 OPERATION_ERROR |
| 后置条件 | 新增记录；网关可刷新路由 |
| 数据说明 | name、url、method、host、requestParams 等 |
| 设计约束 | POST /interfaceInfo/add |

---

## UC-07 更新接口

| 项 | 内容 |
| --- | --- |
| 用例编号 | UC-07 |
| 用例名称 | 更新接口 |
| 角色 | 作者/管理员 |
| 前置条件 | 已登录；仅作者或管理员 |
| 基本事件流 | 1. 复制参数并校验 2. 校验权限 3. 更新持久化 4. 异步通知网关刷新路由 |
| 可选事件流 | 1. 不存在/无权限抛错 |
| 后置条件 | 接口信息更新；路由刷新 |
| 数据说明 | id 及可修改字段 |
| 设计约束 | POST /interfaceInfo/update |

---

## UC-08 删除接口

| 项 | 内容 |
| --- | --- |
| 用例编号 | UC-08 |
| 用例名称 | 删除接口 |
| 角色 | 作者/管理员 |
| 前置条件 | 已登录；仅作者或管理员 |
| 基本事件流 | 1. 校验参数与权限 2. 删除记录 3. 返回成功 |
| 可选事件流 | 1. 不存在/无权限抛错 |
| 后置条件 | 记录删除 |
| 数据说明 | id |
| 设计约束 | POST /interfaceInfo/delete |

---

## UC-09 发布接口（上线）

| 项 | 内容 |
| --- | --- |
| 用例编号 | UC-09 |
| 用例名称 | 发布接口（上线） |
| 角色 | 作者/管理员 |
| 前置条件 | 已登录；接口存在 |
| 基本事件流 | 1. 读取接口信息 2. 使用当前用户 accessKey/secretKey 通过 ApiClient.request 校验可用性 3. 设置状态为 ONLINE 保存 |
| 可选事件流 | 1. 校验失败抛 SYSTEM_ERROR 2. 无权限抛 NO_AUTH_ERROR |
| 后置条件 | 接口状态为 ONLINE |
| 数据说明 | id |
| 设计约束 | POST /interfaceInfo/online |

---

## UC-10 下线接口

| 项 | 内容 |
| --- | --- |
| 用例编号 | UC-10 |
| 用例名称 | 下线接口 |
| 角色 | 作者/管理员 |
| 前置条件 | 已登录；接口存在 |
| 基本事件流 | 1. 权限校验 2. 状态置为 OFFLINE 3. 保存返回 |
| 可选事件流 | 1. 不存在/无权限抛错 |
| 后置条件 | 接口不可被正常调用 |
| 数据说明 | id |
| 设计约束 | POST /interfaceInfo/offline |

---

## UC-11 测试调用接口

| 项 | 内容 |
| --- | --- |
| 用例编号 | UC-11 |
| 用例名称 | 测试调用接口 |
| 角色 | 用户 |
| 前置条件 | 已登录；接口在线或提交临时参数 |
| 基本事件流 | 1. 读取用户与接口信息 2. 按免费/付费进行限流（3秒10次/3小时100次）3. 选取可用网关 4. ApiClient.request 调用 5. 将结果按 BaseResponse 或原样返回 |
| 可选事件流 | 1. 触发限流发告警邮件 2. 接口 OFFLINE 抛错 |
| 后置条件 | 产生日志/计数（网关侧） |
| 数据说明 | id 或 url/method/requestParams |
| 设计约束 | POST /interfaceInfo/invoke；Redis 与限流器可用 |

---

## UC-12 随机获取接口

| 项 | 内容 |
| --- | --- |
| 用例编号 | UC-12 |
| 用例名称 | 随机获取接口 |
| 角色 | 用户 |
| 前置条件 | 已登录 |
| 基本事件流 | 1. 校验 size>0 2. 返回 interfaceInfoService.rand(size) |
| 可选事件流 | 1. 非法 size 抛 PARAMS_ERROR |
| 后置条件 | 无 |
| 数据说明 | size |
| 设计约束 | GET /interfaceInfo/get/rand |

---

## UC-13 获取接口名称清单

| 项 | 内容 |
| --- | --- |
| 用例编号 | UC-13 |
| 用例名称 | 获取接口名称清单（use/upload/all） |
| 角色 | 用户/管理员 |
| 前置条件 | 已登录；type=all 需管理员 |
| 基本事件流 | 1. 解析 type 2. 按类型查询接口集合 3. 返回 InterfaceInfoVO(id,name) 列表 |
| 可选事件流 | 1. 非法 type 抛 PARAMS_ERROR 2. 非管理员访问 all 抛 NO_AUTH_ERROR |
| 后置条件 | 无 |
| 数据说明 | type 枚举 |
| 设计约束 | GET /interfaceInfo/interface/names |

---

## UC-14 个性化推荐列表

| 项 | 内容 |
| --- | --- |
| 用例编号 | UC-14 |
| 用例名称 | 个性化推荐列表 |
| 角色 | 用户 |
| 前置条件 | 已登录 |
| 基本事件流 | 1. 根据用户ID调用 recommendService.recommendForUser(topK) 2. 查询接口的 id,name,imageUrl 并返回 |
| 可选事件流 | 1. 无推荐结果返回空数组 |
| 后置条件 | 无 |
| 数据说明 | topK（默认10） |
| 设计约束 | GET /reco/list |

---

## UC-15 智能运营位

| 项 | 内容 |
| --- | --- |
| 用例编号 | UC-15 |
| 用例名称 | 智能运营位（趋势/飙升/新品） |
| 角色 | 用户 |
| 前置条件 | 已登录 |
| 基本事件流 | 1. placementService.placementsForUser(userId, eachTopK) 2. 返回聚合结果 |
| 可选事件流 | 1. 参数非法抛错 |
| 后置条件 | 无 |
| 数据说明 | eachTopK（默认5） |
| 设计约束 | GET /reco/placements |

---

## UC-16 收藏/取消收藏

| 项 | 内容 |
| --- | --- |
| 用例编号 | UC-16 |
| 用例名称 | 收藏/取消收藏接口 |
| 角色 | 用户/管理员 |
| 前置条件 | 已登录；anyRole={admin,default} |
| 基本事件流 | 1. 读取 userId/interfaceId/enable 2. recommendService.favorite 切换收藏 3. 返回 ok |
| 可选事件流 | 1. 参数缺失抛错 |
| 后置条件 | 收藏关系更新 |
| 数据说明 | userId、interfaceId、enable |
| 设计约束 | POST /reco/favorite/toggle |

---

## UC-17 调用榜单（Top N）

| 项 | 内容 |
| --- | --- |
| 用例编号 | UC-17 |
| 用例名称 | 调用次数 Top N |
| 角色 | 用户/管理员 |
| 前置条件 | 已登录；全量查询需管理员 |
| 基本事件流 | 1. 解析 type 2. 从 UserInterfaceInfo 统计调用次数 3. 关联接口基本信息 4. 返回列表 |
| 可选事件流 | 1. 非法 type 或权限不足抛错 |
| 后置条件 | 无 |
| 数据说明 | size、type |
| 设计约束 | GET /analysis/top/interface/invoke |

---

## UC-18 接口调用日志分页

| 项 | 内容 |
| --- | --- |
| 用例编号 | UC-18 |
| 用例名称 | 接口调用日志分页查询 |
| 角色 | 用户 |
| 前置条件 | 已登录 |
| 基本事件流 | 1. 校验分页参数与上限 2. 构造条件与排序 3. 返回分页结果 |
| 可选事件流 | 1. 入参为空抛 PARAMS_ERROR |
| 后置条件 | 无 |
| 数据说明 | current、pageSize、sortField、sortOrder |
| 设计约束 | GET /interface_info_log/list/page |

---

## UC-19 接口调用历史统计与列表

| 项 | 内容 |
| --- | --- |
| 用例编号 | UC-19 |
| 用例名称 | 接口调用历史统计与列表 |
| 角色 | 用户 |
| 前置条件 | 已登录；提供 interfaceInfoId |
| 基本事件流 | 1. 获取登录用户 2. 调用 interfaceInfoLogService.listInterfaceInfoLogHistoryById 3. 返回统计与历史 |
| 可选事件流 | 1. interfaceInfoId 为空抛 PARAMS_ERROR |
| 后置条件 | 无 |
| 数据说明 | interfaceInfoId |
| 设计约束 | GET /interface_info_log/list/history |

---

## UC-20 流量预测图表（历史+预测）

| 项 | 内容 |
| --- | --- |
| 用例编号 | UC-20 |
| 用例名称 | 流量预测图表 |
| 角色 | 用户/管理员 |
| 前置条件 | 已登录；接口存在；type=all 需管理员 |
| 基本事件流 | 1. 校验 interfaceId 与可选枚举（queryType/timeGranularity/modelType）2. 依据 type 查询历史与预测数据 3. 组装 TrafficForecastChartVO 返回 |
| 可选事件流 | 1. 枚举非法或权限不足抛错 2. 未上传过该接口抛 NOT_FOUND_ERROR |
| 后置条件 | 无 |
| 数据说明 | interfaceId、queryType(ALL/HISTORICAL/FORECAST)、timeGranularity、modelType |
| 设计约束 | POST /traffic/forecast/chart |

---

## UC-21 热门接口预测排行

| 项 | 内容 |
| --- | --- |
| 用例编号 | UC-21 |
| 用例名称 | 热门接口预测排行 |
| 角色 | 用户/管理员 |
| 前置条件 | 已登录；type 检查权限 |
| 基本事件流 | 1. 计算查询时间窗口 2. 聚合预测量求和 3. 排序取 TopN 4. 组装返回 |
| 可选事件流 | 1. 无数据返回空列表 |
| 后置条件 | 无 |
| 数据说明 | topN（默认10）、hours（默认24）、type |
| 设计约束 | GET /traffic/forecast/top |

---

## UC-22 指定接口流量统计摘要

| 项 | 内容 |
| --- | --- |
| 用例编号 | UC-22 |
| 用例名称 | 流量统计摘要 |
| 角色 | 用户/管理员 |
| 前置条件 | 已登录；接口存在；权限符合 type |
| 基本事件流 | 1. 查询近 N 天历史与未来 N 天预测 2. 计算平均值/峰值/增长率 3. 返回摘要 |
| 可选事件流 | 1. 非法参数或权限不足抛错 |
| 后置条件 | 无 |
| 数据说明 | interfaceId、days（默认7）、type |
| 设计约束 | GET /traffic/forecast/summary/{interfaceId} |

---

## UC-23 实时流量监控（最近1小时）

| 项 | 内容 |
| --- | --- |
| 用例编号 | UC-23 |
| 用例名称 | 实时流量监控 |
| 角色 | 用户/管理员 |
| 前置条件 | 已登录；按 type 校验权限 |
| 基本事件流 | 1. 获取最近1小时实际与预测数据 2. 构造时间-接口映射 3. 合并形成对比序列 4. 返回 |
| 可选事件流 | 1. 无数据返回空列表 |
| 后置条件 | 无 |
| 数据说明 | interfaceId（可选）、type |
| 设计约束 | GET /traffic/forecast/realtime |

---

附注：
- 访问控制由 @AuthCheck 与 userService.isAdmin 校验；用户身份由 userService.getLoginUser 提供。
- 网关与路由刷新依赖 APIDynamicRouteManager、RedisRouteDefinitionRepository、RabbitMQ 广播等实现。
