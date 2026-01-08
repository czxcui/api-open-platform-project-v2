# UC-流量预测 时序图

## 1. 流量预测完整流程时序图

```mermaid
sequenceDiagram
    participant Scheduler as 定时调度器<br/>@Scheduled
    participant ForecastService as PythonTimeSeriesForecastService<br/>预测服务
    participant MetricsMapper as MetricsMapper<br/>指标查询
    participant Database as 数据库
    participant PythonClient as PythonForecastClient<br/>HTTP客户端
    participant PythonService as Python Flask服务<br/>时间序列预测
    participant ForecastMapper as ForecastMapper<br/>预测结果存储
    participant Controller as TrafficForecastController<br/>查询接口

    Scheduler->>ForecastService: 1. 触发定时任务<br/>每小时第10分钟<br/>cron: "0 10 * * * ?"

    ForecastService->>ForecastService: 2. 初始化参数<br/>startTime = now - 7天<br/>endTime = now

    ForecastService->>ForecastService: 3. 并行执行两个任务<br/>CompletableFuture.runAsync()
    Note over ForecastService: • 接口级流量预测<br/>• 用户接口级流量预测

    par 接口级预测
        ForecastService->>MetricsMapper: 4a. selectActiveInterfaceIds()<br/>查询7天内有流量的接口
        MetricsMapper->>Database: 查询interface_traffic_metrics
        Database-->>MetricsMapper: 返回活跃接口ID列表
        MetricsMapper-->>ForecastService: 返回List<Long>

        loop 遍历每个活跃接口
            ForecastService->>MetricsMapper: 5a. 查询接口历史流量数据<br/>过去7天，按小时聚合
            MetricsMapper->>Database: SELECT * FROM interface_traffic_metrics<br/>WHERE interface_id = ? AND time BETWEEN ? AND ?
            Database-->>MetricsMapper: 返回历史数据
            MetricsMapper-->>ForecastService: List<InterfaceTrafficMetrics>

            ForecastService->>ForecastService: 6a. 数据质量检查<br/>if (size < 168小时) skip

            ForecastService->>ForecastService: 7a. 构造预测请求<br/>buildForecastRequest()
            Note over ForecastService: interface_id<br/>historical_data<br/>forecast_hours=24<br/>model_type=prophet<br/>confidence_level=0.95

            ForecastService->>PythonClient: 8a. forecast(ForecastRequest)

            PythonClient->>PythonClient: 9a. 构造HTTP POST请求<br/>URL: /api/forecast<br/>Content-Type: application/json

            PythonClient->>PythonService: 10a. HTTP POST请求<br/>timeout: 30秒

            PythonService->>PythonService: 11a. 时间序列预测<br/>Prophet/LSTM/ARIMA/Ensemble

            PythonService-->>PythonClient: 12a. ForecastResponse<br/>predictions[], accuracyMetrics

            PythonClient-->>ForecastService: 13a. 返回预测结果

            ForecastService->>ForecastService: 14a. 转换预测数据<br/>PredictionPoint → InterfaceTrafficForecast

            ForecastService->>ForecastService: 15a. 批量保存优化<br/>tmpSaveList.add()<br/>if (size >= 500) flush

            ForecastService->>ForecastMapper: 16a. saveBatch(tmpSaveList)<br/>批量插入预测结果

            ForecastMapper->>Database: INSERT INTO interface_traffic_forecast<br/>批量插入500条记录

            Database-->>ForecastMapper: 返回插入结果
            ForecastMapper-->>ForecastService: 保存完成
        end

        ForecastService->>ForecastService: 17a. 清空临时列表<br/>保存剩余数据
    and 用户接口级预测
        ForecastService->>MetricsMapper: 4b. selectActiveUserInterfaces()<br/>查询7天内用户使用过的接口

        loop 遍历每个用户
            loop 遍历用户的活跃接口
                ForecastService->>MetricsMapper: 5b. 查询用户接口历史数据
                MetricsMapper->>Database: 查询user_interface_traffic_metrics
                Database-->>MetricsMapper: 返回历史数据
                MetricsMapper-->>ForecastService: List<UserInterfaceTrafficMetrics>

                ForecastService->>ForecastService: 6b. 数据质量检查

                ForecastService->>PythonClient: 8b. forecast()

                PythonClient->>PythonService: 10b. HTTP请求

                PythonService-->>PythonClient: 12b. 返回预测

                PythonClient-->>ForecastService: 13b. 预测结果

                ForecastService->>ForecastMapper: 16b. saveBatch()<br/>保存用户接口预测
            end
        end
    end

    ForecastService->>ForecastService: 18. 等待两个任务完成<br/>CompletableFuture.allOf().join()

    ForecastService->>ForecastService: 19. 日志记录<br/>本轮流量预测任务全部完成

    Note over ForecastService: 异常处理：<br/>单个接口失败不影响其他接口<br/>记录错误日志继续执行
```

