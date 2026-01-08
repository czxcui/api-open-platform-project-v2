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

 Date: 05/01/2026 19:25:05
*/

SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

-- ----------------------------
-- Table structure for interface_info
-- ----------------------------
DROP TABLE IF EXISTS `interface_info`;
CREATE TABLE `interface_info`  (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键',
  `name` varchar(256) CHARACTER SET utf8 COLLATE utf8_general_ci NOT NULL COMMENT '名称',
  `description` varchar(256) CHARACTER SET utf8 COLLATE utf8_general_ci NULL DEFAULT NULL COMMENT '描述',
  `host` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci NULL DEFAULT NULL,
  `url` varchar(512) CHARACTER SET utf8 COLLATE utf8_general_ci NOT NULL COMMENT '接口地址',
  `requestHeader` text CHARACTER SET utf8 COLLATE utf8_general_ci NULL COMMENT '请求头',
  `responseHeader` text CHARACTER SET utf8 COLLATE utf8_general_ci NULL COMMENT '响应头',
  `requestParams` varchar(512) CHARACTER SET utf8 COLLATE utf8_general_ci NULL DEFAULT NULL,
  `result` varchar(512) CHARACTER SET utf8 COLLATE utf8_general_ci NULL DEFAULT NULL,
  `resultType` varchar(32) CHARACTER SET utf8 COLLATE utf8_general_ci NULL DEFAULT NULL,
  `imageUrl` varchar(512) CHARACTER SET utf8 COLLATE utf8_general_ci NULL DEFAULT NULL,
  `status` int NOT NULL DEFAULT 0 COMMENT '接口状态（0-关闭，1-开启）',
  `method` varchar(256) CHARACTER SET utf8 COLLATE utf8_general_ci NOT NULL COMMENT '请求类型',
  `userId` bigint NOT NULL COMMENT '创建人',
  `createTime` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updateTime` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `isDelete` tinyint NOT NULL DEFAULT 0 COMMENT '是否删除(0-未删, 1-已删)',
  `free` tinyint NOT NULL DEFAULT 0 COMMENT '是否免费(0-免费，1-付费)',
  PRIMARY KEY (`id`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 32023 CHARACTER SET = utf8 COLLATE = utf8_general_ci COMMENT = '接口信息' ROW_FORMAT = DYNAMIC;

-- ----------------------------
-- Records of interface_info
-- ----------------------------
INSERT INTO `interface_info` VALUES (1, 'get获取用户名', '哇！金色传说！你抽到了金色传说文章 哇！金色传说！你抽到了金色传说文章 哇！金色传说！你抽到了金色传说文章 哇！金色传说！你抽到了金色传说文章', 'http://192.168.31.187:8090', '/api/name/user', '{\n  \"content-type\": \"application/json\"\n}', '{\n  \"content-type\": \"application/json\"\n}', '{ \"username\": \"123\"}', '{ \"name\": \"123\"}', 'JSON', 'https://img.88icon.com/download/jpg/20200917/b356eecbd7466587f2e405572bab885c_512_512.jpg', 1, 'POST', 1, '2024-09-26 11:51:15', '2025-11-11 09:29:06', 0, 0);
INSERT INTO `interface_info` VALUES (26, 'http://localhost:8100/api/name/user', '哇！金色传说！你抽到了金色传说文章 哇！金色传说！1', 'http://192.168.140.1:8091', '/api/name/user', '{ \"content-type\": \"application/json\" }', '{ \"content-type\": \"application/json\" }', '{ \"username\": \"123\"}', NULL, NULL, 'https://img.88icon.com/download/jpg/20200917/b356eecbd7466587f2e405572bab885c_512_512.jpg!bg', 1, 'POST', 2, '2024-10-12 03:01:06', '2025-11-11 05:43:22', 0, 0);
INSERT INTO `interface_info` VALUES (27, 'post获取用户名', '哇！金色传说！你抽到了金色传说文章 哇！金色传说！你抽到了金色传说文章 哇！金色传说！你抽到了金色传说文章 哇！金色传说！你抽到了金色传说文章', 'http://localhost:8100', '/api/name', '{ \"content-type\": \"application/json\" }', '{ \"content-type\": \"application/json\" }', '{ \"name\": \"1\" }', '{ \"name\": \"123\" }', 'JSON', 'https://img.88icon.com/download/jpg/20200917/b356eecbd7466587f2e405572bab885c_512_512.jpg!bg', 1, 'POST', 1, '2024-10-12 03:01:06', '2025-11-11 10:22:00', 0, 1);
INSERT INTO `interface_info` VALUES (28, ' post获取用户名', '哇！金色传说！你抽到了金色传说文章 哇！金色传说！你抽到了金色传说文章 哇！金色传说！你抽到了金色传说文章 哇！金色传说！你抽到了金色传说文章', 'http://localhost:8090', '/api/name', '{ \"content-type\": \"application/json\" }', '{ \"content-type\": \"application/json\" }', '{ \"name\": \"123\" }', '{ \"name\": \"123\" }', 'JSON', 'https://img.88icon.com/download/jpg/20200917/b356eecbd7466587f2e405572bab885c_512_512.jpg!bg', 1, 'GET', 1, '2024-10-12 03:04:32', '2025-11-08 05:45:56', 0, 0);
INSERT INTO `interface_info` VALUES (29, 'getUsernameByPost8091', '哇！金色传说！你抽到了金色传说文章 哇！金色传说！你抽到了金色传说文章 哇！金色传说！你抽到了金色传说文章 哇！金色传说！你抽到了金色传说文章', 'http://localhost:8091', '/api/name/user', '{ \"content-type\": \"application/json\" }', '{ \"content-type\": \"application/json\" }', '{ \"username\": \"\" }', NULL, NULL, 'https://img.88icon.com/download/jpg/20200917/b356eecbd7466587f2e405572bab885c_512_512.jpg!bg', 1, 'POST', 1, '2024-10-13 00:12:47', '2025-11-11 10:20:47', 0, 0);
INSERT INTO `interface_info` VALUES (32001, '天气查询', '获取指定城市的实时天气信息.', 'http://localhost:8090', '/api/name', '{ \"content-type\": \"application/json\" }', '{ \"content-type\": \"application/json\" }', '{ \"name\": \"123\" }', '{ \"name\": \"123\" }', 'JSON', 'https://img.88icon.com/download/jpg/20200917/b356eecbd7466587f2e405572bab885c_512_512.jpg!bg', 1, 'GET', 2, '2025-08-30 12:09:17', '2025-11-08 05:45:56', 0, 0);
INSERT INTO `interface_info` VALUES (32002, '空气质量', '获取指定城市的空气质量指数', 'http://localhost:8090', '/api/name', '{ \"content-type\": \"application/json\" }', '{ \"content-type\": \"application/json\" }', '{ \"name\": \"123\" }', '{ \"name\": \"123\" }', 'JSON', 'https://img.88icon.com/download/jpg/20200917/b356eecbd7466587f2e405572bab885c_512_512.jpg!bg', 1, 'GET', 2, '2025-08-31 12:09:17', '2025-11-08 05:45:56', 0, 0);
INSERT INTO `interface_info` VALUES (32003, '地理编码', '地址转经纬度', 'http://localhost:8090', '/api/name', '{ \"content-type\": \"application/json\" }', '{ \"content-type\": \"application/json\" }', '{ \"name\": \"123\" }', '{ \"name\": \"123\" }', 'JSON', 'https://img.88icon.com/download/jpg/20200917/b356eecbd7466587f2e405572bab885c_512_512.jpg!bg', 1, 'GET', 2, '2025-09-02 12:09:17', '2025-11-08 05:45:56', 0, 0);
INSERT INTO `interface_info` VALUES (32004, '逆地理编码', '经纬度转地址', 'http://localhost:8090', '/api/name', '{ \"content-type\": \"application/json\" }', '{ \"content-type\": \"application/json\" }', '{ \"name\": \"123\" }', '{ \"name\": \"123\" }', 'JSON', 'https://img.88icon.com/download/jpg/20200917/b356eecbd7466587f2e405572bab885c_512_512.jpg!bg', 1, 'GET', 2, '2025-09-03 12:09:17', '2025-11-08 05:45:56', 0, 0);
INSERT INTO `interface_info` VALUES (32005, '汇率查询', '查询货币对汇率信息', 'http://localhost:8090', '/api/name', '{ \"content-type\": \"application/json\" }', '{ \"content-type\": \"application/json\" }', '{ \"name\": \"123\" }', '{ \"name\": \"123\" }', 'JSON', 'https://img.88icon.com/download/jpg/20200917/b356eecbd7466587f2e405572bab885c_512_512.jpg!bg', 1, 'GET', 2, '2025-08-20 12:09:17', '2025-11-08 05:45:56', 0, 0);
INSERT INTO `interface_info` VALUES (32006, '股票报价', '获取股票行情信息', 'http://localhost:8090', '/api/name', '{ \"content-type\": \"application/json\" }', '{ \"content-type\": \"application/json\" }', '{ \"name\": \"123\" }', '{ \"name\": \"123\" }', 'JSON', 'https://img.88icon.com/download/jpg/20200917/b356eecbd7466587f2e405572bab885c_512_512.jpg!bg', 1, 'GET', 2, '2025-08-22 12:09:17', '2025-11-08 05:45:56', 0, 0);
INSERT INTO `interface_info` VALUES (32007, '文本情感分析', '分析文本情感极性', 'http://localhost:8090', '/api/name', '{ \"content-type\": \"application/json\" }', '{ \"content-type\": \"application/json\" }', '{ \"name\": \"123\" }', '{ \"name\": \"123\" }', 'JSON', 'https://img.88icon.com/download/jpg/20200917/b356eecbd7466587f2e405572bab885c_512_512.jpg!bg', 1, 'GET', 2, '2025-08-25 12:09:17', '2025-11-08 05:45:56', 0, 0);
INSERT INTO `interface_info` VALUES (32008, '文本关键词提取', '抽取文本关键词', 'http://localhost:8090', '/api/name', '{ \"content-type\": \"application/json\" }', '{ \"content-type\": \"application/json\" }', '{ \"name\": \"123\" }', '{ \"name\": \"123\" }', 'JSON', 'https://img.88icon.com/download/jpg/20200917/b356eecbd7466587f2e405572bab885c_512_512.jpg!bg', 1, 'GET', 2, '2025-08-27 12:09:17', '2025-11-08 05:45:56', 0, 0);
INSERT INTO `interface_info` VALUES (32009, '图片标签识别', '识别图片场景和物体', 'http://localhost:8090', '/api/name', '{ \"content-type\": \"application/json\" }', '{ \"content-type\": \"application/json\" }', '{ \"name\": \"123\" }', '{ \"name\": \"123\" }', 'JSON', 'https://img.88icon.com/download/jpg/20200917/b356eecbd7466587f2e405572bab885c_512_512.jpg!bg', 1, 'GET', 2, '2025-08-28 12:09:17', '2025-11-08 05:45:56', 0, 0);
INSERT INTO `interface_info` VALUES (32010, '人脸检测', '检测图片中的人脸位置', 'http://localhost:8090', '/api/name', '{ \"content-type\": \"application/json\" }', '{ \"content-type\": \"application/json\" }', '{ \"name\": \"123\" }', '{ \"name\": \"123\" }', 'JSON', 'https://img.88icon.com/download/jpg/20200917/b356eecbd7466587f2e405572bab885c_512_512.jpg!bg', 1, 'GET', 2, '2025-08-29 12:09:17', '2025-11-08 05:45:56', 0, 0);
INSERT INTO `interface_info` VALUES (32011, '新闻热榜', '获取实时新闻热榜数据', 'http://localhost:8090', '/api/name', '{ \"content-type\": \"application/json\" }', '{ \"content-type\": \"application/json\" }', '{ \"name\": \"123\" }', '{ \"name\": \"123\" }', 'JSON', 'https://img.88icon.com/download/jpg/20200917/b356eecbd7466587f2e405572bab885c_512_512.jpg!bg', 1, 'GET', 2, '2025-09-06 12:09:17', '2025-11-08 05:45:56', 0, 0);
INSERT INTO `interface_info` VALUES (32012, '新闻分类', '新闻文本分类', 'http://localhost:8090', '/api/name', '{ \"content-type\": \"application/json\" }', '{ \"content-type\": \"application/json\" }', '{ \"name\": \"123\" }', '{ \"name\": \"123\" }', 'JSON', 'https://img.88icon.com/download/jpg/20200917/b356eecbd7466587f2e405572bab885c_512_512.jpg!bg', 1, 'GET', 2, '2025-09-07 12:09:17', '2025-11-08 05:45:56', 0, 0);
INSERT INTO `interface_info` VALUES (32013, '物流轨迹查询', '查询物流单号轨', 'http://localhost:8090', '/api/name', '{ \"content-type\": \"application/json\" }', '{ \"content-type\": \"application/json\" }', '{ \"name\": \"123\" }', '{ \"name\": \"123\" }', 'JSON', 'https://img.88icon.com/download/jpg/20200917/b356eecbd7466587f2e405572bab885c_512_512.jpg!bg', 1, 'GET', 2, '2025-08-26 12:09:17', '2025-11-08 05:45:56', 0, 0);
INSERT INTO `interface_info` VALUES (32014, '物流公司识别', '根据单号识别快递公司', 'http://localhost:8090', '/api/name', '{ \"content-type\": \"application/json\" }', '{ \"content-type\": \"application/json\" }', '{ \"name\": \"123\" }', '{ \"name\": \"123\" }', 'JSON', 'https://img.88icon.com/download/jpg/20200917/b356eecbd7466587f2e405572bab885c_512_512.jpg!bg', 1, 'GET', 2, '2025-08-28 12:09:17', '2025-11-08 05:45:56', 0, 0);
INSERT INTO `interface_info` VALUES (32015, '支付下单', '创建支付订单', 'http://localhost:8090', '/api/name', '{ \"content-type\": \"application/json\" }', '{ \"content-type\": \"application/json\" }', '{ \"name\": \"123\" }', '{ \"name\": \"123\" }', 'JSON', 'https://img.88icon.com/download/jpg/20200917/b356eecbd7466587f2e405572bab885c_512_512.jpg!bg', 1, 'GET', 2, '2025-08-31 12:09:17', '2025-11-08 05:45:56', 0, 0);
INSERT INTO `interface_info` VALUES (32016, '支付状态查询', '查询订单支付状态', 'http://localhost:8090', '/api/name', '{ \"content-type\": \"application/json\" }', '{ \"content-type\": \"application/json\" }', '{ \"name\": \"123\" }', '{ \"name\": \"123\" }', 'JSON', 'https://img.88icon.com/download/jpg/20200917/b356eecbd7466587f2e405572bab885c_512_512.jpg!bg', 1, 'GET', 2, '2025-09-01 12:09:17', '2025-11-08 05:45:56', 0, 0);
INSERT INTO `interface_info` VALUES (32017, '广告点击统计', '记录广告点击行为', 'http://localhost:8090', '/api/name', '{ \"content-type\": \"application/json\" }', '{ \"content-type\": \"application/json\" }', '{ \"name\": \"123\" }', '{ \"name\": \"123\" }', 'JSON', 'https://img.88icon.com/download/jpg/20200917/b356eecbd7466587f2e405572bab885c_512_512.jpg!bg', 1, 'GET', 2, '2025-08-15 12:09:17', '2025-11-08 05:45:56', 0, 0);
INSERT INTO `interface_info` VALUES (32018, '广告曝光统计', '记录广告曝光数据', 'http://localhost:8090', '/api/name', '{ \"content-type\": \"application/json\" }', '{ \"content-type\": \"application/json\" }', '{ \"name\": \"123\" }', '{ \"name\": \"123\" }', 'JSON', 'https://img.88icon.com/download/jpg/20200917/b356eecbd7466587f2e405572bab885c_512_512.jpg!bg', 1, 'GET', 2, '2025-08-17 12:09:17', '2025-11-08 05:45:56', 0, 0);
INSERT INTO `interface_info` VALUES (32019, '行政区划查询', '获取行政区划信息', 'http://localhost:8090', '/api/name', '{ \"content-type\": \"application/json\" }', '{ \"content-type\": \"application/json\" }', '{ \"name\": \"123\" }', '{ \"name\": \"123\" }', 'JSON', 'https://img.88icon.com/download/jpg/20200917/b356eecbd7466587f2e405572bab885c_512_512.jpg!bg', 1, 'GET', 2, '2025-08-21 12:09:17', '2025-11-08 05:45:56', 0, 0);
INSERT INTO `interface_info` VALUES (32020, '邮编查询', '根据地址查询邮政编码', 'http://localhost:8090', '/api/name', '{ \"content-type\": \"application/json\" }', '{ \"content-type\": \"application/json\" }', '{ \"name\": \"123\" }', '{ \"name\": \"123\" }', 'JSON', 'https://img.88icon.com/download/jpg/20200917/b356eecbd7466587f2e405572bab885c_512_512.jpg!bg', 1, 'GET', 2, '2025-08-22 12:09:17', '2025-11-08 05:45:56', 0, 0);
INSERT INTO `interface_info` VALUES (32021, 'test1', '这是一个测试接口', 'http://192.168.31.187:8090', '/api/name', '{ \"content-type\": \"application/json\" }', '{ \"content-type\": \"application/json\" }', '{ \"name\": \"测试\" }', '{ \"name\": \"测试\" }', NULL, NULL, 0, 'POST', 1, '2026-01-04 07:19:27', '2026-01-05 07:15:37', 1, 0);
INSERT INTO `interface_info` VALUES (32022, '测试接口', '这是一个测试接口', 'http://192.168.31.187:8090', '/api/name/user', '{ \"content-type\": \"application/json\" }', '{ \"content-type\": \"application/json\" }', '{ \"username\": \"测试\" }', '{ \"\": \"\" }', NULL, NULL, 1, 'POST', 1, '2026-01-04 07:58:44', '2026-01-05 07:54:27', 0, 0);

SET FOREIGN_KEY_CHECKS = 1;
