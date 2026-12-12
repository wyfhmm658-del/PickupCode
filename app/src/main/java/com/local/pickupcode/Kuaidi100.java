package com.local.pickupcode;

import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 快递100 免费网页接口查询物流轨迹。
 * 流程：① 自动识别快递公司 → ② 查询轨迹；识别失败或查无结果时自动遍历主流公司。
 *
 * 重要：快递100 对"查不到"的单号会返回 status=200、state=3、轨迹仅一条"查无结果"。
 * state=3 不能直接当作"已签收"，必须结合轨迹文字判断，否则会把查无结果误显示成已签收。
 */
public class Kuaidi100 {

    public static class TraceNode {
        public String time;
        public String context;

        public TraceNode(String t, String c) {
            time = t;
            context = c;
        }
    }

    public static class QueryResult {
        public String courier = "";       // 公司代码
        public String courierName = "";   // 中文名
        public String status = "";        // 最新一条轨迹
        public String stateText = "";     // 状态：已签收/派送中/运输中…
        public String pickupCode = "";    // 从轨迹中提取到的取件码（可能为空）
        public String station = "";       // 取件点
        public List<TraceNode> nodes = new ArrayList<>();
        public boolean ok = false;        // 是否查到真实轨迹
        public String msg = "";
    }

    // 常见快递公司代码 -> 中文名
    public static final String[][] COURIER_MAP = {
            {"yuantong", "圆通"}, {"zhongtong", "中通"}, {"shentong", "申通"},
            {"yunda", "韵达"}, {"shunfeng", "顺丰"}, {"jd", "京东"},
            {"jd001", "京东"}, {"ems", "EMS"}, {"youzhengguonei", "邮政国内"},
            {"youzhengguoji", "邮政国际"}, {"htky", "百世快递"}, {"dbkd", "德邦"},
            {"ztky", "中铁物流"}, {"ttkdex", "天天快递"}, {"baishiwuliu", "百世快运"},
            {"youshuwuliu", "优速"}, {"zhaijisong", "宅急送"}, {"debangwuliu", "德邦物流"},
            {"cxwl", "传喜物流"}, {"kuayue", "跨越速运"}, {"jtexpress", "极兔速递"},
            {"annengwuliu", "安能物流"}, {"shunfengkuaiyun", "顺丰快运"}
    };

    /** 自动遍历时优先尝试的主流公司（覆盖绝大多数电商包裹） */
    private static final String[] PRIORITY_COURIERS = {
            "yuantong", "zhongtong", "yunda", "shentong", "jtexpress",
            "jd", "shunfeng", "ems", "youzhengguonei", "htky", "dbkd"
    };

    private static boolean warmedUp = false;

    public static String courierName(String code) {
        if (code == null) return "";
        for (String[] m : COURIER_MAP) {
            if (m[0].equalsIgnoreCase(code)) return m[1];
        }
        return code;
    }

    /**
     * 自动识别 + 查询；识别失败或查无结果时遍历主流公司，返回第一条有真实轨迹的结果。
     */
    public static QueryResult query(String no) {
        QueryResult best = new QueryResult();
        try {
            warmUp();
            String com = autoCom(no);

            // ① 先用识别到的公司查
            if (com != null && !com.isEmpty()) {
                QueryResult r = queryWith(no, com, false);
                if (r.ok) return r;
                best = r; // 记录失败原因，后面找不到时用
            }

            // ② 识别失败或查无结果，逐个公司尝试
            for (String c : PRIORITY_COURIERS) {
                if (c.equals(com)) continue;
                QueryResult r = queryWith(no, c, false);
                if (r.ok) {
                    Log.i("Kuaidi100", "自动匹配到快递公司: " + c + " for " + no);
                    return r;
                }
            }

            best.msg = "未查到该单号的物流信息，请核对单号是否正确，或手动选择快递公司重试";
            return best;
        } catch (Exception e) {
            best.msg = "网络异常：" + e.getMessage();
            Log.e("Kuaidi100", "query error", e);
        }
        return best;
    }

    /** 指定快递公司查询（手动选择时用），会先 warmUp */
    public static QueryResult queryWith(String no, String com) {
        warmUp();
        return queryWith(no, com, true);
    }

    private static QueryResult queryWith(String no, String com, boolean doWarm) {
        QueryResult r = new QueryResult();
        try {
            if (doWarm) warmUp();
            r.courier = com;
            r.courierName = courierName(com);
            String url = "https://www.kuaidi100.com/query?type=" + URLEncoder.encode(com, "UTF-8")
                    + "&postid=" + URLEncoder.encode(no, "UTF-8")
                    + "&temp=" + Math.random();
            parseQuery(httpGet(url), r);
        } catch (Exception e) {
            r.msg = "网络异常：" + e.getMessage();
            Log.e("Kuaidi100", "queryWith error", e);
        }
        return r;
    }

    /** 访问首页拿 Cookie（仅一次） */
    private static void warmUp() {
        if (warmedUp) return;
        try {
            httpGet("https://www.kuaidi100.com/");
            warmedUp = true;
        } catch (Exception ignored) {
        }
    }

    private static String autoCom(String no) {
        try {
            String url = "https://www.kuaidi100.com/autonumber/autoComNum?resultv2=1&text="
                    + URLEncoder.encode(no, "UTF-8");
            String body = httpGet(url);
            if (body == null || body.trim().isEmpty()) return "";
            JSONArray arr = new JSONArray(body);
            if (arr.length() > 0) {
                return arr.getJSONObject(0).optString("comCode", "");
            }
        } catch (Exception e) {
            Log.e("Kuaidi100", "autoCom error", e);
        }
        return "";
    }

