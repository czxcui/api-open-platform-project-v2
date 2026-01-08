# -*- coding: utf-8 -*-
"""
train_iforest.py (aligned to gateway_access_log)

训练数据来源：gateway_access_log（MySQL）
表字段（关键）：
created_at, user_id, ak, interface_info_id, path, method, ip, ua,
header_cnt, param_cnt, query_size, body_size, code, latency_ms, success

输出：
- iforest.onnx      : 含 imputer + scaler + isolation forest 的 ONNX 模型
- risk_meta.json    : 特征顺序 + 分位点 + 四档阈值建议（给网关加载）

依赖：
pip install pandas numpy sqlalchemy pymysql scikit-learn skl2onnx onnxruntime
"""

import os
import json
import hashlib
import argparse
from typing import Tuple, List

import numpy as np
import pandas as pd
from sqlalchemy import create_engine, text

from sklearn.ensemble import IsolationForest
from sklearn.pipeline import Pipeline
from sklearn.impute import SimpleImputer
from sklearn.preprocessing import StandardScaler

from skl2onnx import convert_sklearn
from skl2onnx.common.data_types import FloatTensorType


# =========================
# 1) 确定性 hash（跨语言复现）
# =========================
HASH_MOD = 2_147_483_647  # int32 正数范围，做归一化方便

def stable_hash_mod(s: str, mod: int = HASH_MOD) -> int:
    """
    用 MD5 做确定性 hash -> int -> 取模
    Java 侧可完全复现（见下方 Java 片段）
    """
    if s is None:
        return 0
    s = str(s)
    if s == "":
        return 0
    h = hashlib.md5(s.encode("utf-8")).digest()
    v = int.from_bytes(h[:8], byteorder="big", signed=False)  # 前8字节
    return int(v % mod)


# =========================
# 2) 特征工程
# =========================
def compute_entropy(series: pd.Series) -> float:
    vc = series.value_counts(dropna=True)
    if vc.empty:
        return 0.0
    p = vc / vc.sum()
    return float(-(p * np.log2(p)).sum())