## 2. 查询预测数据流程时序图

```mermaid
sequenceDiagram
    participant User as 用户
    participant Frontend as 前端应用
    participant Controller as TrafficForecastController
    participant Service as TrafficForecastService
    participant ForecastMapper as ForecastMapper
    participant MetricsMapper as MetricsMapper
    participant Database as 数据库

    User->>Frontend: 1. 查看流量预测<br/>选择接口、时间范围

    Frontend->>Controller: 2. GET /forecast/chart<br/>interfaceId, days, type

    Controller->>Controller: 3. 参数验证<br/>interfaceId > 0, days > 0

    Controller->>Service: 4. getTrafficForecastChart()<br/>查询预测数据

    Service->>MetricsMapper: 5. 查询历史流量数据<br/>过去N天

    MetricsMapper->>Database: 6. SELECT FROM interface_traffic_metrics<br/>WHERE interface_id = ? AND time BETWEEN ? AND ?

    Database-->>MetricsMapper: 7. 返回历史数据

    MetricsMapper-->>Service: 8. List<InterfaceTrafficMetrics>

    Service->>ForecastMapper: 9. 查询预测数据<br/>未来N天

    ForecastMapper->>Database: 10. SELECT FROM interface_traffic_forecast<br/>WHERE interface_id = ? AND forecast_time BETWEEN ? AND ?

    Database-->>ForecastMapper: 11. 返回预测数据

    ForecastMapper-->>Service: 12. List<InterfaceTrafficForecast>

    Service->>Service: 13. 构造图表数据<br/>buildChartData()
    Note over Service: • 合并历史和预测数据<br/>• 计算统计指标<br/>• 构造时间标签

    Service->>Service: 14. 计算统计摘要
    Note over Service: • 历史平均流量<br/>• 预测平均流量<br/>• 增长率<br/>• 峰值时间

    Service-->>Controller: 15. TrafficForecastChartVO

    Controller-->>Frontend: 16. HTTP 200 + 图表数据

    Frontend->>Frontend: 17. 渲染图表<br/>展示历史+预测曲线

    Frontend-->>User: 18. 显示流量预测图表
```

## 3. 数据流转详解

### 3.1 预测请求数据结构

**ForecastRequest**
```json
{
  "interface_id": 12345,
  "historical_data": [
    {
      "timestamp": "2025-11-01 10:00:00",
      "request_count": 150
    },
    {
      "timestamp": "2025-11-01 11:00:00",
      "request_count": 180
    }
  ],
  "forecast_hours": 24,
  "model_type": "prophet",
  "confidence_level": 0.95
}
```

### 3.2 预测响应数据结构

**ForecastResponse**
```json
{
  "interface_id": 12345,
  "model_type": "prophet",
  "forecast_hours": 24,
  "predictions": [
    {
      "timestamp": "2025-11-02 10:00:00",
      "predicted_value": 165,
      "confidence_lower": 140,
      "confidence_upper": 190
    },
    {
      "timestamp": "2025-11-02 11:00:00",
      "predicted_value": 175,
      "confidence_lower": 150,
      "confidence_upper": 200
    }
  ],
  "accuracy_metrics": {
    "mae": 12.5,
    "rmse": 15.3,
    "mape": 8.2,
    "accuracy_score": 0.92
  },
  "generated_at": "2025-11-01 10:15:00"
}
```

### 3.3 预测结果存储结构

**InterfaceTrafficForecast**
```sql
INSERT INTO interface_traffic_forecast (
  interface_info_id,
  forecast_time,
  forecast_request_count,
  confidence_lower,
  confidence_upper,
  model_type,
  model_version,
  accuracy_score,
  created_at,
  forecast_date
) VALUES (
  12345,
  '2025-11-02 10:00:00',
  165,
  140,
  190,
  'prophet',
  'python-v1.0',
  0.92,
  NOW(),
  '2025-11-02'
);
```

## 4. 预测模型详解

| 模型 | 适用场景 | 优点 | 缺点 |
|------|---------|------|------|
| **Prophet** | 有明显季节性的数据 | 处理缺失值好、自动检测趋势 | 对突变敏感 |
| **LSTM** | 复杂非线性模式 | 捕捉长期依赖、适应复杂模式 | 需要大量数据、训练慢 |
| **ARIMA** | 平稳时间序列 | 经典统计模型、解释性强 | 需要数据平稳化 |
| **Ensemble** | 综合预测 | 融合多模型优点、准确度高 | 计算复杂度高 |

