package com.local.pickupcode;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 快递取件短信解析器（本地正则，零联网）。
 *
 * 测试样例：【圆通快递】凭322-6-3124到和谐小区南门菜鸟驿站取尾号4174包裹
 * 解析结果：code=322-6-3124, note=圆通快递 · 和谐小区南门菜鸟驿站 · 尾号4174
 *
 * 只认三段式取件码，避免把金额、手机号、尾号等误判成取件码。
 */
public class SmsParser {

    private static final Pattern BRAND = Pattern.compile("【([^】]{1,12})】");
    private static final Pattern LOCATION = Pattern.compile("到\\s*(.{1,40}?)\\s*取");
    private static final Pattern TAIL = Pattern.compile("尾号\\s*(\\d{2,8})");

    private SmsParser() {}

    /** 一条短信 → 多条 {code, note}（一条短信可能有多个取件码） */
    public static List<CodeStore.CodeItem> parseSms(String body) {
        List<CodeStore.CodeItem> out = new ArrayList<>();
        if (body == null || body.trim().isEmpty()) return out;

        String brand = find(BRAND, body);
        String loc = find(LOCATION, body);
        String tail = find(TAIL, body);

        StringBuilder baseNote = new StringBuilder();
        if (!brand.isEmpty()) baseNote.append(brand);
        if (!loc.isEmpty()) { if (baseNote.length() > 0) baseNote.append(" · "); baseNote.append(loc); }
        if (!tail.isEmpty()) { if (baseNote.length() > 0) baseNote.append(" · "); baseNote.append("尾号").append(tail); }
        if (baseNote.length() == 0) baseNote.append("短信识别");

        Matcher m = CodeRegex.SEGMENT.matcher(body);
        Set<String> seen = new LinkedHashSet<>();
        while (m.find()) {
            String code = CodeRegex.clean(m.group());
            if (seen.add(code)) out.add(new CodeStore.CodeItem(code, baseNote.toString()));
        }
        return out;
    }

    /** 取第一个捕获组，找不到返回空串 */
    private static String find(Pattern p, String text) {
        Matcher m = p.matcher(text);
        if (m.find()) {
            String g = m.group(1);
            return g == null ? "" : g.trim();
        }
        return "";
    }
}
