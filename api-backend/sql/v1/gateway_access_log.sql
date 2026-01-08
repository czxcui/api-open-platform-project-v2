/*
 Navicat Premium Data Transfer

 Source Server         : 主镜像
 Source Server Type    : MySQL
 Source Server Version : 80027
 Source Host           : 192.168.140.128:3306
 Source Schema         : api

 Target Server Type    : MySQL
 Target Server Version : 80027
 File Encoding         : 65001

 Date: 05/01/2026 19:24:53
*/

SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

-- ----------------------------
-- Table structure for gateway_access_log
-- ----------------------------
DROP TABLE IF EXISTS `gateway_access_log`;
CREATE TABLE `gateway_access_log`  (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键ID',
  `request_id` varchar(64) CHARACTER SET utf8 COLLATE utf8_general_ci NOT NULL COMMENT '请求唯一ID（网关生成的UUID/雪花ID）',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '请求到达网关时间',
  `user_id` bigint NULL DEFAULT NULL COMMENT '用户ID（已登录用户时可用）',
  `ak` varchar(64) CHARACTER SET utf8 COLLATE utf8_general_ci NULL DEFAULT NULL COMMENT '访问密钥（Access Key），用于鉴权',
  `interface_info_id` bigint NOT NULL COMMENT '接口定义ID（关联interface_info表）',
  `path` varchar(256) CHARACTER SET utf8 COLLATE utf8_general_ci NOT NULL COMMENT '请求路径（可存原始路径或模板化后的路径）',
  `method` varchar(10) CHARACTER SET utf8 COLLATE utf8_general_ci NOT NULL COMMENT 'HTTP方法（GET/POST/PUT/DELETE...）',
  `ip` varchar(64) CHARACTER SET utf8 COLLATE utf8_general_ci NOT NULL COMMENT '请求来源IP地址',
  `ua` varchar(256) CHARACTER SET utf8 COLLATE utf8_general_ci NULL DEFAULT NULL COMMENT 'User-Agent（客户端标识）',
  `header_cnt` int NULL DEFAULT NULL COMMENT '请求头数量',
  `param_cnt` int NULL DEFAULT NULL COMMENT '请求参数数量（query + form）',
  `query_size` int NULL DEFAULT NULL COMMENT 'URL查询字符串长度',
  `body_size` int NULL DEFAULT NULL COMMENT '请求体大小（字节数）',
  `code` int NULL DEFAULT NULL COMMENT '下游接口返回的状态码（HTTP code 或业务code）',
  `latency_ms` int NULL DEFAULT NULL COMMENT '调用耗时（毫秒）',
  `success` tinyint NULL DEFAULT NULL COMMENT '是否成功：1成功，0失败',
  PRIMARY KEY (`id`) USING BTREE,
  INDEX `idx_time`(`created_at` ASC) USING BTREE,
  INDEX `idx_user_if_time`(`user_id` ASC, `interface_info_id` ASC, `created_at` ASC) USING BTREE,
  INDEX `idx_ip_time`(`ip` ASC, `created_at` ASC) USING BTREE,
  INDEX `idx_path_time`(`path` ASC, `created_at` ASC) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 493559 CHARACTER SET = utf8 COLLATE = utf8_general_ci COMMENT = '网关请求日志（含风控特征）' ROW_FORMAT = DYNAMIC;

SET FOREIGN_KEY_CHECKS = 1;
