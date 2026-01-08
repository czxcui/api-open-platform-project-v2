# -*- coding: utf-8 -*-
import pandas as pd
import numpy as np
from sqlalchemy import create_engine, text
from sklearn.ensemble import IsolationForest
from sklearn.preprocessing import StandardScaler
from sklearn.pipeline import Pipeline
from skl2onnx import convert_sklearn
from skl2onnx.common.data_types import FloatTensorType
from sklearn.impute import SimpleImputer

# === 1. 连接数据库 ===
DB_USER = "root"
DB_PWD  = "123456"
DB_HOST = "192.168.140.128"
DB_PORT = 3306
DB_NAME = "api"

engine = create_engine(
    f"mysql+mysqlconnector://{DB_USER}:{DB_PWD}@{DB_HOST}:{DB_PORT}/{DB_NAME}?charset=utf8mb4",
    pool_pre_ping=True
)

# === 2. 读取最近30天的日志 ===
query = text("""
SELECT id, user_id, interface_info_id, ip, ua, method, ak,
       header_cnt, param_cnt, query_size, body_size, success, latency_ms, created_at
FROM gateway_access_log
WHERE created_at >= NOW() - INTERVAL 30 DAY
""")
df = pd.read_sql(query, engine)

if df.empty:
    raise RuntimeError("⚠️ gateway_access_log 没有数据，请先导入模拟数据！")

# === 3. 特征工程（与 Java ORDER 完全一致） ===
df["method_get"] = (df["method"].str.upper()=="GET").astype(int)
df["method_post"] = (df["method"].str.upper()=="POST").astype(int)
df["header_cnt"] = df["header_cnt"].fillna(0)
df["ua_len"] = df["ua"].fillna("").str.len()
df["query_size"] = df["query_size"].fillna(0)
df["body_size"] = df["body_size"].fillna(0)
df["param_cnt"] = df["param_cnt"].fillna(0)
df["is_ak_present"] = df["ak"].notna().astype(int)
df["has_user"] = df["user_id"].notna().astype(int)
df["user_mod_10"] = df["user_id"].fillna(0).astype(int) % 10
df["path_hash_mod_100"] = df["interface_info_id"].fillna(0).astype(int) % 100
df["ip_hash_mod_1000"] = df["ip"].fillna("").apply(lambda x: hash(x) % 1000)
df["ua_hash_mod_1000"] = df["ua"].fillna("").apply(lambda x: hash(x) % 1000)


# def inject_anomalies(df: pd.DataFrame) -> pd.DataFrame:
#     df = df.copy()
#
#     # 选一个基准时间（尽量靠近现有数据末尾，避免全落在同一分钟）
#     base_minute = df["created_at"].max().floor("T") - pd.Timedelta(minutes=10)
#
#     # 选一个“存在的用户/接口”作为模板（避免 user_id/interface_info_id 全是空）
#     sample = df.dropna(subset=["user_id", "interface_info_id"]).iloc[0]
#     normal_user = int(sample["user_id"])
#     normal_ak = sample.get("ak", "demo-ak")
#     normal_if = int(sample["interface_info_id"])
#
#     rows = []
#
#     # -------------------------
#     # A) Burst 异常：同 user+path 在 1 分钟内爆发（提高 qps_user_path + delta_user_path）
#     # -------------------------
#     burst_minute = base_minute + pd.Timedelta(minutes=1)
#     for i in range(1500):  # 你可以调大：3000/5000
#         rows.append({
#             "created_at": burst_minute + pd.Timedelta(seconds=np.random.randint(0, 60)),
#             "user_id": normal_user,
#             "interface_info_id": normal_if,
#             "ip": "10.10.10.10",
#             "ua": "risk-test-bot/1.0",
#             "method": "POST",
#             "ak": normal_ak,
#             "query_size": 80,
#             "body_size": 120,
#             "header_cnt": 8,
#             "param_cnt": 2,
#             "has_user": 0
#         })
#
#     # 上一分钟只放很少量请求，让 delta 更明显
#     prev_minute = burst_minute - pd.Timedelta(minutes=1)
#     for i in range(20):
#         rows.append({
#             "created_at": prev_minute + pd.Timedelta(seconds=np.random.randint(0, 60)),
#             "user_id": normal_user,
#             "interface_info_id": normal_if,
#             "ip": "10.10.10.10",
#             "ua": "risk-test-bot/1.0",
#             "method": "POST",
#             "ak": normal_ak,
#             "query_size": 60,
#             "body_size": 80,
#             "header_cnt": 8,
#             "param_cnt": 2,
#             "has_user": 0
#         })
#
#     # -------------------------
#     # B) Scan 异常：同 IP 同分钟访问多个接口（模拟扫描）
#     # 这里让“每个接口”也有中等 qps，模型更容易学到异常密度
#     # -------------------------
#     scan_minute = base_minute + pd.Timedelta(minutes=3)
#     scan_if_ids = [normal_if, normal_if + 1, normal_if + 2, normal_if + 3, normal_if + 4]
#     for if_id in scan_if_ids:
#         for i in range(120):  # 每个接口120次，同分钟总量600
#             rows.append({
#                 "created_at": scan_minute + pd.Timedelta(seconds=np.random.randint(0, 60)),
#                 "user_id": normal_user,
#                 "interface_info_id": int(if_id),
#                 "ip": "10.10.10.10",
#                 "ua": "risk-test-bot/1.0",
#                 "method": "GET",
#                 "ak": normal_ak,
#                 "query_size": 120,
#                 "body_size": 0,
#                 "header_cnt": 6,
#                 "param_cnt": 4,
#                 "has_user": 0
#             })
#
#     # -------------------------
#     # C) Fuzz 异常：超大 query/body + UA 异常短（拉高 size/param_cnt/ua_len 异常）
#     # -------------------------
#     fuzz_minute = base_minute + pd.Timedelta(minutes=5)
#     for i in range(300):
#         rows.append({
#             "created_at": fuzz_minute + pd.Timedelta(seconds=np.random.randint(0, 60)),
#             "user_id": normal_user,
#             "interface_info_id": normal_if,
#             "ip": "10.10.10.10",
#             "ua": "a",  # 触发 ua_len 极短
#             "method": "POST",
#             "ak": normal_ak,
#             "query_size": 9000,   # 超大
#             "body_size": 6000,    # 超大
#             "header_cnt": 2,
#             "param_cnt": 40,      # 参数很多
#             "has_user": 0
#         })
#
#     anomaly_df = pd.DataFrame(rows)
#
#     # 拼接回原始df
#     df = pd.concat([df, anomaly_df], ignore_index=True)
#     return df

