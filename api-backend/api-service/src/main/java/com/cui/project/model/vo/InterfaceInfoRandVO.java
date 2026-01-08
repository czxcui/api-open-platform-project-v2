package com.cui.project.model.vo;

import com.api.common.model.entity.InterfaceInfo;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.Date;

/**
 * 帖子视图
 *
 * @author cui
 * @TableName product
 */
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
public class InterfaceInfoRandVO  {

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

    private String host;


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

    private String userName;

    /**
     * 是否免费（0-免费，1-付费）
     */
    private Integer free;

    private static final long serialVersionUID = 1L;
}