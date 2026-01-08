package com.cui.project.model.dto.interfaceInfo;


import lombok.Data;

import java.io.Serializable;


/**
 * 调用请求
 *
 * @TableName product
 */
@Data
public class InterfaceInfoInvokeRequest implements Serializable {

    /**
     * 名称
     */
    private Long id;


    private String userRequestParams;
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
    private String host;

    /**
     * 请求类型
     */
    private String method;


    private static final long serialVersionUID = 1L;
}