def inject_anomalies(df: pd.DataFrame, seed: int = 42) -> pd.DataFrame:
    rng = np.random.RandomState(seed)
    df = df.copy()

    # 基准时间：靠近末尾，但每次随机偏移，避免“固定分钟”
    base = df["created_at"].max().floor("T") - pd.Timedelta(minutes=int(rng.randint(8, 20)))

    # 选一个真实 user/interface 作为模板，防止 id 不存在导致特征异常
    base_row = df.dropna(subset=["user_id", "interface_info_id"]).iloc[int(rng.randint(0, 20))]
    user_id = int(base_row["user_id"])
    ak = base_row.get("ak", "demo-ak")
    base_if = int(base_row["interface_info_id"])

    rows = []

    def add_row(minute, iface_id, ip, ua, method, qsize, bsize, hcnt, pcnt, has_user=0, code=200, success=1):
        rows.append({
            "created_at": minute + pd.Timedelta(seconds=int(rng.randint(0, 60))),
            "user_id": user_id,
            "interface_info_id": int(iface_id),
            "ip": ip,
            "ua": ua,
            "method": method,
            "ak": ak,
            "query_size": int(qsize),
            "body_size": int(bsize),
            "header_cnt": int(hcnt),
            "param_cnt": int(pcnt),
            "has_user": int(has_user),
            "code": int(code),
            "success": int(success),
        })

    # ========= A) Burst：上一分钟低、下一分钟高（delta 非常明显） =========
    burst_min = base + pd.Timedelta(minutes=int(rng.randint(1, 4)))
    prev_min = burst_min - pd.Timedelta(minutes=1)

    burst_rps = int(rng.choice([50, 80, 120]))   # 随机强度
    burst_n = burst_rps * 60
    prev_n = int(rng.randint(5, 30))

    for _ in range(prev_n):
        add_row(prev_min, base_if, "10.10.10.10", "risk-test-bot/1.0", "POST",
                qsize=rng.randint(20, 120), bsize=rng.randint(40, 160),
                hcnt=rng.randint(6, 12), pcnt=rng.randint(1, 4))

    for i in range(burst_n):
        # 混入少量 429/403，模拟风控/限流后行为
        if rng.rand() < 0.15:
            code, success = int(rng.choice([403, 429])), 0
        else:
            code, success = 200, 1

        add_row(burst_min, base_if, "10.10.10.10", "risk-test-bot/1.0", "POST",
                qsize=rng.randint(40, 200), bsize=rng.randint(60, 240),
                hcnt=rng.randint(6, 12), pcnt=rng.randint(1, 4),
                code=code, success=success)

    # ========= B) Scan：同 IP 同分钟扫多个接口 =========
    scan_min = base + pd.Timedelta(minutes=int(rng.randint(4, 7)))
    scan_if_count = int(rng.choice([5, 8, 12]))
    scan_if_ids = [base_if + i for i in range(scan_if_count)]

    for iface_id in scan_if_ids:
        per_if = int(rng.randint(30, 120))
        for _ in range(per_if):
            add_row(scan_min, iface_id, "10.10.10.10", "risk-test-bot/1.0", "GET",
                    qsize=rng.randint(60, 260), bsize=0,
                    hcnt=rng.randint(5, 10), pcnt=rng.randint(2, 8),
                    code=int(rng.choice([200, 404, 401])), success=1)

    # ========= C) Fuzz：超大 body/query + UA 极短 =========
    fuzz_min = base + pd.Timedelta(minutes=int(rng.randint(7, 10)))
    fuzz_n = int(rng.randint(200, 600))
    for _ in range(fuzz_n):
        add_row(fuzz_min, base_if, "10.10.10.10", "a", "POST",
                qsize=rng.randint(3000, 12000), bsize=rng.randint(2000, 9000),
                hcnt=rng.randint(1, 4), pcnt=rng.randint(20, 80),
                code=int(rng.choice([400, 413, 422, 200])), success=1)

    anomaly_df = pd.DataFrame(rows)

    # 如果你原始 df 没有 code/success 列，就把它们丢掉，避免报错
    for col in ["code", "success"]:
        if col not in df.columns and col in anomaly_df.columns:
            anomaly_df.drop(columns=[col], inplace=True)

    return pd.concat([df, anomaly_df], ignore_index=True)