## 5. 数据质量要求

| 要求 | 说明 | 影响 |
|------|------|------|
| **最小数据量** | 168小时（7天） | 不足则跳过预测 |
| **时间间隔** | 小时级聚合 | 保证数据一致性 |
| **缺失值** | 允许少量缺失 | Prophet可自动处理 |
| **异常值** | 应进行清洗 | 影响预测准确度 |

## 6. 预测执行流程

```mermaid
graph TD
    A["定时任务触发<br/>每小时第10分钟"] --> B["初始化时间范围<br/>startTime = now - 7天<br/>endTime = now"]
    B --> C["并行执行两个任务"]
    C --> D["接口级预测"]
    C --> E["用户接口级预测"]
    
    D --> D1["查询活跃接口"]
    D1 --> D2["遍历接口"]
    D2 --> D3["查询历史数据"]
    D3 --> D4{数据量<br/>≥ 168?}
    D4 -->|否| D5["跳过该接口"]
    D4 -->|是| D6["构造预测请求"]
    D6 --> D7["调用Python服务"]
    D7 --> D8["转换预测数据"]
    D8 --> D9["批量保存"]
    D9 --> D10{还有<br/>接口?}
    D10 -->|是| D2
    D10 -->|否| D11["接口预测完成"]
    
    E --> E1["查询用户接口"]
    E1 --> E2["遍历用户"]
    E2 --> E3["遍历用户接口"]
    E3 --> E4["查询历史数据"]
    E4 --> E5{数据量<br/>≥ 168?}
    E5 -->|否| E6["跳过"]
    E5 -->|是| E7["调用预测"]
    E7 --> E8["保存结果"]
    E8 --> E9{还有<br/>接口?}
    E9 -->|是| E3
    E9 -->|否| E10["用户预测完成"]
    
    D11 --> F["等待两个任务"]
    E10 --> F
    F --> G["任务完成<br/>记录日志"]
```

## 7. 批量保存优化

```mermaid
graph LR
    A["预测结果"] --> B["添加到临时列表<br/>tmpSaveList"]
    B --> C{列表大小<br/>≥ 500?}
    C -->|是| D["批量保存到数据库<br/>saveBatch()"]
    D --> E["清空临时列表"]
    E --> B
    C -->|否| F["继续收集"]
    F --> B
    
    G["所有接口预测完成"] --> H{临时列表<br/>非空?}
    H -->|是| I["保存剩余数据"]
    H -->|否| J["完成"]
    I --> J
```

## 8. 置信区间说明

```
预测值 ± 置信区间

示例：预测值 = 165 请求/小时
置信区间下界 = 140
置信区间上界 = 190

含义：95%的置信水平下，
实际值有95%的概率落在[140, 190]范围内
```

## 9. 查询接口详解

### 9.1 获取流量预测图表

**请求**
```
GET /forecast/chart?interfaceId=12345&days=7&type=2&includeConfidence=true
```

**参数说明**
- `interfaceId`: 接口ID
- `days`: 查询天数（默认7天）
- `type`: 分析类型（0=全部, 1=上传接口, 2=使用接口）
- `includeConfidence`: 是否包含置信区间（默认false）

**响应**
```json
{
  "code": 0,
  "data": {
    "interfaceId": 12345,
    "interfaceName": "获取用户信息",
    "path": "/api/v1/user/info",
    "method": "prophet",
    "timeLabels": ["2025-11-01 10:00", "2025-11-01 11:00", ...],
    "actualValues": [150, 180, null, null, ...],
    "predictedValues": [null, null, 165, 175, ...],
    "confidenceLower": [null, null, 140, 150, ...],
    "confidenceUpper": [null, null, 190, 200, ...],
    "splitIndex": 168,
    "summary": {
      "avgHistorical": 165.5,
      "maxHistorical": 250,
      "avgForecast": 172.3,
      "maxForecast": 280,
      "peakTime": "2025-11-02 14:00",
      "growthRate": 4.12
    }
  }
}
```

### 9.2 获取热门接口预测排行

**请求**
```
GET /forecast/top?topN=10&hours=24&type=2
```

**参数说明**
- `topN`: 返回前N个（默认10）
- `hours`: 预测时段（默认24小时）
- `type`: 分析类型

**响应**
```json
{
  "code": 0,
  "data": [
    {
      "interfaceInfoId": 12345,
      "interfaceName": "获取用户信息",
      "predictedRequestCount": 4200,
      "timeLabel": "2025-11-02 10:00",
      "dataType": "forecast",
      "modelType": "prophet",
      "accuracyScore": 0.92
    }
  ]
}
```

