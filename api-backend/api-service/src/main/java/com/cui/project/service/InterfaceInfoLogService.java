package com.cui.project.service;

import com.api.common.model.entity.InterfaceInfoLog;
import com.api.common.model.entity.User;
import com.baomidou.mybatisplus.extension.service.IService;
import com.cui.project.model.vo.InterfaceInfoLogListVo;

/**
* @author 86176
* @description 针对表【interface_info_log】的数据库操作Service
* @createDate 2024-10-16 12:48:44
*/
public interface InterfaceInfoLogService extends IService<InterfaceInfoLog> {


    InterfaceInfoLogListVo listInterfaceInfoLogHistoryById(Long interfaceInfoId, User loginUser);
}
