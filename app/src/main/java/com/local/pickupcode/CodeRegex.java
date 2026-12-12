package com.local.pickupcode;

import java.util.regex.Pattern;

/**
 * 取件码正则与解码的公共集合。
 * 把原先散落在 TextParser / SmsParser / CodeStore 中的重复正则与
 * replace 链集中到一处，避免四处改动不一致。
 */
final class CodeRegex {
    /**
     * 三段式取件码：322-6-3124、5-3-5736，横杠支持 - － —，允许两侧空格。
     * 首位放宽到 1~4 位：菜鸟/淘宝取件详情页常见 5-3-5736 这类首位仅 1 位的格式。
     */
    static final Pattern SEGMENT = Pattern.compile(
            "\\d{1,4}\\s*[-－—]\\s*\\d{1,3}\\s*[-－—]\\s*\\d{1,6}");

    /** 纯数字串兜底（6~14 位，前后不能紧邻数字） */
    static final Pattern DIGITS = Pattern.compile("(?<!\\d)\\d{6,14}(?!\\d)");

    private CodeRegex() {}

    /** 解码取件码：去所有空白、统一各种横杠为标准 '-' */
    static String clean(String s) {
        if (s == null) return "";
        return s.replaceAll("\\s", "")
                .replace("－", "-").replace("—", "-")
                .replace("‐", "-").replace("‑", "-");
    }
}
