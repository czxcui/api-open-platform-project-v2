package com.api.apigateway.risk;

/**
 * 模型打分接口（Isolation Forest / One-Class SVM）
 * 运行逻辑：输入特征向量，输出异常分数（0~1，越大越异常）。
 *
 * 模型打分接口
 * score() 推荐返回 raw decision_function（可为负数）
 * 由 RiskService 按 risk_meta.json.tiers 映射为 0~1 风险分再融合。
 */
public interface ModelScorer {
    /** @param fv 特征向量
     *  @return 风险分（0~1） */
    double score(FeatureVector fv);
}