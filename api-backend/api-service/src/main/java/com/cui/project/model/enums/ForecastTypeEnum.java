package com.cui.project.model.enums;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 模型类型
 *
 * @author cui
 */
public enum ForecastTypeEnum {

    PROPHET("prophet"),
    LSTM("lstm" ),
    ARIMA("arima" ),
    ENSEMBLE("ensemble" );

    private final String text;

    ForecastTypeEnum(String text) {
        this.text = text;

    }




    public String getText() {
        return text;
    }
}
