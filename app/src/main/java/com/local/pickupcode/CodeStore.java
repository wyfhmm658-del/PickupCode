package com.local.pickupcode;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

/**
 * 取件码本地存储：SharedPreferences 保存一个 JSON 数组。
 * 每条记录 {code, note(地址), remark(备注), addedAt}，全部留在手机本地，不上传。
 *
 * 性能：load() 结果在内存中缓存，读多写少；所有写操作共用一份缓存，
 * 批量导入（短信/粘贴/识图）只写一次磁盘，避免逐条 add 造成的反复 JSON 编解码。
 */
public class CodeStore {

    public static class CodeItem {
        public String code;
        /** 取件地址/地点（各识别入口解析出的驿站、楼栋等） */
        public String note;
        /** 用户备注：买的是什么，显示在取件码后方的小括号里 */
        public String remark;
        /** 录入时间（毫秒时间戳）；0 表示旧数据没有记录时间 */
        public long addedAt;
        /** 取件点分组（教学楼 / 菜鸟驿站 …），由地址自动识别，可编辑 */
        public String point;

        public CodeItem(String code, String note) {
            this(code, note, "", System.currentTimeMillis());
        }

        public CodeItem(String code, String note, String remark, long addedAt) {
            this.code = code;
            this.note = note;
            this.remark = remark == null ? "" : remark;
            this.addedAt = addedAt;
            this.point = PickupPoint.detect(note);
        }
    }

    private static final String PREF = "pickup_codes_pref";
    private static final String KEY = "codes_json";
    private final SharedPreferences prefs;

    /**
     * 内存缓存（静态共享）：所有 CodeStore 实例共用同一份，避免各页面各持一份导致
     * 短信/粘贴/识图页导入后主页仍读到旧缓存。null 表示尚未从磁盘载入。
     */
    private static List<CodeItem> cache = null;

    public CodeStore(Context c) {
        prefs = c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    /** 读取（首次从磁盘解析，之后走内存缓存），返回按取件码升序的记录 */
    public List<CodeItem> load() {
        if (cache == null) {
            cache = new ArrayList<>();
            String json = prefs.getString(KEY, "[]");
            try {
                JSONArray arr = new JSONArray(json);
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.getJSONObject(i);
                    String note = o.optString("note", "");
                    CodeItem it = new CodeItem(
                            o.optString("code", ""),
                            note,
                            o.optString("remark", ""),
                            o.optLong("addedAt", 0L));
                    // 兼容旧数据：point 为空则从地址重新识别
                    String point = o.optString("point", "");
                    it.point = point.isEmpty() ? PickupPoint.detect(note) : point;
                    cache.add(it);
                }
            } catch (Exception ignored) {
            }
            sort(cache);
        }
        return cache;
    }

    /** 强制丢弃缓存、从磁盘重新载入（页面返回前台时调用，保证看到其他页面最新写入） */
    public List<CodeItem> reload() {
        cache = null;
        return load();
    }

    /** 升序排序（逐段数值比较，比纯字符串更符合「500-1-1 < 500-2-1」直觉） */
    private static void sort(List<CodeItem> list) {
        Collections.sort(list, (a, b) -> compareCode(a.code, b.code));
    }

    /**
     * 逐段数值比较取件码：每段能转 int 就按数值比，否则按字符串比；段数不同时短的在前。
     */
    public static int compareCode(String a, String b) {
        String[] pa = a == null ? new String[0] : a.split("-");
        String[] pb = b == null ? new String[0] : b.split("-");
        int n = Math.min(pa.length, pb.length);
        for (int i = 0; i < n; i++) {
            String xa = pa[i].trim(), xb = pb[i].trim();
            int cmp;
            try {
                cmp = Integer.compare(Integer.parseInt(xa), Integer.parseInt(xb));
            } catch (NumberFormatException e) {
                cmp = xa.compareTo(xb);
            }
            if (cmp != 0) return cmp;
        }
        return Integer.compare(pa.length, pb.length);
    }

    /** 把当前缓存一次性写回磁盘 */
    private void flush() {
        JSONArray arr = new JSONArray();
        for (CodeItem it : load()) {
            JSONObject o = new JSONObject();
            try {
                o.put("code", it.code);
                o.put("note", it.note);
                o.put("remark", it.remark == null ? "" : it.remark);
                o.put("addedAt", it.addedAt);
                o.put("point", it.point == null ? PickupPoint.detect(it.note) : it.point);
            } catch (Exception ignored) {
            }
            arr.put(o);
        }
        prefs.edit().putString(KEY, arr.toString()).apply();
    }

