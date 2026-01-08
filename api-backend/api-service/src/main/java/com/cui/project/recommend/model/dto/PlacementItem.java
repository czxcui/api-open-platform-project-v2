package com.cui.project.recommend.model.dto;

import lombok.Data;

@Data
public class PlacementItem {
    private String slot;     // trend / surge / new / for_you
    private Long interfaceId;
    private String subtitle; // 展示文案
    private double score;    // 排序分
}