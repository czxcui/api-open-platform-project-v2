package com.cui.project.manager;

import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.RedisTemplate;

import javax.annotation.Resource;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;



@SpringBootTest
@Slf4j
class DynamicRateLimiterManagerTest {

    @Resource
    private RedisTemplate<String,Object > redisTemplate;

    @Test
    void updateDynamicRateLimits() {

        String configKey = String.format("api:rate_limit:config:%s", 1);
        Map<String, Object> config = new HashMap<>();
        config.put("replenishRate", 30);
        config.put("burstCapacity", 30 * 2);  // 突发容量为2倍
        redisTemplate.opsForHash().putAll(configKey,config);
    }
}