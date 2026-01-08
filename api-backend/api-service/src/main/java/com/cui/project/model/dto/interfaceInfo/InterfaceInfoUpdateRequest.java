package com.cui.project.model.dto.interfaceInfo;

import lombok.Data;

import java.io.Serializable;

/**
 * 更新请求
 *
 * @TableName product
 */
@Data
public class InterfaceInfoUpdateRequest implements Serializable {

    /**
     * 主键
     */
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

    /**
     * 请求参数
     *[
     *        {"name": "username", "type": "string"}
     * ]
     */
    private String requestParams;

    /**
     * 响应头
     */
    private String responseHeader;

    private String imageUrl;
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
     * 是否免费（0-免费，1-付费）
     */
    private Integer free;

    private static final long serialVersionUID = 1L;
}