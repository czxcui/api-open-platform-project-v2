package com.api.apigateway.risk;

import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import javax.annotation.Resource;
import java.util.Arrays;
import java.util.Locale;


@Service
public class BanService {
    private final RedisTemplate<String, String> redisTemplate;

    // 统计窗口（秒）
    private final int hardWindowSec;
    // 达到多少次 hard 才 ban
    private final int hardThreshold;
    // ban 的 TTL（秒）
    private final int banTtlSec;

    private static final String BAN_PREFIX = "api:risk:ban:ipif:";
    private static final String HIT_PREFIX = "api:risk:hit:hard:ipif:";

    private final DefaultRedisScript<Long> hitAndBanScript;

    /**
     *
     * @param redisTemplate
     * @param hardWindowSec 统计窗口，比如 300 秒（5 分钟）
     * @param hardThreshold 命中次数阈值，比如 3 次
     * @param banTtlSec 封禁时长，比如 600 秒（10 分钟）
     */
    public BanService(RedisTemplate<String, String> redisTemplate,
                      int hardWindowSec, int hardThreshold, int banTtlSec) {
        this.redisTemplate = redisTemplate;
        this.hardWindowSec = hardWindowSec;
        this.hardThreshold = hardThreshold;
        this.banTtlSec = banTtlSec;

        // Lua：INCR 计数；首次命中设置窗口 TTL；达到阈值设置 ban key
        String lua =
                "local hitKey = KEYS[1]\n" +
                "local banKey = KEYS[2]\n" +
                "local windowSec = tonumber(ARGV[1])\n" +
                "local threshold = tonumber(ARGV[2])\n" +
                "local banTtl = tonumber(ARGV[3])\n" +
                "local reason = ARGV[4]\n" +
                "local c = redis.call('INCR', hitKey)\n" +
                "if c == 1 then redis.call('EXPIRE', hitKey, windowSec) end\n" +
                "if c >= threshold then\n" +
                "  redis.call('SET', banKey, reason, 'EX', banTtl)\n" +
                "end\n" +
                "return c\n";

        this.hitAndBanScript = new DefaultRedisScript<>();
        this.hitAndBanScript.setScriptText(lua);
        this.hitAndBanScript.setResultType(Long.class);
    }

    private static String banKey(String ip, Long interfaceId) {
        return BAN_PREFIX + ip + ":" + interfaceId;
    }

    private static String hitKey(String ip, Long interfaceId) {
        return HIT_PREFIX + ip + ":" + interfaceId;
    }

    public boolean isBanned(String ip, Long interfaceId) {
        if (!StringUtils.hasText(ip) || interfaceId == null) return false;
        Boolean exists = redisTemplate.hasKey(banKey(ip, interfaceId));
        return Boolean.TRUE.equals(exists);
    }

    /**
     * 记录一次 hard 命中；达到阈值则自动拉黑（只拉黑 ip+interfaceId）
     * @return 当前窗口内命中次数
     */
    public long recordHardHitAndMaybeBan(String ip, Long interfaceId, String reason) {
        if (!StringUtils.hasText(ip) || interfaceId == null) return 0;
        String r = (reason == null ? "hard" : reason);
        Long cnt = redisTemplate.execute(
                hitAndBanScript,
                Arrays.asList(hitKey(ip, interfaceId), banKey(ip, interfaceId)),
                String.valueOf(hardWindowSec),
                String.valueOf(hardThreshold),
                String.valueOf(banTtlSec),
                r
        );
        return cnt == null ? 0 : cnt;
    }
}
