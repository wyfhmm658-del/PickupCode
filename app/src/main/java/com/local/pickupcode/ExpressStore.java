package com.local.pickupcode;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * 快递跟踪本地存储：记录用户关注的快递单号及其最新物流状态。
 * SharedPreferences 保存一个 JSON 数组，全部留在本机。
 * 静态共享缓存，任何页面写入后其他页面立即可见。
 */
public class ExpressStore {

    public static class Package {
        public String no = "";            // 快递单号
        public String companyCode = "";   // 快递公司代码
        public String companyName = "";   // 快递公司中文名
        public String note = "";          // 用户备注（如 抖音买的XX）
        public String state = "";         // 状态：已签收/派送中/运输中…
        public String pickupCode = "";    // 从轨迹提取到的取件码
        public String station = "";       // 取件点
        public String traceJson = "[]";   // 轨迹 JSON 数组
        public long addedAt = 0L;         // 关注时间
        public long updatedAt = 0L;       // 最近查询时间

        public Package() {
        }
    }

    private static final String PREF = "express_track_pref";
    private static final String KEY = "packages_json";
    private final SharedPreferences prefs;
    private static List<Package> cache = null;

    public ExpressStore(Context c) {
        prefs = c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    public List<Package> load() {
        if (cache == null) {
            cache = new ArrayList<>();
            String json = prefs.getString(KEY, "[]");
            try {
                JSONArray arr = new JSONArray(json);
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.getJSONObject(i);
                    Package p = new Package();
                    p.no = o.optString("no", "");
                    p.companyCode = o.optString("companyCode", "");
                    p.companyName = o.optString("companyName", "");
                    p.note = o.optString("note", "");
                    p.state = o.optString("state", "");
                    p.pickupCode = o.optString("pickupCode", "");
                    p.station = o.optString("station", "");
                    p.traceJson = o.optString("traceJson", "[]");
                    p.addedAt = o.optLong("addedAt", 0L);
                    p.updatedAt = o.optLong("updatedAt", 0L);
                    cache.add(p);
                }
            } catch (Exception ignored) {
            }
        }
        return cache;
    }

    public List<Package> reload() {
        cache = null;
        return load();
    }

    private void flush() {
        JSONArray arr = new JSONArray();
        for (Package p : load()) {
            JSONObject o = new JSONObject();
            try {
                o.put("no", p.no);
                o.put("companyCode", p.companyCode);
                o.put("companyName", p.companyName);
                o.put("note", p.note);
                o.put("state", p.state);
                o.put("pickupCode", p.pickupCode);
                o.put("station", p.station);
                o.put("traceJson", p.traceJson == null ? "[]" : p.traceJson);
                o.put("addedAt", p.addedAt);
                o.put("updatedAt", p.updatedAt);
            } catch (Exception ignored) {
            }
            arr.put(o);
        }
        prefs.edit().putString(KEY, arr.toString()).apply();
    }

    /** 按单号查找（归一化：去空格） */
    public Package find(String no) {
        String key = no == null ? "" : no.replaceAll("\\s+", "");
        for (Package p : load()) {
            if (p.no.replaceAll("\\s+", "").equals(key)) return p;
        }
        return null;
    }

    /** 新增关注包裹（单号去重），返回是否新增 */
    public boolean add(String no, String companyCode, String companyName, String note) {
        if (find(no) != null) return false;
        Package p = new Package();
        p.no = no == null ? "" : no.trim();
        p.companyCode = companyCode == null ? "" : companyCode;
        p.companyName = companyName == null ? "" : companyName;
        p.note = note == null ? "" : note.trim();
        p.addedAt = System.currentTimeMillis();
        p.updatedAt = p.addedAt;
        load().add(0, p); // 新关注的排在最前
        flush();
        return true;
    }

    /** 整包更新（查询后回写状态/轨迹/取件码） */
    public void update(Package p) {
        flush();
    }

    /** 更新备注 */
    public void updateNote(String no, String note) {
        Package p = find(no);
        if (p != null) {
            p.note = note == null ? "" : note.trim();
            flush();
        }
    }

    /** 删除关注包裹 */
    public void remove(String no) {
        Iterator<Package> it = load().iterator();
        while (it.hasNext()) {
            if (it.next().no.replaceAll("\\s+", "")
                    .equals(no == null ? "" : no.replaceAll("\\s+", ""))) it.remove();
        }
        flush();
    }

    public int size() {
        return load().size();
    }

    /** 清空全部关注 */
    public void clear() {
        if (!load().isEmpty()) {
            load().clear();
            flush();
        }
    }
}
