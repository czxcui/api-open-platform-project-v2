# UC-可视化分析 时序图

## 1. 可视化分析完整流程时序图

```mermaid
sequenceDiagram
    participant User as 用户
    participant Frontend as 前端应用<br/>InterfaceInfoAnalysis
    participant Controller as TrafficForecastController
    participant Service as TrafficForecastService
    participant MetricsMapper as MetricsMapper<br/>指标查询
    participant ForecastMapper as ForecastMapper<br/>预测查询
    participant Database as 数据库
    participant ECharts as ECharts<br/>图表渲染

    User->>Frontend: 1. 进入可视化分析页面<br/>选择分析类型（全部/上传/使用）

    Frontend->>Frontend: 2. 加载接口列表<br/>getInterfaceNamesUsingGet()

    Frontend->>Frontend: 3. 初始化分析组件<br/>TopInvoke、TopForecast、TrafficForecastChart等

    User->>Frontend: 4. 选择接口和时间范围

    Frontend->>Controller: 5. 查询流量预测图表<br/>POST /api/traffic/forecast/chart

    Controller->>Controller: 6. 参数验证<br/>interfaceId、type、queryType等

    Controller->>Service: 7. 查询历史流量数据<br/>startTime = now - 7天<br/>endTime = now

    Service->>MetricsMapper: 8. 查询接口流量指标<br/>SELECT * FROM interface_traffic_metrics<br/>WHERE interface_id = ? AND time BETWEEN ? AND ?

    MetricsMapper->>Database: 查询历史数据

    Database-->>MetricsMapper: 返回历史流量数据

    MetricsMapper-->>Service: 返回List<InterfaceTrafficMetrics>

    Service->>Service: 9. 查询预测数据<br/>startTime = now<br/>endTime = now + 1天

    Service->>ForecastMapper: 10. 查询预测流量数据<br/>SELECT * FROM interface_traffic_forecast<br/>WHERE interface_id = ? AND forecast_time BETWEEN ? AND ?

    ForecastMapper->>Database: 查询预测数据

    Database-->>ForecastMapper: 返回预测流量数据

    ForecastMapper-->>Service: 返回List<InterfaceTrafficForecast>

    Service->>Service: 11. 构造图表数据<br/>buildChartData()
    Note over Service: 数据转换：<br/>• 时间标签<br/>• 实际值<br/>• 预测值<br/>• 置信区间

    Service->>Service: 12. 计算统计摘要
    Note over Service: • 历史平均流量<br/>• 预测平均流量<br/>• 增长率<br/>• 峰值时间

    Service-->>Controller: 13. 返回TrafficForecastChartVO

    Controller-->>Frontend: 14. HTTP 200<br/>+ 图表数据

    Frontend->>Frontend: 15. 解析响应数据<br/>提取时间标签、实际值、预测值等

    Frontend->>ECharts: 16. 生成ECharts配置<br/>useMemo()动态生成

    ECharts->>ECharts: 17. 渲染图表<br/>线图、面积图、置信区间

    Frontend-->>User: 18. 显示可视化分析结果
```

## 2. 分析组件详解

### 2.1 TopInvoke（调用次数排行）

```mermaid
sequenceDiagram
    participant User as 用户
    participant Component as TopInvoke组件
    participant Controller as AnalysisController
    participant Database as 数据库
    participant ECharts as ECharts

    User->>Component: 1. 输入TopN值

    Component->>Controller: 2. GET /api/analysis/top/invoke<br/>size, type

    Controller->>Database: 3. 查询调用日志统计<br/>按接口分组统计调用次数

    Database-->>Controller: 4. 返回统计结果

    Controller-->>Component: 5. 返回InterfaceInfoVO列表

    Component->>Component: 6. 转换数据<br/>Map<name, totalNum>

    Component->>ECharts: 7. 生成饼图配置<br/>name、value

    ECharts->>ECharts: 8. 渲染饼图<br/>显示调用次数占比

    ECharts-->>User: 9. 显示TopN调用排行
```

### 2.2 TopForecast（预测排行）

