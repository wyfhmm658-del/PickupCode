package com.local.pickupcode;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 签收历史：记录用户已确认收货（签收）的取件码，保存在本机 SharedPreferences。
 * 每条记录 {code, note(地址), remark(备注), addedAt(录入时间), signedAt(签收时间)}。
 * 列表按签收时间倒序（最近签收在前），与 CodeStore 一样使用静态共享缓存 + 一次性写盘。
 */
public class HistoryStore {

    public static class HistoryItem {
        public String code;
        public String note;
        public String remark;
        public long addedAt;
        /** 签收时间（毫秒时间戳） */
        public long signedAt;

        public HistoryItem() {
        }

        public HistoryItem(String code, String note, String remark, long addedAt, long signedAt) {
            this.code = code;
            this.note = note == null ? "" : note;
            this.remark = remark == null ? "" : remark;
            this.addedAt = addedAt;
            this.signedAt = signedAt;
        }

        /** 由待取包裹条目 + 签收时间构造历史记录 */
        public static HistoryItem from(CodeStore.CodeItem c, long signedAt) {
            return new HistoryItem(c.code, c.note, c.remark, c.addedAt, signedAt);
        }
    }

    private static final String PREF = "pickup_history_pref";
    private static final String KEY = "history_json";
    private final SharedPreferences prefs;

    private static List<HistoryItem> cache = null;

    public HistoryStore(Context c) {
        prefs = c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    /** 读取（首次从磁盘解析，之后走缓存），按签收时间倒序 */
    public List<HistoryItem> load() {
        if (cache == null) {
            cache = new ArrayList<>();
            String json = prefs.getString(KEY, "[]");
            try {
                JSONArray arr = new JSONArray(json);
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.getJSONObject(i);
                    cache.add(new HistoryItem(
                            o.optString("code", ""),
                            o.optString("note", ""),
                            o.optString("remark", ""),
                            o.optLong("addedAt", 0L),
                            o.optLong("signedAt", 0L)));
                }
            } catch (Exception ignored) {
            }
            sort(cache);
        }
        return cache;
    }

    /** 强制从磁盘重新载入 */
    public List<HistoryItem> reload() {
        cache = null;
        return load();
    }

    private static void sort(List<HistoryItem> list) {
        // 最近签收在前；signedAt 相同则按取件码升序
        list.sort(Comparator.<HistoryItem>comparingLong(h -> h.signedAt).reversed()
                .thenComparing(h -> h.code, CodeStore::compareCode));
    }

    private void flush() {
        JSONArray arr = new JSONArray();
        for (HistoryItem h : load()) {
            JSONObject o = new JSONObject();
            try {
                o.put("code", h.code);
                o.put("note", h.note);
                o.put("remark", h.remark);
                o.put("addedAt", h.addedAt);
                o.put("signedAt", h.signedAt);
            } catch (Exception ignored) {
            }
            arr.put(o);
        }
        prefs.edit().putString(KEY, arr.toString()).apply();
    }

    /** 记录一条签收历史 */
    public void add(CodeStore.CodeItem item) {
        if (item == null) return;
        List<HistoryItem> list = load();
        list.add(HistoryItem.from(item, System.currentTimeMillis()));
        sort(list);
        flush();
    }

    /** 批量记录签收历史（一键签收全部时用），只写一次磁盘 */
    public void addAll(List<CodeStore.CodeItem> items) {
        if (items == null || items.isEmpty()) return;
        long now = System.currentTimeMillis();
        List<HistoryItem> list = load();
        for (CodeStore.CodeItem c : items) list.add(HistoryItem.from(c, now));
        sort(list);
        flush();
    }

    /** 清空全部历史记录，返回清空条数 */
    public int clear() {
        List<HistoryItem> list = load();
        int n = list.size();
        if (n > 0) {
            list.clear();
            flush();
        }
        return n;
    }
}
