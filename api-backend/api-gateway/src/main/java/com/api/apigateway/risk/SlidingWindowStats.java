package com.api.apigateway.risk;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * 滑动窗口计数 & 变化率 & 简单熵近似
 * 运行逻辑：
 * - 在网关内存里维护分钟/5分钟窗口内的 {userId, ak, ip, path} 维度的计数；
 * - 提供 getQps()/getDelta()/getEntropyApprox() 供特征抽取；
 * - 生产上可替换为 Redis（INCR + EXPIRE）或 ClickHouse/TSDB 实时聚合。

 * 与训练脚本对齐的滑窗统计（minute bucket）：
 * - qps_user_path:  userId + interfaceInfoId + minute 的“每分钟计数”
 * - delta_user_path: 当前分钟计数 - 上一分钟计数
 * - entropy_ip: userId + minute 的 IP 分布熵
 */
public class SlidingWindowStats {
    private final int retentionMinutes;

    // user+iface+minute -> count
    private final ConcurrentMap<String, Long> cntUserIfaceMinute = new ConcurrentHashMap<String, Long>();

    // user+minute -> (ip -> count)
    private final ConcurrentMap<String, ConcurrentMap<String, Long>> ipCountsUserMinute =
            new ConcurrentHashMap<String, ConcurrentMap<String, Long>>();

    public SlidingWindowStats() {
        this(15);
    }

    public SlidingWindowStats(int retentionMinutes) {
        this.retentionMinutes = Math.max(5, retentionMinutes);
    }

    private static long bucketMinute(long nowMillis) {
        return nowMillis / 60_000L;
    }

    private static String keyUIM(long userId, long ifaceId, long minute) {
        return "u:" + userId + "|i:" + ifaceId + "|m:" + minute;
    }

    private static String keyUM(long userId, long minute) {
        return "u:" + userId + "|m:" + minute;
    }

    /** 每个请求进来打点一次（建议在风控决策前调用） */
    public void mark(RiskContext c) {
        long userId = (c.userId == null) ? 0L : c.userId;
        long ifaceId = (c.interfaceInfoId == null) ? 0L : c.interfaceInfoId;
        long m = bucketMinute(c.nowMillis);

        // 1) user+iface+minute count
        String uim = keyUIM(userId, ifaceId, m);
        cntUserIfaceMinute.merge(uim, 1L, new java.util.function.BiFunction<Long, Long, Long>() {
            @Override public Long apply(Long a, Long b) {
                long x = (a == null) ? 0L : a;
                long y = (b == null) ? 0L : b;
                return x + y;
            }
        });

        // 2) user+minute ip distribution
        String um = keyUM(userId, m);
        ConcurrentMap<String, Long> ipMap = ipCountsUserMinute.get(um);
        if (ipMap == null) {
            ipMap = new ConcurrentHashMap<String, Long>();
            ConcurrentMap<String, Long> prev = ipCountsUserMinute.putIfAbsent(um, ipMap);
            if (prev != null) ipMap = prev;
        }
        final String ip = (c.ip == null) ? "" : c.ip;
        ipMap.merge(ip, 1L, new java.util.function.BiFunction<Long, Long, Long>() {
            @Override public Long apply(Long a, Long b) {
                long x = (a == null) ? 0L : a;
                long y = (b == null) ? 0L : b;
                return x + y;
            }
        });

        // 3) 清理旧桶
        cleanup(m);
    }

    /** 当前分钟计数（对应训练 qps_user_path） */
    public long getCount1m(long userId, long ifaceId, long nowMillis) {
        long m = bucketMinute(nowMillis);
        return cntUserIfaceMinute.getOrDefault(keyUIM(userId, ifaceId, m), 0L);
    }

    /** 当前分钟-上一分钟（对应训练 delta_user_path） */
    public long getDeltaCount1m(long userId, long ifaceId, long nowMillis) {
        long m = bucketMinute(nowMillis);
        long cur = cntUserIfaceMinute.getOrDefault(keyUIM(userId, ifaceId, m), 0L);
        long prev = cntUserIfaceMinute.getOrDefault(keyUIM(userId, ifaceId, m - 1), 0L);
        return cur - prev;
    }

    /** user+minute 的 IP 熵（对应训练 entropy_ip） */
    public double getEntropyIp(long userId, long nowMillis) {
        long m = bucketMinute(nowMillis);
        ConcurrentMap<String, Long> ipMap = ipCountsUserMinute.get(keyUM(userId, m));
        if (ipMap == null || ipMap.isEmpty()) return 0.0;

        long sum = 0L;
        for (Long v : ipMap.values()) if (v != null) sum += v;
        if (sum <= 0) return 0.0;

        double H = 0.0;
        for (Long v : ipMap.values()) {
            if (v == null || v <= 0) continue;
            double p = v / (double) sum;
            H += -p * (Math.log(p) / Math.log(2));
        }
        return H;
    }

    /** 定时或随 mark 清理旧桶（保留最近 retentionMinutes 分钟） */
    public void cleanup() {
        // 以“当前时刻”做一次清理
        cleanup(bucketMinute(System.currentTimeMillis()));
    }

    private void cleanup(long currentMinuteBucket) {
        long minKeep = currentMinuteBucket - retentionMinutes;

        // 清理 cntUserIfaceMinute
        for (String k : cntUserIfaceMinute.keySet()) {
            long m = parseMinuteFromKey(k);
            if (m < minKeep) cntUserIfaceMinute.remove(k);
        }
        // 清理 ipCountsUserMinute
        for (String k : ipCountsUserMinute.keySet()) {
            long m = parseMinuteFromKey(k);
            if (m < minKeep) ipCountsUserMinute.remove(k);
        }
    }

    private static long parseMinuteFromKey(String k) {
        int idx = k.lastIndexOf("|m:");
        if (idx < 0) return Long.MAX_VALUE;
        try {
            return Long.parseLong(k.substring(idx + 3));
        } catch (Exception e) {
            return Long.MAX_VALUE;
        }
    }
}