```mermaid
sequenceDiagram
    participant User as 用户
    participant Component as TopForecast组件
    participant Controller as TrafficForecastController
    participant Database as 数据库
    participant ECharts as ECharts

    User->>Component: 1. 输入TopN和预测时段

    Component->>Controller: 2. GET /api/traffic/forecast/top<br/>topN, hours, type

    Controller->>Database: 3. 查询预测数据<br/>按接口分组求和

    Database-->>Controller: 4. 返回预测结果

    Controller->>Controller: 5. 排序并截断TopN

    Controller-->>Component: 6. 返回TrafficForecastVo列表

    Component->>Component: 7. 转换数据<br/>按预测量排序

    Component->>ECharts: 8. 生成横向柱状图<br/>接口名、预测量

    ECharts->>ECharts: 9. 渲染柱状图<br/>显示预测排行

    ECharts-->>User: 10. 显示热门接口预测
```

### 2.3 TrafficForecastChart（流量预测图表）

```mermaid
sequenceDiagram
    participant User as 用户
    participant Component as TrafficForecastChart组件
    participant Controller as TrafficForecastController
    participant Database as 数据库
    participant ECharts as ECharts

    User->>Component: 1. 选择接口、时间范围、查询类型

    Component->>Controller: 2. POST /api/traffic/forecast/chart<br/>TrafficForecastQueryRequest

    Controller->>Database: 3. 查询历史和预测数据<br/>根据queryType选择

    Database-->>Controller: 4. 返回数据

    Controller->>Controller: 5. 构造图表数据<br/>合并历史和预测

    Controller-->>Component: 6. 返回TrafficForecastChartVO

    Component->>Component: 7. 生成ECharts配置<br/>多系列图表

    Component->>ECharts: 8. 配置包含：<br/>• 实际流量线<br/>• 预测流量线<br/>• 置信区间<br/>• 历史/预测分界线

    ECharts->>ECharts: 9. 渲染组合图表

    ECharts-->>User: 10. 显示流量预测图表
```

### 2.4 RealtimeTraffic（实时流量监控）

```mermaid
sequenceDiagram
    participant User as 用户
    participant Component as RealtimeTraffic组件
    participant Controller as TrafficForecastController
    participant Database as 数据库
    participant ECharts as ECharts

    User->>Component: 1. 选择接口（可选）

    Component->>Controller: 2. GET /api/traffic/forecast/realtime<br/>interfaceId, type

    Controller->>Database: 3. 查询最近1小时数据<br/>实际流量、预测流量、延迟、成功率

    Database-->>Controller: 4. 返回实时数据

    Controller-->>Component: 5. 返回TrafficForecastVo列表

    Component->>Component: 6. 数据转换<br/>按接口分组、按时间排序

    Component->>ECharts: 7. 生成多个图表配置<br/>• 流量对比<br/>• 平均延迟<br/>• 成功率

    ECharts->>ECharts: 8. 渲染多个图表<br/>Line Chart + Area Chart

    ECharts-->>User: 9. 显示实时流量监控
```

### 2.5 TrafficSummary（流量统计摘要）

```mermaid
sequenceDiagram
    participant User as 用户
    participant Component as TrafficSummary组件
    participant Controller as TrafficForecastController
    participant Database as 数据库
    participant Component2 as 统计卡片

    User->>Component: 1. 选择接口

    Component->>Controller: 2. GET /api/traffic/forecast/summary/{interfaceId}<br/>days, type

    Controller->>Database: 3. 查询历史和预测数据

    Database-->>Controller: 4. 返回数据

    Controller->>Controller: 5. 计算统计指标<br/>平均值、最大值、增长率等

    Controller-->>Component: 6. 返回TrafficSummary

    Component->>Component2: 7. 渲染统计卡片<br/>• 历史平均<br/>• 预测平均<br/>• 增长率<br/>• 历史峰值<br/>• 预测峰值

    Component2->>Component2: 8. 显示关键指标

    Component2-->>User: 9. 显示流量统计摘要
```

## 3. 图表类型详解

### 3.1 流量预测图表

**包含元素**
- 实际流量线（蓝色实线）
- 预测流量线（红色虚线）
- 置信区间（阴影区域）
- 历史/预测分界线（虚线标记）

**交互功能**
- 鼠标悬停显示数值
- 点击图例切换显示/隐藏
- 缩放和拖拽

