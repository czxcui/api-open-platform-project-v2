package com.cui.project.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.cui.project.model.entity.InterfaceTrafficMetrics;
import com.cui.project.service.InterfaceTrafficMetricsService;
import com.cui.project.mapper.InterfaceTrafficMetricsMapper;
import org.springframework.stereotype.Service;

/**
* @author 19588
* @description 针对表【interface_traffic_metrics(接口流量时序统计表（分钟级）)】的数据库操作Service实现
* @createDate 2025-11-02 12:39:16
*/
@Service
public class InterfaceTrafficMetricsServiceImpl extends ServiceImpl<InterfaceTrafficMetricsMapper, InterfaceTrafficMetrics>
    implements InterfaceTrafficMetricsService{

}




