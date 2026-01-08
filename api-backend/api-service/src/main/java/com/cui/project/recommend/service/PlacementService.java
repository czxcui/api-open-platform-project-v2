package com.cui.project.recommend.service;

import com.cui.project.recommend.model.dto.PlacementItem;

import java.util.List;

public interface PlacementService {
    List<PlacementItem> placementsForUser(Long userId, int eachTopK);
}