### 9.3 获取流量统计摘要

**请求**
```
GET /forecast/summary/12345?days=7&type=2
```

**响应**
```json
{
  "code": 0,
  "data": {
    "avgHistorical": 165.5,
    "maxHistorical": 250,
    "avgForecast": 172.3,
    "maxForecast": 280,
    "peakTime": "2025-11-02 14:00",
    "growthRate": 4.12
  }
}
```

### 9.4 获取实时流量监控

**请求**
```
GET /forecast/realtime?interfaceId=12345&type=2
```

**响应**
```json
{
  "code": 0,
  "data": [
    {
      "interfaceInfoId": 12345,
      "interfaceName": "获取用户信息",
      "timeLabel": "10:00",
      "actualRequestCount": 150,
      "predictedRequestCount": 165,
      "avgLatency": 45,
      "successRate": 99.5,
      "confidenceLower": 140,
      "confidenceUpper": 190,
      "modelType": "prophet"
    }
  ]
}
```

## 10. 核心代码位置

| 组件 | 文件路径 |
|------|---------|
| 预测服务 | `api-backend/api-service/src/main/java/com/cui/project/service/data/PythonTimeSeriesForecastService.java` |
| HTTP客户端 | `api-backend/api-service/src/main/java/com/cui/project/api/PythonForecastClient.java` |
| 查询接口 | `api-backend/api-service/src/main/java/com/cui/project/controller/TrafficForecastController.java` |
| 预测结果实体 | `api-backend/api-service/src/main/java/com/cui/project/model/entity/InterfaceTrafficForecast.java` |
| 模型类型枚举 | `api-backend/api-service/src/main/java/com/cui/project/model/enums/ForecastTypeEnum.java` |
| Python服务 | `api-backend/python-forecast-service/app.py` |

## 11. 配置参数

```properties
# Python预测服务配置
python.forecast.service.url=http://localhost:5000
python.forecast.service.timeout=30000

# 预测参数
forecast.min.data.size=168              # 最小预测数据量（小时）
forecast.default.hours=24               # 默认预测时长（小时）
forecast.default.model=prophet          # 默认预测模型
forecast.confidence.level=0.95           # 默认置信水平

# 批量保存配置
forecast.batch.size=500                 # 批量保存大小
forecast.tmp.list.size=1000             # 临时列表初始容量
```

## 12. 性能优化

### 12.1 数据库优化
- **分区表**：按forecast_date分区，加快查询
- **索引**：在interface_info_id、forecast_time上建立复合索引
- **批量插入**：使用批量保存减少数据库交互

### 12.2 并发优化
- **并行执行**：接口级和用户接口级预测并行进行
- **异步线程池**：使用ioExecutor异步执行
- **异常隔离**：单个接口失败不影响其他接口

### 12.3 网络优化
- **连接超时**：5秒建立连接
- **数据超时**：30秒等待数据
- **连接池**：复用HTTP连接

## 13. 监控指标

| 指标 | 说明 | 告警阈值 |
|------|------|---------|
| 预测成功率 | 成功预测接口数 / 总接口数 | < 90% |
| 预测耗时 | 单个接口预测时间 | > 10秒 |
| 模型准确度 | 平均MAPE值 | > 15% |
| 数据库写入速度 | 每秒插入记录数 | < 1000 |
| Python服务可用性 | 服务响应成功率 | < 95% |

## 14. 异常处理

```mermaid
graph TD
    A["预测任务执行"] --> B{数据库<br/>连接?}
    B -->|失败| C["记录错误日志<br/>整个任务失败"]
    B -->|成功| D["查询活跃接口"]
    D --> E{接口<br/>预测}
    E -->|失败| F["记录单个接口错误<br/>继续下一个接口"]
    E -->|成功| G["保存预测结果"]
    G --> H{还有<br/>接口?}
    H -->|是| E
    H -->|否| I["任务完成"]
    F --> H
```

## 15. 灰度与AB测试

- **模型对比**：同时使用多个模型预测，对比准确度
- **灰度上线**：新模型先在部分接口上线
- **准确度评估**：定期对比预测值与实际值
- **自动切换**：准确度更高的模型自动成为默认

## 16. 故障恢复

| 故障 | 表现 | 恢复方案 |
|------|------|---------|
| Python服务不可用 | 预测请求超时 | 重试3次，失败则跳过 |
| 数据库连接失败 | 无法保存预测 | 内存缓存，定时重试 |
| 历史数据不足 | 无法预测 | 跳过该接口，等待数据积累 |
| 网络延迟高 | 预测耗时长 | 增加超时时间，异步处理 |
