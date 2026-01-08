package com.cui.project.model.vo;

import com.api.common.common.ErrorCode;
import com.api.common.model.entity.InterfaceInfo;
import com.cui.project.exception.BusinessException;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.springframework.beans.BeanUtils;

import java.util.Date;

/**
 * 帖子视图
 *
 * @author cui
 * @TableName product
 */
@EqualsAndHashCode(callSuper = true)
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
public class InterfaceInfoVO extends InterfaceInfo {
    private Long id;

    /**
     * 名称
     */
    private String name;

    /**
     * 描述
     */
    private String description;

    /**
     * 接口地址
     */
    private String url;

    /**
     * 请求头
     */
    private String requestHeader;
    private String requestParams;

    /**
     * 响应头
     */
    private String responseHeader;
    private String imageUrl;
    private String host;
    private String resultType;
    private String result;

    /**
     * 接口状态（0-关闭，1-开启）
     */
    private Integer status;

    /**
     * 请求类型
     */
    private String method;

    /**
     * 创建人
     */
    private Long userId;

    /**
     * 创建时间
     */
    private Date createTime;

    /**
     * 更新时间
     */
    private Date updateTime;
    /**
     * 调用次数
     */
    private Integer totalNum;
    /**
     * 是否免费（0-免费，1-付费）
     */
    private Integer free;

    /**
     * 是否收藏
     */
    private Integer liked;

    private static final long serialVersionUID = 1L;



    public static InterfaceInfoVO getToVo(InterfaceInfo info){
        if(info==null){
            throw new BusinessException(ErrorCode.OPERATION_ERROR);
        }
        InterfaceInfoVO vo = new InterfaceInfoVO();
        BeanUtils.copyProperties(info,vo);
        return vo;
    }
}