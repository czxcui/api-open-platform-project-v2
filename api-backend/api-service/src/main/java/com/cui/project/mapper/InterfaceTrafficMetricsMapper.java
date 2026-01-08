package com.cui.project.mapper;

import com.cui.project.model.entity.InterfaceTrafficMetrics;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

import java.time.LocalDateTime;
import java.util.List;

/**
* @author 19588
* @description 针对表【interface_traffic_metrics(接口流量时序统计表（分钟级）)】的数据库操作Mapper
* @createDate 2025-11-02 12:39:16
* @Entity com.cui.project.model.entity.InterfaceTrafficMetrics
*/
public interface InterfaceTrafficMetricsMapper extends BaseMapper<InterfaceTrafficMetrics> {

    List<Long> selectActiveInterfaceIds(LocalDateTime startTime, LocalDateTime endTime);
}




