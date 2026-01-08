package com.cui.project.model.dto.interfaceInfo;


import lombok.Data;

import java.io.Serializable;


/**
 * 创建请求
 *
 * @TableName product
 */
@Data
public class InterfaceInfoAddRequest implements Serializable {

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
    private String imageUrl;
    private String host;
    private String result;
    /**
     * 响应头
     */
    private String responseHeader;
    /**
     * 请求类型
     */
    private String method;
    /**
     * 是否免费（0-免费，1-付费）
     */
    private Integer free;

    private static final long serialVersionUID = 1L;
}