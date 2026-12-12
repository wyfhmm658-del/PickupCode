package com.local.pickupcode;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 应用通用设置：
 *  1) 待取快递页弹出动画开关（默认开启）
 *  2) 主页显示的取件码入口（拼多多 / 淘宝 / 菜鸟），用于动态排列按钮
 */
public class SettingsStore {

    private static final String PREF = "app_settings";
    private static final String KEY_ANIM = "express_anim_enabled";
    private static final String KEY_ENTRIES = "home_entries";
    // 顺丰易收发提示免打扰：0=每次都弹（默认）/ 1=7天内不弹 / 2=永久不弹
    private static final String KEY_SF_TIP_MODE = "sf_tip_mode";
    private static final String KEY_SF_TIP_TIME = "sf_tip_time";
    private static final long SEVEN_DAYS_MS = 7L * 24 * 60 * 60 * 1000;

    /** 平台标识 */
    public static final String ENTRY_PDD = "pdd";
    public static final String ENTRY_TAOBAO = "taobao";
    public static final String ENTRY_CAINIAO = "cainiao";
    public static final String ENTRY_SHUNFENG = "shunfeng";

    /** 全部可用入口（顺序即主页显示顺序；后续扩展在此追加即可） */
    public static final List<String> ALL_ENTRIES = Arrays.asList(
            ENTRY_PDD, ENTRY_TAOBAO, ENTRY_CAINIAO, ENTRY_SHUNFENG);

    /** 默认显示拼多多 + 淘宝（即当前样式） */
    private static final List<String> DEFAULT_ENTRIES = Arrays.asList(ENTRY_PDD, ENTRY_TAOBAO);

    private final SharedPreferences sp;

    public SettingsStore(Context c) {
        sp = c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    /** 弹出动画开关，默认开启 */
    public boolean isAnimEnabled() {
        return sp.getBoolean(KEY_ANIM, true);
    }

    public void setAnimEnabled(boolean enabled) {
        sp.edit().putBoolean(KEY_ANIM, enabled).apply();
    }

    /** 获取已选入口（保持 ALL_ENTRIES 顺序），至少返回默认；从未设置时返回默认两项 */
    public List<String> getEntries() {
        if (!sp.contains(KEY_ENTRIES)) {
            return new ArrayList<>(DEFAULT_ENTRIES);
        }
        String raw = sp.getString(KEY_ENTRIES, "");
        Set<String> picked = new LinkedHashSet<>();
        if (raw != null && !raw.isEmpty()) {
            picked.addAll(Arrays.asList(raw.split(",")));
        }
        List<String> result = new ArrayList<>();
        for (String key : ALL_ENTRIES) {
            if (picked.contains(key)) result.add(key);
        }
        // 一个都没选时回退到默认，避免主页空白
        if (result.isEmpty()) result.addAll(DEFAULT_ENTRIES);
        return result;
    }

    /** 保存已选入口；即使全不选也保存空串，读取时再回退默认 */
    public void setEntries(List<String> entries) {
        StringBuilder sb = new StringBuilder();
        for (String e : entries) {
            if (sb.length() > 0) sb.append(",");
            sb.append(e);
        }
        sp.edit().putString(KEY_ENTRIES, sb.toString()).apply();
    }

    public boolean isEntryChecked(String key) {
        return getEntries().contains(key);
    }

    /** 是否需要弹出「顺丰易收发」说明弹窗：默认弹；7天内免打扰期内不弹；永久不弹则不弹。 */
    public boolean shouldShowShunfengTip() {
        int mode = sp.getInt(KEY_SF_TIP_MODE, 0);
        if (mode == 2) return false;                    // 永久不弹
        if (mode == 1) {                                 // 7 天内不弹
            long t = sp.getLong(KEY_SF_TIP_TIME, 0L);
            if (System.currentTimeMillis() - t < SEVEN_DAYS_MS) return false;
        }
        return true;
    }

    /** 用户选择「7 天内不再提示」：记录当前时间，7 天后恢复提示。 */
    public void snoozeShunfengTip7Days() {
        sp.edit()
                .putInt(KEY_SF_TIP_MODE, 1)
                .putLong(KEY_SF_TIP_TIME, System.currentTimeMillis())
                .apply();
    }

    /** 用户选择「永久不再提示」。 */
    public void disableShunfengTipForever() {
        sp.edit().putInt(KEY_SF_TIP_MODE, 2).apply();
    }

    /** 用户两个都不选：恢复每次都提示。 */
    public void resetShunfengTip() {
        sp.edit().putInt(KEY_SF_TIP_MODE, 0).apply();
    }
}