    /**
     * 批量添加：归一化去重，只写一次磁盘。
     * @return 真正新增的条数
     */
    public int addAll(List<CodeItem> items) {
        if (items == null || items.isEmpty()) return 0;
        List<CodeItem> list = load();
        Set<String> existing = new java.util.HashSet<>();
        for (CodeItem it : list) existing.add(normalize(it.code));

        int added = 0;
        for (CodeItem it : items) {
            String key = normalize(it.code);
            if (key.isEmpty() || !existing.add(key)) continue;
            list.add(new CodeItem(it.code, it.note, it.remark, System.currentTimeMillis()));
            added++;
        }
        if (added > 0) {
            sort(list);
            flush();
        }
        return added;
    }

    /** 添加单条（归一化后重复则跳过），返回是否真正新增 */
    public boolean add(String code, String note) {
        List<CodeItem> tmp = new ArrayList<>(1);
        tmp.add(new CodeItem(code, note));
        return addAll(tmp) == 1;
    }

    /** 归一化：去所有空白、统一各种横杠，用于判断是否为同一个取件码 */
    public static String normalize(String code) {
        return CodeRegex.clean(code);
    }

    /** 删除并返回被删条目（签收时写入历史用），越界返回 null */
    public CodeItem remove(int index) {
        List<CodeItem> list = load();
        if (index >= 0 && index < list.size()) {
            CodeItem removed = list.remove(index);
            flush();
            return removed;
        }
        return null;
    }

    /** 按取件码更新取件地址（note 字段，归一化匹配），返回是否命中 */
    public boolean updateNote(String code, String note) {
        return update(code, note == null ? "" : note.trim(), true);
    }

    /** 按取件码更新用户备注（买的是什么，remark 字段），返回是否命中 */
    public boolean updateRemark(String code, String remark) {
        return update(code, remark == null ? "" : remark.trim(), false);
    }

    /** 更新 note 或 remark 字段（共用实现） */
    private boolean update(String code, String value, boolean isNote) {
        String key = normalize(code);
        for (CodeItem it : load()) {
            if (normalize(it.code).equals(key)) {
                if (isNote) it.note = value; else it.remark = value;
                flush();
                return true;
            }
        }
        return false;
    }

    /** 批量删除（按归一化取件码集合），返回实际删除条数 */
    public int removeByCodes(Set<String> normalizedCodes) {
        List<CodeItem> list = load();
        int before = list.size();
        Iterator<CodeItem> it = list.iterator();
        while (it.hasNext()) {
            if (normalizedCodes.contains(normalize(it.next().code))) it.remove();
        }
        int removed = before - list.size();
        if (removed > 0) flush();
        return removed;
    }

    /** 取得全部取件点分组名（按首次出现的顺序），空分组已忽略 */
    public java.util.List<String> listPoints() {
        java.util.LinkedHashSet<String> set = new java.util.LinkedHashSet<>();
        for (CodeItem it : load()) {
            String p = (it.point == null || it.point.isEmpty())
                    ? PickupPoint.detect(it.note) : it.point;
            if (!p.isEmpty()) set.add(p);
        }
        return new java.util.ArrayList<>(set);
    }

    /** 重命名取件点分组：把该组所有条目的 point 改为新名，返回改动条数 */
    public int renamePoint(String oldPoint, String newPoint) {
        if (newPoint == null || newPoint.trim().isEmpty()) return 0;
        String fresh = newPoint.trim();
        int n = 0;
        for (CodeItem it : load()) {
            String p = (it.point == null || it.point.isEmpty())
                    ? PickupPoint.detect(it.note) : it.point;
            if (p.equals(oldPoint)) {
                it.point = fresh;
                // 地址里若含旧取件点名，同步替换，保持明细一致
                if (it.note != null && it.note.contains(oldPoint)) {
                    it.note = it.note.replace(oldPoint, fresh);
                }
                n++;
            }
        }
        if (n > 0) flush();
        return n;
    }

    /** 清空全部取件码（一键签收全部），返回删除条数 */
    public int clear() {
        List<CodeItem> list = load();
        int n = list.size();
        if (n > 0) {
            list.clear();
            flush();
        }
        return n;
    }
}