    private static void parseQuery(String body, QueryResult r) {
        try {
            JSONObject o = new JSONObject(body);
            String status = o.optString("status", "");
            if (!"200".equals(status)) {
                r.msg = o.optString("message", "查询失败");
                return;
            }
            JSONArray data = o.optJSONArray("data");
            if (data == null || data.length() == 0) {
                r.msg = "该快递公司无此单号";
                return;
            }

            // 关键：识别"查无结果"，视为查询失败，绝不能当成功（更不能显示已签收）
            for (int i = 0; i < data.length(); i++) {
                String ctx0 = data.getJSONObject(i).optString("context", "");
                if (isNoResult(ctx0)) {
                    r.msg = "该快递公司查无此单";
                    return;
                }
            }

            r.ok = true;
            for (int i = 0; i < data.length(); i++) {
                JSONObject n = data.getJSONObject(i);
                String time = n.optString("ftime", n.optString("time", ""));
                String ctx = n.optString("context", "");
                r.nodes.add(new TraceNode(time, ctx));
                extractFrom(ctx, r);
            }
            if (!r.nodes.isEmpty()) {
                r.status = r.nodes.get(0).context;
                // 状态以轨迹文字为准，state 码仅作兜底（快递100 的 state 码各公司不统一且查无结果时恒为3）
                r.stateText = stateFromTrace(r.status, o.optString("state", ""));
            }
        } catch (Exception e) {
            r.msg = "解析失败";
            Log.e("Kuaidi100", "parse error", e);
        }
    }

    /** 是否"查无结果"类轨迹 */
    private static boolean isNoResult(String ctx) {
        if (ctx == null) return true;
        String c = ctx.trim();
        return c.isEmpty() || c.contains("查无结果") || c.contains("查無結果")
                || c.contains("暂无信息") || c.contains("暂无物流") || c.contains("没有查询到");
    }

    /**
     * 依据最新轨迹文字判断状态，避免 state=3 被误读成"已签收"。
     */
    private static String stateFromTrace(String latest, String stateCode) {
        if (latest == null) return stateText(stateCode);
        String c = latest;
        if (c.contains("签收") || c.contains("签收人") || c.contains("本人签收") || c.contains("已取件")) return "已签收";
        if (c.contains("退回") || c.contains("退签") || c.contains("拒收")) return "退回中";
        if (c.contains("疑难") || c.contains("地址不详") || c.contains("联系不上")) return "疑难件";
        if (c.contains("派送") || c.contains("派件") || c.contains("投递") || c.contains("配送")) return "派送中";
        if (c.contains("揽收") || c.contains("已收取") || c.contains("快递员已收")) return "已揽收";
        if (c.contains("离开") || c.contains("发往") || c.contains("发出") || c.contains("到达")
                || c.contains("运输") || c.contains("中转") || c.contains("集散点")) return "运输中";
        return stateText(stateCode);
    }

    /** 快递100 state 码兜底（轨迹无法判断时才用） */
    private static String stateText(String state) {
        if (state == null) return "";
        switch (state) {
            case "0": return "运输中";
            case "1": return "已揽收";
            case "2": return "疑难件";
            case "3": return "已签收";
            case "4": return "退签/退回";
            case "5": return "派送中";
            case "6": return "退回中";
            case "7": return "转投中";
            default: return "";
        }
    }

    /** 从轨迹文字里提取取件码和取件点；取件码正则支持 5-3-5736 这种1位首位 */
    private static void extractFrom(String text, QueryResult r) {
        if (text == null) return;
        if (r.pickupCode.isEmpty()) {
            Pattern labeled = Pattern.compile(
                    "(?:取件码|提货码|取件口令|柜机密码|取件码为|取件码是|取货码|密码)[^0-9]{0,6}"
                            + "(\\d{1,4}\\s*[-－—]\\s*\\d{1,3}\\s*[-－—]\\s*\\d{2,6}|\\d{6,14})");
            Matcher m = labeled.matcher(text);
            if (m.find()) {
                r.pickupCode = m.group(1).replaceAll("\\s+", "").replaceAll("[－—]", "-");
            }
        }
        if (r.station.isEmpty()) {
            Pattern p2 = Pattern.compile(
                    "(菜鸟驿站|菜鸟裹裹|丰巢|兔喜|妈妈驿站|中邮速递易|速递易|近邻宝|日日顺|京东便民点|代收点|驿站|快递柜)[^，。,\\s]{0,18}");
            Matcher m2 = p2.matcher(text);
            if (m2.find()) r.station = m2.group(1);
        }
    }

    private static String httpGet(String urlStr) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setRequestMethod("GET");
        conn.setConnectTimeout(8000);
        conn.setReadTimeout(8000);
        conn.setInstanceFollowRedirects(true);
        conn.setRequestProperty("User-Agent",
                "Mozilla/5.0 (Linux; Android 10) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36");
        conn.setRequestProperty("Referer", "https://www.kuaidi100.com/");
        conn.setRequestProperty("Accept", "application/json, text/plain, */*");
        int code = conn.getResponseCode();
        InputStream in = (code == 200) ? conn.getInputStream() : conn.getErrorStream();
        if (in == null) throw new Exception("HTTP " + code);
        BufferedReader br = new BufferedReader(new InputStreamReader(in, "UTF-8"));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = br.readLine()) != null) sb.append(line);
        br.close();
        conn.disconnect();
        return sb.toString();
    }
}
