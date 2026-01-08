package com.cui.project.service.impl.data;

import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.RedisTemplate;

import javax.annotation.Resource;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Slf4j
class TrafficMetricsAggregationServiceTest {

    @Resource
    private RedisTemplate<String,Object> redisTemplate;
    @Test
    void aggregateMinuteMetrics() {
    }

    @Test
    void aggregateHourlyMetrics() {
        Object o = redisTemplate.opsForValue().get("api:traffic:hours:1:2025-11-06T11:00");
        log.info("aggregateHourlyMetrics {}",o);
    }
}