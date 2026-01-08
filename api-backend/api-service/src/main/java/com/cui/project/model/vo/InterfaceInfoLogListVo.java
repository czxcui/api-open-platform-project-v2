package com.cui.project.model.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Date;
import java.util.List;

/**
 * @author: 崔老爷
 * Date: 2024/10/16 9:07
 * @Description:
 */
@Data
public class InterfaceInfoLogListVo {

    private List<InterfaceInfoCodeVo> interfaceInfoCodeVos;
    private List<InterfaceInfoCodeVo> interfaceInfoAnaylsisVos;

    @Data
    public static class InterfaceInfoCodeVo{
        private Integer code;
        private Long AccNum;
        private Date lastTime;
    }
}
