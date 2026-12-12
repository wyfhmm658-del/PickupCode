package com.local.pickupcode;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 取件点（收货地点分类）识别：从短信/文本解析出的地址中识别出取件点，
 * 用于把取件码按「教学楼 / 菜鸟驿站 / 代收点 / 快递柜 …」分组。
 * 纯本地正则，零联网。
 */
final class PickupPoint {

    /** 默认分组名 */
    static final String DEFAULT = "其他取件点";

    // 按优先级匹配：越具体的放前面
    private static final Pattern[] PATTERNS = {
            Pattern.compile("菜鸟驿站|菜鸟"),
            Pattern.compile("教学楼|教研楼"),
            Pattern.compile("快递柜|丰巢|智能柜|柜机"),
            Pattern.compile("代收点|代收"),
            Pattern.compile("驿站"),
            Pattern.compile("门卫|保安室|传达室"),
            Pattern.compile("宿舍|公寓"),
            Pattern.compile("食堂"),
            Pattern.compile("[一-龥]{2,8}(?:超市|便利店|商店)"),
    };

    // 每个正则对应的标准分组名，与 PATTERNS 一一对应
    private static final String[] NAMES = {
            "菜鸟驿站",
            "教学楼",
            "快递柜",
            "代收点",
            "驿站",
            "门卫室",
            "宿舍区",
            "食堂",
            "旁边超市",
    };

    private PickupPoint() {}

    /**
     * 从地址文本识别取件点名。
     * 命中关键词 → 返回标准分组名；未命中 → 返回清洗后的地址（最多 12 字）或默认值。
     */
    static String detect(String address) {
        if (address == null || address.trim().isEmpty()) return DEFAULT;
        String s = address.trim();
        for (int i = 0; i < PATTERNS.length; i++) {
            Matcher m = PATTERNS[i].matcher(s);
            if (m.find()) {
                // 超市类保留具体名字（如「南门超市」）
                if (NAMES[i].equals("旁边超市")) {
                    String hit = m.group();
                    return hit.isEmpty() ? NAMES[i] : hit;
                }
                return NAMES[i];
            }
        }
        // 未命中：去掉品牌/尾号等修饰，取核心地址前 12 字
        String core = s.split("·")[0].trim();
        if (core.isEmpty()) core = s;
        if (core.length() > 12) core = core.substring(0, 12);
        return core.isEmpty() ? DEFAULT : core;
    }
}