### 3.2 调用次数排行（饼图）

**特点**
- 显示Top N接口的调用占比
- 支持自定义Top N值
- 环形饼图设计

**交互功能**
- 鼠标悬停显示百分比
- 点击图例过滤显示

### 3.3 预测排行（横向柱状图）

**特点**
- 显示预测流量最高的接口
- 支持自定义时段
- 颜色梯度表示大小

**交互功能**
- 鼠标悬停显示具体数值
- 支持缩放

### 3.4 实时流量监控（多图表组合）

**包含图表**
- 流量对比（线图+面积图）
- 平均延迟（线图）
- 成功率（线图）

**特点**
- 支持多接口对比
- 实时数据更新
- 详细的Tooltip信息

## 4. 数据结构详解

### 4.1 TrafficForecastChartVO

```json
{
  "interfaceId": 12345,
  "interfaceName": "获取用户信息",
  "path": "/api/v1/user/info",
  "method": "prophet",
  "timeLabels": ["2025-12-01 10:00", "2025-12-01 11:00", ...],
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
    "peakTime": "2025-12-02 14:00",
    "growthRate": 4.12
  }
}
```

### 4.2 TrafficForecastVo

```json
{
  "interfaceInfoId": 12345,
  "interfaceName": "获取用户信息",
  "predictedRequestCount": 4200,
  "timeLabel": "2025-12-02 10:00",
  "dataType": "forecast",
  "modelType": "prophet",
  "accuracyScore": 0.92,
  "avgLatency": 45,
  "successRate": 99.5
}
```

### 4.3 TrafficSummary

```json
{
  "avgHistorical": 165.5,
  "maxHistorical": 250,
  "avgForecast": 172.3,
  "maxForecast": 280,
  "peakTime": "2025-12-02 14:00",
  "growthRate": 4.12
}
```

## 5. 核心代码位置

| 组件 | 文件路径 |
|------|---------|
| 分析页面 | `api-frontend/src/pages/UploadInterface/InterfaceInfoAnalysis/index.tsx` |
| 调用排行 | `api-frontend/src/components/analysis/topInvoke.tsx` |
| 预测排行 | `api-frontend/src/components/analysis/topForecast.tsx` |
| 流量预测图表 | `api-frontend/src/components/analysis/trafficForecastChart.tsx` |
| 实时流量 | `api-frontend/src/components/analysis/realtimeTraffic.tsx` |
| 流量摘要 | `api-frontend/src/components/analysis/trafficSummary.tsx` |
| 后端控制器 | `api-backend/api-service/src/main/java/com/cui/project/controller/TrafficForecastController.java` |
| 前端API | `api-frontend/src/services/api-backend/trafficForecastController.ts` |

## 6. 查询参数详解

### 6.1 TrafficForecastQueryRequest

| 参数 | 类型 | 说明 | 默认值 |
|------|------|------|--------|
| interfaceId | Long | 接口ID | 必填 |
| startTime | Date | 开始时间 | now - 7天 |
| endTime | Date | 结束时间 | now + 1天 |
| queryType | String | 查询类型 | all |
| timeGranularity | String | 时间粒度 | day |
| modelType | String | 模型类型 | prophet |
| includeConfidence | Boolean | 是否包含置信区间 | false |

### 6.2 查询类型（queryType）

| 值 | 说明 |
|-----|------|
| historical | 仅历史数据 |
| forecast | 仅预测数据 |
| all | 历史+预测 |

### 6.3 时间粒度（timeGranularity）

| 值 | 说明 |
|-----|------|
| minute | 分钟级 |
| hour | 小时级 |
| day | 天级 |

### 6.4 模型类型（modelType）

| 值 | 说明 |
|-----|------|
| prophet | Prophet模型 |
| lstm | LSTM模型 |
| arima | ARIMA模型 |
| ensemble | 集成模型 |

## 7. 分析类型（type）

| 值 | 说明 |
|-----|------|
| 0 | 全部接口（管理员） |
| 1 | 用户上传的接口 |
| 2 | 用户使用的接口 |

## 8. 性能优化

### 8.1 前端优化

