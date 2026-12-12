package com.local.pickupcode;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;

/**
 * 本地文本解析器：从复制的取件短信/订单文本中提取「取件码 + 收货地点」。
 * 纯本地正则，无需联网、零成本。
 *
 * 例：输入「取件码 515-5-4623 和谐小区南门菜鸟驿站 丨 和谐小区南门」
 *     输出 code=515-5-4623, note=和谐小区南门菜鸟驿站 丨 和谐小区南门
 */
public class TextParser {

    private TextParser() {}

    /** 从整段文本解析出多条 {code, note}，note 即识别出的地点 */
    public static List<CodeStore.CodeItem> parse(String text) {
        List<CodeStore.CodeItem> out = new ArrayList<>();
        if (text == null) return out;
        Set<String> seen = new LinkedHashSet<>();

        for (String raw : text.split("\\r?\\n")) {
            String line = raw.trim();
            if (line.isEmpty()) continue;

            // 三段式优先，找不到再用纯数字串
            Matcher m = CodeRegex.SEGMENT.matcher(line);
            if (!m.find()) {
                m = CodeRegex.DIGITS.matcher(line);
                if (!m.find()) continue;
            }

            do {
                String code = CodeRegex.clean(m.group());
                if (!seen.add(code)) continue;

                // 地点取「取件码之后」文本，为空再退回「取件码之前」
                String loc = cleanLocation(line.substring(m.end()));
                if (loc.isEmpty()) loc = cleanLocation(line.substring(0, m.start()));
                out.add(new CodeStore.CodeItem(code, loc));
            } while (m.find());
        }
        return out;
    }

    /** 清洗地点文本：去标签词、去首尾分隔标点、压缩空格（保留 丨 分隔符） */
    private static String cleanLocation(String s) {
        if (s == null) return "";
        s = s.replaceAll("(取件码|取货码|取件号|提货码|取件|货码)[:：]?\\s*", "");
        s = s.replaceAll("^[:：,，。.、|丨\\-—\\s]+", "").trim();
        s = s.replaceAll("[:：,，。.、|丨\\-—\\s]+$", "").trim();
        return s.replaceAll("[ \\t]+", " ");
    }
}
