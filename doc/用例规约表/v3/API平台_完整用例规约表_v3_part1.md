# API 开放平台 完整用例规约表 v3（第一部分）

**说明**：本规约表严格基于代码实现分析（api-backend/api-service 各 Controller、Service），不参考 doc 目录文件。包含用户认证、接口管理、推荐系统、流量预测等全部核心功能。

---

## 目录

1. [用户与认证](#用户与认证)
2. [接口管理](#接口管理)
3. [接口分析](#接口分析)
4. [调用日志](#调用日志)

---

# 用户与认证

## UC-01 用户注册

| 字段 | 内容 |
| --- | --- |
| **用例编号** | UC-01 |
| **用例名称** | 用户注册 |
| **角色** | 游客 |
| **前置条件** | 无 |
| **基本事件流** | 1. 游客输入账号、密码、确认密码。<br>2. 系统校验三字段非空。<br>3. 调用 userService.userRegister 完成注册。<br>4. 返回新用户 ID。 |
| **可选事件流** | 1. 账号已存在或密码不一致：内部校验抛异常。<br>2. 参数为空：抛 PARAMS_ERROR。 |
| **后置条件** | 用户记录创建 |
| **数据说明** | 入参：userAccount、userPassword、checkPassword。出参：新用户 ID。 |
| **设计约束** | 接口 POST /user/register；密码加密存储。 |

---

## UC-02 用户登录

| 字段 | 内容 |
| --- | --- |
| **用例编号** | UC-02 |
| **用例名称** | 用户登录 |
| **角色** | 游客 |
| **前置条件** | 无 |
| **基本事件流** | 1. 输入账号、密码。<br>2. 校验非空。<br>3. 调用 userService.userLogin 建立会话。<br>4. 返回脱敏 UserVO。 |
| **可选事件流** | 1. 账号不存在或密码错误：抛异常。<br>2. 参数为空：抛 PARAMS_ERROR。 |
| **后置条件** | 会话建立 |
| **数据说明** | 入参：userAccount、userPassword。出参：UserVO。 |
| **设计约束** | 接口 POST /user/login；会话由 HttpServletRequest 管理。 |

---

## UC-03 用户注销

| 字段 | 内容 |
| --- | --- |
| **用例编号** | UC-03 |
| **用例名称** | 用户注销 |
| **角色** | 用户 |
| **前置条件** | 已登录 |
| **基本事件流** | 1. 点击注销。<br>2. 调用 userService.userLogout。<br>3. 返回成功状态。 |
| **可选事件流** | 1. request 为空：抛 PARAMS_ERROR。 |
| **后置条件** | 会话失效 |
| **数据说明** | 入参：无。出参：Boolean。 |
| **设计约束** | 接口 POST /user/logout。 |

---

## UC-04 刷新 AccessKey

| 字段 | 内容 |
| --- | --- |
| **用例编号** | UC-04 |
| **用例名称** | 刷新 AccessKey |
| **角色** | 用户 |
| **前置条件** | 已登录 |
| **基本事件流** | 1. 用户在账户设置页点击"刷新签名"。<br>2. 系统获取登录用户。<br>3. 调用 userService.refreshAccessKey(user)。<br>4. 返回新的 AccessKey。 |
| **可选事件流** | 1. request 为空：抛 PARAMS_ERROR。 |
| **后置条件** | 用户的 AccessKey 与 SecretKey 更新 |
| **数据说明** | 入参：无。出参：String（新 AccessKey）。 |
| **设计约束** | 接口 POST /user/refresh。 |

---

## UC-05 获取当前登录用户

| 字段 | 内容 |
| --- | --- |
| **用例编号** | UC-05 |
| **用例名称** | 获取当前登录用户 |
| **角色** | 用户 |
| **前置条件** | 已登录 |
| **基本事件流** | 1. 前端请求当前用户信息。<br>2. 调用 userService.getLoginUser(request)。<br>3. 复制到 UserVO（脱敏）。<br>4. 返回用户信息。 |
| **可选事件流** | 1. 未登录：抛异常。 |
| **后置条件** | 无 |
| **数据说明** | 入参：无。出参：UserVO（id、userAccount、userRole 等）。 |
| **设计约束** | 接口 GET /user/get/login。 |

---

# 接口管理

## UC-06 搜索接口

| 字段 | 内容 |
| --- | --- |
| **用例编号** | UC-06 |
| **用例名称** | 搜索接口 |
| **角色** | 用户 |
| **前置条件** | 已登录 |
| **基本事件流** | 1. 输入关键字与分页参数。<br>2. 校验 pageSize≤30。<br>3. 调用 interfaceInfoService.searchFromEs 进行 Elasticsearch 搜索。<br>4. 返回分页结果。 |
| **可选事件流** | 1. pageSize>30：抛 PARAMS_ERROR。<br>2. Elasticsearch 不可用：抛异常。<br>3. 无结果：返回空分页。 |
| **后置条件** | 无 |
| **数据说明** | 入参：current、pageSize、description、sortField、sortOrder。出参：Page<InterfaceInfo>。 |
| **设计约束** | 接口 GET /interfaceInfo/search/list/page；依赖 Elasticsearch。 |

---

## UC-07 获取接口详情

| 字段 | 内容 |
| --- | --- |
| **用例编号** | UC-07 |
| **用例名称** | 获取接口详情 |
| **角色** | 用户 |
| **前置条件** | 已登录；接口存在 |
| **基本事件流** | 1. 输入接口 ID。<br>2. 校验 id>0。<br>3. 查询接口信息。<br>4. 查询用户剩余次数与收藏状态。<br>5. 从 Redis 读取网关地址。<br>6. 返回完整 InterfaceInfoVO。 |
| **可选事件流** | 1. id≤0：抛 PARAMS_ERROR。<br>2. 接口不存在：抛 NOT_FOUND_ERROR。<br>3. 网关列表为空：抛 SYSTEM_ERROR。 |
| **后置条件** | 无 |
| **数据说明** | 入参：id。出参：InterfaceInfoVO（含 host、liked、totalNum）。 |
| **设计约束** | 接口 GET /interfaceInfo/get；Redis Key: SERVER_IP_LIST_KEY。 |

---

## UC-08 新增接口

| 字段 | 内容 |
| --- | --- |
| **用例编号** | UC-08 |
| **用例名称** | 新增接口 |
| **角色** | 用户 |
| **前置条件** | 已登录 |
| **基本事件流** | 1. 填写接口信息（name、url、method、host、requestParams 等）。<br>2. 校验非空。<br>3. 调用 validInterfaceInfo 进行业务校验。<br>4. 记录 userId 并保存。<br>5. 通过 APIDynamicRouteManager 向网关发送路由刷新消息。<br>6. 返回新接口 ID。 |
| **可选事件流** | 1. 参数为空：抛 PARAMS_ERROR。<br>2. 校验失败：抛异常。<br>3. 保存失败：抛 OPERATION_ERROR。 |
| **后置条件** | 接口记录创建；网关刷新路由 |
| **数据说明** | 入参：name、url、method、host、requestParams 等。出参：新接口 ID。 |
| **设计约束** | 接口 POST /interfaceInfo/add；依赖 RabbitMQ 广播。 |

---

## UC-09 更新接口

| 字段 | 内容 |
| --- | --- |
| **用例编号** | UC-09 |
| **用例名称** | 更新接口 |
| **角色** | 作者/管理员 |
| **前置条件** | 已登录；仅作者或管理员可操作 |
| **基本事件流** | 1. 修改接口信息。<br>2. 校验 id>0。<br>3. 调用 validInterfaceInfo 校验。<br>4. 查询原记录，校验权限。<br>5. 更新持久化。<br>6. 异步发送路由刷新消息。<br>7. 返回成功。 |
| **可选事件流** | 1. id≤0：抛 PARAMS_ERROR。<br>2. 不存在：抛 NOT_FOUND_ERROR。<br>3. 无权限：抛 NO_AUTH_ERROR。 |
| **后置条件** | 接口信息更新；路由刷新 |
| **数据说明** | 入参：id 及可修改字段。出参：Boolean。 |
| **设计约束** | 接口 POST /interfaceInfo/update；异步发送消息。 |

---

## UC-10 删除接口

| 字段 | 内容 |
| --- | --- |
| **用例编号** | UC-10 |
| **用例名称** | 删除接口 |
| **角色** | 作者/管理员 |
| **前置条件** | 已登录；仅作者或管理员可操作 |
| **基本事件流** | 1. 点击删除。<br>2. 校验 id>0。<br>3. 查询记录，校验权限。<br>4. 删除记录。<br>5. 返回成功。 |
| **可选事件流** | 1. id≤0：抛 PARAMS_ERROR。<br>2. 不存在：抛 NOT_FOUND_ERROR。<br>3. 无权限：抛 NO_AUTH_ERROR。 |
| **后置条件** | 接口记录删除 |
| **数据说明** | 入参：id。出参：Boolean。 |
| **设计约束** | 接口 POST /interfaceInfo/delete。 |

---

## UC-11 发布接口（上线）

| 字段 | 内容 |
| --- | --- |
| **用例编号** | UC-11 |
| **用例名称** | 发布接口（上线） |
| **角色** | 作者/管理员 |
| **前置条件** | 已登录；接口存在；仅作者或管理员可操作 |
| **基本事件流** | 1. 点击发布。<br>2. 校验 id>0，查询记录，校验权限。<br>3. 获取用户 accessKey/secretKey。<br>4. 调用 ApiClient.request 验证接口可用性。<br>5. 验证通过，设置状态为 ONLINE。<br>6. 返回成功。 |
| **可选事件流** | 1. 验证失败：抛 SYSTEM_ERROR。<br>2. 无权限：抛 NO_AUTH_ERROR。 |
| **后置条件** | 接口状态为 ONLINE |
| **数据说明** | 入参：id。出参：Boolean。 |
| **设计约束** | 接口 POST /interfaceInfo/online；依赖网关可访问。 |

---

## UC-12 下线接口

| 字段 | 内容 |
| --- | --- |
| **用例编号** | UC-12 |
| **用例名称** | 下线接口 |
| **角色** | 作者/管理员 |
| **前置条件** | 已登录；接口存在；仅作者或管理员可操作 |
| **基本事件流** | 1. 点击下线。<br>2. 校验权限。<br>3. 设置状态为 OFFLINE。<br>4. 返回成功。 |
| **可选事件流** | 1. 无权限：抛 NO_AUTH_ERROR。<br>2. 不存在：抛 NOT_FOUND_ERROR。 |
| **后置条件** | 接口状态为 OFFLINE |
| **数据说明** | 入参：id。出参：Boolean。 |
| **设计约束** | 接口 POST /interfaceInfo/offline。 |

---

## UC-13 测试调用接口

| 字段 | 内容 |
| --- | --- |
| **用例编号** | UC-13 |
| **用例名称** | 测试调用接口 |
| **角色** | 用户 |
| **前置条件** | 已登录；接口在线或提交临时参数 |
| **基本事件流** | 1. 点击测试或输入临时参数。<br>2. 获取用户信息。<br>3. 进行限流校验（付费 3 小时 100 次，免费 3 秒 10 次）。<br>4. 从 Redis 获取网关地址。<br>5. 调用 ApiClient.request 执行请求。<br>6. 返回结果（BaseResponse 或原样字符串）。 |
| **可选事件流** | 1. 触发限流：抛 TOO_MANY_REQUEST，发送告警邮件。<br>2. 接口 OFFLINE：抛错。<br>3. 网关不可用：抛异常。 |
| **后置条件** | 产生调用日志与计数（网关侧） |
| **数据说明** | 入参：id 或 url/method/requestParams。出参：BaseResponse<String>。 |
| **设计约束** | 接口 POST /interfaceInfo/invoke；依赖 Redis、限流器、网关。 |

---

## UC-14 随机获取接口

| 字段 | 内容 |
| --- | --- |
| **用例编号** | UC-14 |
| **用例名称** | 随机获取接口 |
| **角色** | 用户 |
| **前置条件** | 已登录 |
| **基本事件流** | 1. 请求随机接口。<br>2. 校验 size>0。<br>3. 调用 interfaceInfoService.rand(size)。<br>4. 返回接口列表。 |
| **可选事件流** | 1. size≤0：抛 PARAMS_ERROR。 |
| **后置条件** | 无 |
| **数据说明** | 入参：size。出参：List<InterfaceInfoRandVO>。 |
| **设计约束** | 接口 GET /interfaceInfo/get/rand。 |

---

## UC-15 获取接口名称清单

| 字段 | 内容 |
| --- | --- |
| **用例编号** | UC-15 |
| **用例名称** | 获取接口名称清单 |
| **角色** | 用户/管理员 |
| **前置条件** | 已登录；type=all 需管理员 |
| **基本事件流** | 1. 请求接口清单，传入 type。<br>2. 解析 type（0-use, 1-upload, 2-all）。<br>3. 若 type=all 且非管理员，抛 NO_AUTH_ERROR。<br>4. 按类型查询接口。<br>5. 返回 InterfaceInfoVO(id, name) 列表。 |
| **可选事件流** | 1. 非法 type：抛 PARAMS_ERROR。<br>2. 非管理员访问 all：抛 NO_AUTH_ERROR。 |
| **后置条件** | 无 |
| **数据说明** | 入参：type。出参：List<InterfaceInfoVO>。 |
| **设计约束** | 接口 GET /interfaceInfo/interface/names。 |

---

# 接口分析

## UC-16 调用榜单（Top N）

| 字段 | 内容 |
| --- | --- |
| **用例编号** | UC-16 |
| **用例名称** | 调用次数 Top N |
| **角色** | 用户/管理员 |
| **前置条件** | 已登录；全量查询需管理员 |
| **基本事件流** | 1. 请求调用榜单，传入 type。<br>2. 解析 type（0-use, 1-upload, 2-all）。<br>3. 若 type=all 且非管理员，抛 NO_AUTH_ERROR。<br>4. 从 UserInterfaceInfo 统计调用次数。<br>5. 关联接口基本信息。<br>6. 返回列表。 |
| **可选事件流** | 1. 非法 type 或权限不足：抛错。 |
| **后置条件** | 无 |
| **数据说明** | 入参：size、type。出参：List<InterfaceInfoVO>。 |
| **设计约束** | 接口 GET /analysis/top/interface/invoke。 |

---

# 调用日志

## UC-17 接口调用日志分页

| 字段 | 内容 |
| --- | --- |
| **用例编号** | UC-17 |
| **用例名称** | 接口调用日志分页查询 |
| **角色** | 用户 |
| **前置条件** | 已登录 |
| **基本事件流** | 1. 请求调用日志，传入分页参数。<br>2. 校验分页参数与上限。<br>3. 构造查询条件与排序。<br>4. 返回分页结果。 |
| **可选事件流** | 1. 入参为空：抛 PARAMS_ERROR。<br>2. pageSize 超限：抛 PARAMS_ERROR。 |
| **后置条件** | 无 |
| **数据说明** | 入参：current、pageSize、sortField、sortOrder。出参：Page<InterfaceInfoLog>。 |
| **设计约束** | 接口 GET /interface_info_log/list/page。 |

---

## UC-18 接口调用历史统计与列表

| 字段 | 内容 |
| --- | --- |
| **用例编号** | UC-18 |
| **用例名称** | 接口调用历史统计与列表 |
| **角色** | 用户 |
| **前置条件** | 已登录；提供 interfaceInfoId |
| **基本事件流** | 1. 请求历史统计，传入 interfaceInfoId。<br>2. 校验 interfaceInfoId 非空。<br>3. 获取登录用户。<br>4. 调用 interfaceInfoLogService.listInterfaceInfoLogHistoryById(interfaceInfoId, user)。<br>5. 返回统计与历史清单。 |
| **可选事件流** | 1. interfaceInfoId 为空：抛 PARAMS_ERROR。 |
| **后置条件** | 无 |
| **数据说明** | 入参：interfaceInfoId。出参：InterfaceInfoLogListVo。 |
| **设计约束** | 接口 GET /interface_info_log/list/history。 |

---

（继续见第二部分：个性化推荐与流量预测）
