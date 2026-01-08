package com.cui.project.model.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.io.Serializable;
import java.util.Date;
import lombok.Data;

/**
 * 接口流量时序统计表（小时级）
 * @TableName interface_traffic_metrics_hourly
 */
@TableName(value ="interface_traffic_metrics_hourly")
@Data
public class InterfaceTrafficMetricsHourly implements Serializable {
    /**
     * 主键
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 接口ID
     */
    @TableField("interface_info_id")
    private Long interfaceInfoId;

    /**
     * 时间桶（精确到小时）
     */
    @TableField("time_bucket")
    private Date timeBucket;

    /**
     * 请求次数
     */
    @TableField("request_count")
    private Integer requestCount;

    /**
     * 成功次数
     */
    @TableField("success_count")
    private Integer successCount;

    /**
     * 失败次数
     */
    @TableField("fail_count")
    private Integer failCount;

    /**
     * 平均响应时间（毫秒）
     */
    @TableField("avg_latency_ms")
    private Integer avgLatencyMs;

    /**
     * P95响应时间
     */
    @TableField("p95_latency_ms")
    private Integer p95LatencyMs;

    /**
     * P99响应时间
     */
    @TableField("p99_latency_ms")
    private Integer p99LatencyMs;

    /**
     * 总请求体大小
     */
    @TableField("total_body_size")
    private Long totalBodySize;

    /**
     * 独立用户数
     */
    @TableField("unique_users")
    private Integer uniqueUsers;

    /**
     * 独立IP数
     */
    @TableField("unique_ips")
    private Integer uniqueIps;

    /**
     * 创建时间
     */
    @TableField("created_at")
    private Date createdAt;

    @TableField(exist = false)
    private static final long serialVersionUID = 1L;

    @Override
    public boolean equals(Object that) {
        if (this == that) {
            return true;
        }
        if (that == null) {
            return false;
        }
        if (getClass() != that.getClass()) {
            return false;
        }
        InterfaceTrafficMetricsHourly other = (InterfaceTrafficMetricsHourly) that;
        return (this.getId() == null ? other.getId() == null : this.getId().equals(other.getId()))
            && (this.getInterfaceInfoId() == null ? other.getInterfaceInfoId() == null : this.getInterfaceInfoId().equals(other.getInterfaceInfoId()))
            && (this.getTimeBucket() == null ? other.getTimeBucket() == null : this.getTimeBucket().equals(other.getTimeBucket()))
            && (this.getRequestCount() == null ? other.getRequestCount() == null : this.getRequestCount().equals(other.getRequestCount()))
            && (this.getSuccessCount() == null ? other.getSuccessCount() == null : this.getSuccessCount().equals(other.getSuccessCount()))
            && (this.getFailCount() == null ? other.getFailCount() == null : this.getFailCount().equals(other.getFailCount()))
            && (this.getAvgLatencyMs() == null ? other.getAvgLatencyMs() == null : this.getAvgLatencyMs().equals(other.getAvgLatencyMs()))
            && (this.getP95LatencyMs() == null ? other.getP95LatencyMs() == null : this.getP95LatencyMs().equals(other.getP95LatencyMs()))
            && (this.getP99LatencyMs() == null ? other.getP99LatencyMs() == null : this.getP99LatencyMs().equals(other.getP99LatencyMs()))
            && (this.getTotalBodySize() == null ? other.getTotalBodySize() == null : this.getTotalBodySize().equals(other.getTotalBodySize()))
            && (this.getUniqueUsers() == null ? other.getUniqueUsers() == null : this.getUniqueUsers().equals(other.getUniqueUsers()))
            && (this.getUniqueIps() == null ? other.getUniqueIps() == null : this.getUniqueIps().equals(other.getUniqueIps()))
            && (this.getCreatedAt() == null ? other.getCreatedAt() == null : this.getCreatedAt().equals(other.getCreatedAt()));
    }

    @Override
    public int hashCode() {
        final int prime = 31;
        int result = 1;
        result = prime * result + ((getId() == null) ? 0 : getId().hashCode());
        result = prime * result + ((getInterfaceInfoId() == null) ? 0 : getInterfaceInfoId().hashCode());
        result = prime * result + ((getTimeBucket() == null) ? 0 : getTimeBucket().hashCode());
        result = prime * result + ((getRequestCount() == null) ? 0 : getRequestCount().hashCode());
        result = prime * result + ((getSuccessCount() == null) ? 0 : getSuccessCount().hashCode());
        result = prime * result + ((getFailCount() == null) ? 0 : getFailCount().hashCode());
        result = prime * result + ((getAvgLatencyMs() == null) ? 0 : getAvgLatencyMs().hashCode());
        result = prime * result + ((getP95LatencyMs() == null) ? 0 : getP95LatencyMs().hashCode());
        result = prime * result + ((getP99LatencyMs() == null) ? 0 : getP99LatencyMs().hashCode());
        result = prime * result + ((getTotalBodySize() == null) ? 0 : getTotalBodySize().hashCode());
        result = prime * result + ((getUniqueUsers() == null) ? 0 : getUniqueUsers().hashCode());
        result = prime * result + ((getUniqueIps() == null) ? 0 : getUniqueIps().hashCode());
        result = prime * result + ((getCreatedAt() == null) ? 0 : getCreatedAt().hashCode());
        return result;
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        sb.append(getClass().getSimpleName());
        sb.append(" [");
        sb.append("Hash = ").append(hashCode());
        sb.append(", id=").append(id);
        sb.append(", interfaceInfoId=").append(interfaceInfoId);
        sb.append(", timeBucket=").append(timeBucket);
        sb.append(", requestCount=").append(requestCount);
        sb.append(", successCount=").append(successCount);
        sb.append(", failCount=").append(failCount);
        sb.append(", avgLatencyMs=").append(avgLatencyMs);
        sb.append(", p95LatencyMs=").append(p95LatencyMs);
        sb.append(", p99LatencyMs=").append(p99LatencyMs);
        sb.append(", totalBodySize=").append(totalBodySize);
        sb.append(", uniqueUsers=").append(uniqueUsers);
        sb.append(", uniqueIps=").append(uniqueIps);
        sb.append(", createdAt=").append(createdAt);
        sb.append(", serialVersionUID=").append(serialVersionUID);
        sb.append("]");
        return sb.toString();
    }
}