def build_features(df_raw: pd.DataFrame) -> Tuple[pd.DataFrame, List[str]]:
    """
    输入 df_raw：来自 gateway_access_log 的查询结果
    输出：带特征列的 df + FEATURES 顺序列表
    """
    df = df_raw.copy()

    # ---- 时间 -> minute bucket
    df["ts"] = pd.to_datetime(df["created_at"], errors="coerce")
    df = df.dropna(subset=["ts"])
    df["minute"] = df["ts"].dt.floor("min")

    # ---- 基础字段清洗
    df["user_id"] = pd.to_numeric(df["user_id"], errors="coerce").fillna(0).astype(np.int64)
    df["interface_info_id"] = pd.to_numeric(df["interface_info_id"], errors="coerce").fillna(0).astype(np.int64)

    df["ak"] = df["ak"].fillna("").astype(str)
    df["ip"] = df["ip"].fillna("").astype(str)
    df["ua"] = df["ua"].fillna("").astype(str)
    df["path"] = df["path"].fillna("").astype(str)

    df["method"] = df["method"].fillna("OTHER").astype(str).str.upper()
    for m in ["GET", "POST", "PUT", "DELETE", "PATCH"]:
        df[f"m_{m}"] = (df["method"] == m).astype(int)
    df["m_OTHER"] = (~df["method"].isin(["GET", "POST", "PUT", "DELETE", "PATCH"])).astype(int)

    # ---- 结构特征（按表字段）
    df["header_cnt"] = pd.to_numeric(df["header_cnt"], errors="coerce").fillna(0).clip(0, 500)
    df["param_cnt"]  = pd.to_numeric(df["param_cnt"],  errors="coerce").fillna(0).clip(0, 5000)
    df["query_size"] = pd.to_numeric(df["query_size"], errors="coerce").fillna(0).clip(0, 1_000_000)
    df["body_size"]  = pd.to_numeric(df["body_size"],  errors="coerce").fillna(0).clip(0, 10_000_000)

    df["ua_len"] = df["ua"].str.len().clip(0, 5000).astype(int)

    df["has_access_key"] = (df["ak"] != "").astype(int)
    df["has_user"] = (df["user_id"] != 0).astype(int)

    # ---- 响应信号
    df["latency_ms"] = pd.to_numeric(df["latency_ms"], errors="coerce").fillna(0).clip(0, 60_000)
    df["success"] = pd.to_numeric(df["success"], errors="coerce").fillna(1).clip(0, 1).astype(int)

    df["code"] = pd.to_numeric(df["code"], errors="coerce").fillna(200).clip(0, 999).astype(int)
    df["is_4xx"] = ((df["code"] >= 400) & (df["code"] < 500)).astype(int)
    df["is_5xx"] = ((df["code"] >= 500) & (df["code"] < 600)).astype(int)

    # ---- 稳定 hash（归一化到 0~1）
    df["ip_hash_norm"] = df["ip"].apply(lambda x: stable_hash_mod(x) / float(HASH_MOD))
    df["ua_hash_norm"] = df["ua"].apply(lambda x: stable_hash_mod(x) / float(HASH_MOD))

    # ---- 行为特征：每分钟计数（user + interface + minute）
    g_key = ["user_id", "interface_info_id", "minute"]
    qps = df.groupby(g_key, dropna=False).size().rename("qps_user_path").reset_index()
    df = df.merge(qps, on=g_key, how="left")
    df["qps_user_path"] = df["qps_user_path"].fillna(0).astype(float)

    # ---- 行为特征：上一分钟差分（cur - prev）
    qps_sorted = qps.sort_values(["user_id", "interface_info_id", "minute"]).copy()
    qps_sorted["qps_prev"] = (
        qps_sorted.groupby(["user_id", "interface_info_id"])["qps_user_path"]
        .shift(1).fillna(0)
    )
    qps_sorted["delta_user_path"] = (qps_sorted["qps_user_path"] - qps_sorted["qps_prev"]).astype(float)
    df = df.merge(
        qps_sorted[["user_id", "interface_info_id", "minute", "delta_user_path"]],
        on=g_key,
        how="left",
    )
    df["delta_user_path"] = df["delta_user_path"].fillna(0.0)

    # ---- 分布特征：IP 熵（按 user + minute 的 IP 分布）
    ent = (
        df.groupby(["user_id", "minute"], dropna=False)["ip"]
        .apply(compute_entropy)
        .rename("entropy_ip")
        .reset_index()
    )
    df = df.merge(ent, on=["user_id", "minute"], how="left")
    df["entropy_ip"] = df["entropy_ip"].fillna(0.0)

    FEATURES = [
        # method one-hot
        "m_GET", "m_POST", "m_PUT", "m_DELETE", "m_PATCH", "m_OTHER",
        # structure
        "header_cnt", "param_cnt", "query_size", "body_size", "ua_len",
        "has_access_key", "has_user",
        # behavior
        "qps_user_path", "delta_user_path", "entropy_ip",
        # response
        "latency_ms", "success", "is_4xx", "is_5xx",
        # stable hash
        "ip_hash_norm", "ua_hash_norm",
    ]

    return df, FEATURES


