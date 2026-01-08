package com.api.apigateway.risk;


import ai.onnxruntime.*;
import lombok.extern.slf4j.Slf4j;

import java.io.*;
import java.nio.FloatBuffer;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * ONNX 推理（IsolationForest / OneClassSVM）— JDK8 兼容版
 * 运行逻辑：
 * 1) 构造函数加载 .onnx（支持文件路径或 classpath: 前缀）
 * 2) warmup() 预热一次，避免首个请求抖动
 * 3) score(fv) 构造 [1, N] 输入 → session.run → 解析第一个或指定输出 → 归一化到 [0,1]
 *
 * 注意：
 * - ORDER 必须与你训练脚本一致；
 * - 若模型输出为 decision_function（OCSVM 常见），可按需翻转/压缩到 [0,1]。
 *
 * -v2
 * ONNX 推理（IsolationForest / OneClassSVM）
 *
 * 约定：
 * - flipDecision=false：返回 raw decision_function（可为负数），用于 risk_meta.json 的 tiers 判定
 * - flipDecision=true ：返回 0~1 风险分（sigmoid(-raw)），适合 OCSVM/自定义概率输出
 */
@Slf4j
public class OnnxIsolationScorer implements ModelScorer, AutoCloseable {

    private final OrtEnvironment env;
    private final OrtSession session;
    private final String[] ORDER;
    private final String outputName;     // null = first output
    private final boolean flipDecision;

    public OnnxIsolationScorer(String modelPathOrClasspath,
                               String[] featureOrder,
                               String explicitOutputName,
                               boolean flipDecisionFunction) {
        try {
            this.ORDER = featureOrder.clone();
            this.outputName = explicitOutputName;
            this.flipDecision = flipDecisionFunction;

            this.env = OrtEnvironment.getEnvironment();
            byte[] modelBytes = loadBytes(modelPathOrClasspath);

            OrtSession.SessionOptions opts = new OrtSession.SessionOptions();
            this.session = env.createSession(modelBytes, opts);
            warmup();
        } catch (Exception e) {
            throw new RuntimeException("Init OnnxIsolationScorer failed: " + e.getMessage(), e);
        }
    }

    private static byte[] loadBytes(String pathOrCp) throws Exception {
        InputStream in;
        if (pathOrCp.startsWith("classpath:")) {
            String cp = pathOrCp.substring("classpath:".length());
            if (!cp.startsWith("/")) cp = "/" + cp;
            in = OnnxIsolationScorer.class.getResourceAsStream(cp);
            if (in == null) throw new IllegalArgumentException("Classpath resource not found: " + cp);
        } else {
            in = new FileInputStream(new File(pathOrCp));
        }
        ByteArrayOutputStream bos = new ByteArrayOutputStream(8192);
        try {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) != -1) bos.write(buf, 0, n);
            return bos.toByteArray();
        } finally {
            try { in.close(); } catch (IOException ignore) {}
            try { bos.close(); } catch (IOException ignore) {}
        }
    }

    private void warmup() throws Exception {
        float[] zeros = new float[ORDER.length];
        OnnxTensor t = OnnxTensor.createTensor(env, FloatBuffer.wrap(zeros), new long[]{1, ORDER.length});
        try {
            Map<String, OnnxTensorLike> input = new HashMap<String, OnnxTensorLike>(1);
            String inName = session.getInputNames().iterator().next();
            input.put(inName, t);
            OrtSession.Result r = null;
            try {
                r = session.run(input);
            } finally {
                if (r != null) r.close();
            }
        } finally {
            t.close();
        }
    }

    @Override
    public double score(FeatureVector fv) {
        try {
            double[] arr = fv.toArray(ORDER);
            float[] x = new float[arr.length];
            for (int i = 0; i < arr.length; i++) x[i] = (float) arr[i];

            OnnxTensor t = OnnxTensor.createTensor(env, FloatBuffer.wrap(x), new long[]{1, x.length});
            try {
                Map<String, OnnxTensorLike> input = new HashMap<String, OnnxTensorLike>(1);
                String inName = session.getInputNames().iterator().next();
                input.put(inName, t);

//                for (String name : session.getOutputNames()) {
//                    NodeInfo ni = session.getOutputInfo().get(name);
//                    log.info("[ONNX] output name=" + name + ", info=" + ni.getInfo());
//                }
//                for (String name : session.getInputNames()) {
//                    NodeInfo ni = session.getInputInfo().get(name);
//                    log.info("[ONNX] input name=" + name + ", info=" + ni.getInfo());
//                }

                OrtSession.Result r = null;
                try {
                    r = session.run(input);

                    OnnxValue v = null;
                    if (this.outputName != null) {
                        Optional<OnnxValue> opt = r.get(this.outputName);
                        if (opt != null && opt.isPresent()) v = opt.get();
                    }
                    if (v == null) v = r.get(0);

                    double raw = 0.0;
                    if (v instanceof OnnxTensor) {
                        Object val = ((OnnxTensor) v).getValue();
                        if (val instanceof float[][]) raw = ((float[][]) val)[0][0];
                        else if (val instanceof float[]) raw = ((float[]) val)[0];
                        else if (val instanceof double[][]) raw = ((double[][]) val)[0][0];
                        else if (val instanceof double[]) raw = ((double[]) val)[0];
                    }

                    if (!flipDecision) {
                        // IsolationForest：返回 raw decision_function（用于 tiers）
                        return raw;
                    }

                    // flipDecision=true：输出 0~1 风险分（越大越危险）
                    double s = 1.0 / (1.0 + Math.exp(raw)); // sigmoid(-raw)
                    return clamp01(s);

                } finally {
                    if (r != null) r.close();
                }
            } finally {
                t.close();
            }
        } catch (Exception e) {
            log.error("ONNX推理失败，fv={}", fv.values, e);
            // 保守：返回“正常”（raw 高一些更正常），这里给一个偏正常的 raw
            return 0.5;
        }
    }

    private static double clamp01(double v) {
        return Math.max(0.0, Math.min(1.0, v));
    }

    @Override
    public void close() throws Exception {
        if (session != null) session.close();
        if (env != null) env.close();
    }
}
