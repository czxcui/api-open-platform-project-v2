package com.cui.project.model.dto.trafficForecast;

import com.api.common.common.PageRequest;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serializable;
import java.util.Date;

/**
 * 流量预测查询请求
 *
 * @author cui
 */
@EqualsAndHashCode(callSuper = true)
@Data
public class TrafficForecastQueryRequest extends PageRequest implements Serializable {

    /**
     * 接口ID（必填）
     */
    private Long interfaceId;

    /**
     * 开始时间
     */
    private Date startTime;

    /**
     * 结束时间
     */
    private Date endTime;

    /**
     * 查询类型：historical（历史）/ forecast（预测）/ all（全部）
     */
    private String queryType;

    /**
     * 时间粒度：minute（分钟）/ hour（小时）/ day（天）
     */
    private String timeGranularity;

    /**
     * 模型类型：prophet / lstm / arima / ensemble
     */
    private String modelType;

    /**
     * 是否包含置信区间
     */
    private Boolean includeConfidence;

    private static final long serialVersionUID = 1L;

}