# =========================
# 3) 训练 + 导出
# =========================
def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--days", type=int, default=30, help="训练数据回溯天数")
    parser.add_argument("--limit", type=int, default=200000, help="最多读取多少行")
    parser.add_argument("--export_onnx", default="iforest.onnx")
    parser.add_argument("--export_meta", default="risk_meta.json")
    args = parser.parse_args()

    # DB 参数建议用环境变量（论文里也更规范）
    db_user = os.getenv("DB_USER", "root")
    db_pwd  = os.getenv("DB_PWD", "123456")
    db_host = os.getenv("DB_HOST", "192.168.140.128")
    db_port = int(os.getenv("DB_PORT", "3306"))
    db_name = os.getenv("DB_NAME", "api")

    engine = create_engine(
        f"mysql+pymysql://{db_user}:{db_pwd}@{db_host}:{db_port}/{db_name}?charset=utf8mb4"
    )

    sql = text(f"""
        SELECT
            created_at,
            user_id,
            ak,
            interface_info_id,
            path,
            method,
            ip,
            ua,
            header_cnt,
            param_cnt,
            query_size,
            body_size,
            code,
            latency_ms,
            success
        FROM gateway_access_log
        WHERE created_at >= DATE_SUB(NOW(), INTERVAL {int(args.days)} DAY)
        LIMIT {int(args.limit)}
    """)

    df_raw = pd.read_sql(sql, con=engine)
    if df_raw.empty:
        raise RuntimeError("SQL 查询结果为空：请检查 DB_NAME/表名/时间范围/limit。")

    df_feat, FEATURES = build_features(df_raw)
    X = df_feat[FEATURES].astype(np.float32).to_numpy()

    # 无监督模型：建议 contamination='auto'，阈值用分位点标定
    pipe = Pipeline(steps=[
        ("imputer", SimpleImputer(strategy="median")),
        ("scaler", StandardScaler()),
        ("model", IsolationForest(
            n_estimators=300,
            max_samples="auto",
            contamination="auto",
            random_state=42,
            n_jobs=-1
        ))
    ])
    pipe.fit(X)

    # ---- 分位点标定（decision_function 越小越异常）
    X_imp = pipe.named_steps["imputer"].transform(X)
    X_scl = pipe.named_steps["scaler"].transform(X_imp)
    scores = pipe.named_steps["model"].decision_function(X_scl)  # 越大越正常

    # 你可以用这些分位点来控制误报率：比如 p01/p05/p10...
    quantiles = {
        "p01": float(np.quantile(scores, 0.01)),
        "p05": float(np.quantile(scores, 0.05)),
        "p10": float(np.quantile(scores, 0.10)),
        "p20": float(np.quantile(scores, 0.20)),
        "p50": float(np.quantile(scores, 0.50)),
    }

    # 四档阈值建议（越小越危险）
    tiers = {
        "allow":  quantiles["p20"],  # >= p20：基本正常
        "review": quantiles["p10"],  # [p10, p20)：建议二次校验/验证码
        "limit":  quantiles["p05"],  # [p05, p10)：建议限流/降级
        "deny":   quantiles["p01"],  # < p01：建议拒绝/封禁（配合规则）
    }

    meta = {
        "schema": "gateway_access_log",
        "features": FEATURES,
        "decision_function_note": "IsolationForest decision_function: larger = more normal, smaller = more anomalous",
        "score_quantiles": quantiles,
        "tiers": tiers,
        "hash": {
            "type": "md5_first8bytes_mod",
            "mod": HASH_MOD,
            "normalized": True
        }
    }

    with open(args.export_meta, "w", encoding="utf-8") as f:
        json.dump(meta, f, ensure_ascii=False, indent=2)

    # ---- 导出 ONNX（包含 imputer+scaler+iforest）
    initial_type = [("input", FloatTensorType([None, len(FEATURES)]))]
    onnx_model = convert_sklearn(
        pipe,
        initial_types=initial_type,
        target_opset={"": 13, "ai.onnx.ml": 3},
    )
    with open(args.export_onnx, "wb") as f:
        f.write(onnx_model.SerializeToString())

    print(f"[OK] rows={len(df_feat)}  features={len(FEATURES)}")
    print(f"[OK] export onnx -> {args.export_onnx}")
    print(f"[OK] export meta -> {args.export_meta}")
    print("[OK] feature order:")
    for i, name in enumerate(FEATURES):
        print(f"  {i:02d}. {name}")


if __name__ == "__main__":
    main()


# =========================
# Java 侧 MD5 hash 复现（放到网关工具类里）
# =========================
# long stableHashMod(String s, long mod){
#   if(s==null||s.isEmpty()) return 0L;
#   MessageDigest md = MessageDigest.getInstance("MD5");
#   byte[] dig = md.digest(s.getBytes(StandardCharsets.UTF_8));
#   long v=0;
#   for(int i=0;i<8;i++) v = (v<<8) | (dig[i] & 0xFFL);
#   return v % mod;
# }