| 优化策略 | 说明 |
|---------|------|
| useMemo | 缓存图表配置，避免重复计算 |
| 异步加载 | 2.3秒延迟显示，提升用户体验 |
| 图表缓存 | 缓存接口列表到localStorage |
| 虚拟滚动 | 处理大量数据时的性能优化 |

### 8.2 后端优化

| 优化策略 | 说明 |
|---------|------|
| 数据库索引 | 在interface_id、time_bucket上建立索引 |
| 批量查询 | 使用in()批量查询接口信息 |
| 数据聚合 | 在数据库层面进行分组求和 |
| 缓存结果 | 缓存热点查询结果 |

## 9. 监控指标

| 指标 | 说明 | 告警阈值 |
|------|------|---------|
| 图表加载时间 | 从请求到显示的时间 | > 5秒 |
| 数据查询耗时 | 数据库查询时间 | > 2秒 |
| 图表渲染时间 | ECharts渲染时间 | > 1秒 |
| 内存占用 | 前端内存使用 | > 100MB |

## 10. 用户交互流程

```mermaid
graph TD
    A["进入分析页面"] --> B["选择分析类型"]
    B --> C["加载接口列表"]
    C --> D["显示分析组件"]
    D --> E["用户选择接口"]
    E --> F["选择时间范围"]
    F --> G["选择查询参数"]
    G --> H["点击查询"]
    H --> I["加载数据"]
    I --> J["渲染图表"]
    J --> K["显示分析结果"]
    K --> L["用户交互"]
    L --> M{操作类型?}
    M -->|切换接口| E
    M -->|修改时间| F
    M -->|修改参数| G
    M -->|导出数据| N["导出图表/数据"]
```

## 11. 异常处理

```mermaid
graph TD
    A["查询数据"] --> B{查询<br/>成功?}
    B -->|否| C["显示错误提示"]
    B -->|是| D{数据<br/>为空?}
    D -->|是| E["显示空状态"]
    D -->|否| F["渲染图表"]
    F --> G{渲染<br/>成功?}
    G -->|否| H["显示渲染错误"]
    G -->|是| I["显示分析结果"]
```

## 12. 图表配置示例

### 12.1 流量预测图表配置

```javascript
const option = {
  title: { text: '流量预测' },
  tooltip: { trigger: 'axis' },
  legend: { data: ['实际流量', '预测流量'] },
  xAxis: { type: 'category', data: timeLabels },
  yAxis: { type: 'value', name: '请求数' },
  series: [
    {
      name: '实际流量',
      type: 'line',
      data: actualValues,
      markLine: { data: [{ xAxis: splitIndex }] }
    },
    {
      name: '预测流量',
      type: 'line',
      data: predictedValues,
      lineStyle: { type: 'dashed' }
    }
  ]
};
```

### 12.2 调用排行饼图配置

```javascript
const option = {
  title: { text: 'Top N 调用次数最多的接口' },
  tooltip: { trigger: 'item' },
  series: [{
    type: 'pie',
    radius: ['45%', '70%'],
    data: chartData,
    label: { formatter: '{b}\n{d}%' }
  }]
};
```

## 13. 最佳实践

### 13.1 数据查询

- 设置合理的时间范围（默认7天历史+1天预测）
- 使用分页查询大数据量
- 缓存热点查询结果

### 13.2 图表展示

- 使用合适的图表类型
- 提供清晰的图例和标签
- 支持交互操作（缩放、拖拽等）

### 13.3 用户体验

- 显示加载动画
- 提供错误提示
- 支持数据导出
- 记住用户选择

## 14. 扩展功能建议

- 支持自定义时间范围
- 支持多接口对比
- 支持数据导出（CSV、PDF）
- 支持告警规则设置
- 支持数据钻取分析
- 支持自定义仪表板
- 支持实时数据推送
- 支持异常检测和预警

## 15. 故障恢复

| 故障 | 表现 | 恢复方案 |
|------|------|---------|
| 数据库连接失败 | 无法加载数据 | 显示错误提示，重试 |
| 图表渲染失败 | 图表显示异常 | 清除缓存，重新渲染 |
| 内存溢出 | 页面卡顿 | 清理不必要的数据 |
| 网络超时 | 请求超时 | 增加超时时间，重试 |
