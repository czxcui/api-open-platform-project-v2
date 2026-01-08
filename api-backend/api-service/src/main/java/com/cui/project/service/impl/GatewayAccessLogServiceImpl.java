package com.cui.project.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.cui.project.mapper.GatewayAccessLogMapper;
import com.cui.project.service.GatewayAccessLogService;
import com.api.common.model.entity.GatewayAccessLog;

import org.springframework.stereotype.Service;

/**
* @author 19588
* @description 针对表【gateway_access_log(网关请求日志（含风控特征）)】的数据库操作Service实现
* @createDate 2025-09-11 13:41:42
*/
@Service
public class GatewayAccessLogServiceImpl extends ServiceImpl<GatewayAccessLogMapper, GatewayAccessLog>
    implements GatewayAccessLogService {

}




