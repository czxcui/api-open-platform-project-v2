package com.cui.project.mapper;

import com.cui.project.model.entity.UserInterfaceTrafficMetrics;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
* @author 19588
* @description 针对表【user_interface_traffic_metrics(接口流量时序统计表（分钟级）)】的数据库操作Mapper
* @createDate 2025-11-10 13:34:35
* @Entity com.cui.project.model.entity.UserInterfaceTrafficMetrics
*/
public interface UserInterfaceTrafficMetricsMapper extends BaseMapper<UserInterfaceTrafficMetrics> {

    List<Map<String,Object>> selectActiveUserInterfaces(LocalDateTime startTime, LocalDateTime endTime);

}