df = inject_anomalies(df, seed=42)


# === 4. 时间窗口特征（分钟聚合） ===
# 每个 user+path 在分钟窗口的 QPS
df["minute"] = df["created_at"].dt.floor("T")
qps = (
    df.groupby(["user_id","interface_info_id","minute"])
      .size()
      .reset_index(name="qps_user_path")
)

# 与上分钟比较的 QPS 增量
qps["delta_user_path"] = (
    qps.groupby(["user_id","interface_info_id"])["qps_user_path"]
       .diff().fillna(0)
)

# IP 熵：每个 user 在窗口的 IP 分布熵
def entropy(vals):
    counts = vals.value_counts(normalize=True)
    return -(counts * np.log2(counts+1e-9)).sum()

entropy_ip = (
    df.groupby(["user_id","minute"])["ip"]
      .apply(entropy).reset_index(name="entropy_ip")
)

# merge 回原表
df = df.merge(qps, on=["user_id","interface_info_id","minute"], how="left")
df = df.merge(entropy_ip, on=["user_id","minute"], how="left")

# 缺失补零
df[["qps_user_path","delta_user_path","entropy_ip"]] = df[["qps_user_path","delta_user_path","entropy_ip"]].fillna(0)

# === 5. 确认特征顺序 ===
FEATURES = [
    "method_get","method_post","header_cnt","ua_len","query_size","body_size","param_cnt","is_ak_present",
    "has_user","user_mod_10","path_hash_mod_100",
    "qps_user_path","delta_user_path","entropy_ip","ip_hash_mod_1000","ua_hash_mod_1000"
]

# X = df[FEATURES].astype(float).values
#
# === 6. 训练 IsolationForest ===
# pipe = Pipeline([
#     ("scaler", StandardScaler()),
#     ("iforest", IsolationForest(
#         n_estimators=150,
#         contamination=0.05,
#         random_state=42
#     ))
# ])
# pipe.fit(X)

X = df[FEATURES].apply(pd.to_numeric, errors="coerce").values  # 非数字转 NaN

pipe = Pipeline([
    ("imputer", SimpleImputer(strategy="constant", fill_value=0.0)),  # 把 NaN 填 0
    ("scaler", StandardScaler()),
    ("iforest", IsolationForest(
        n_estimators=150,
        contamination=0.05,
        random_state=42
    ))
])

pipe.fit(X)

# === 7. 导出为 ONNX ===
initial_type = [("input", FloatTensorType([None, len(FEATURES)]))]
onnx_model = convert_sklearn(
    pipe,
    initial_types=initial_type,
    target_opset={"": 13, "ai.onnx.ml": 3}
)

with open("iforest.onnx", "wb") as f:
    f.write(onnx_model.SerializeToString())

print("模型导出成功: iforest.onnx")
print("特征顺序:", FEATURES)
