package com.cui.project.model.dto.interfaceInfo;

import com.api.common.common.PageRequest;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serializable;

/**
 * 查询请求
 *
 * @author cui
 */
@EqualsAndHashCode(callSuper = true)
@Data
public class InterfaceInfoQueryRequest extends PageRequest implements Serializable {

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

    private String searchText;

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
     * 是否免费（0-免费，1-付费）
     */
    private Integer free;


    private static final long serialVersionUID = 1L;
}