package com.cui.project.mapper;

import com.api.common.model.entity.InterfaceInfo;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cui.project.model.vo.InterfaceInfoRandVO;
import org.apache.ibatis.annotations.Param;

import java.util.List;


/**
 * @author 86176
 * @description 针对表【interface_info(接口信息)】的数据库操作Mapper
 * @createDate 2024-09-26 11:22:31
 * @Entity generator.domain.InterfaceInfo
 */
public interface InterfaceInfoMapper extends BaseMapper<InterfaceInfo> {



    List<InterfaceInfoRandVO> rand(@Param("ids") List<Long> ids);


    List<InterfaceInfo> getTags(Long userId);

    List<Long> byUseInterfaceId(Long userId);
}




