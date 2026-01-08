package com.cui.project.recommend.model.dto;

import lombok.Data;

@Data
public class RecommendItem {
    private Long interfaceId;
    private double score;
    private String reason; // 与你常用接口相似 / 内容相似 / 热门 / 收藏加权
    private String tag;    // similar / hot / fav
}