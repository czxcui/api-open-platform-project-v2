package com.cui.project.model.dto.userInterfaceInfo;


import lombok.Data;

import java.io.Serializable;


/**
 * 创建请求
 *
 * @TableName product
 */
@Data
public class UserInterfaceInfoInvokeRequest implements Serializable {

    /**
     * 名称
     */
    private Long id;


    private String userRequestParams;



    private static final long serialVersionUID = 1L;
}