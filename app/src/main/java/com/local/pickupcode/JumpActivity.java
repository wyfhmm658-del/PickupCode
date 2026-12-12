package com.local.pickupcode;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;

/**
 * 统一跳转页（无界面）。
 *
 * 接收 MainActivity 或桌面小组件传来的 platform 参数（"pdd" / "taobao"），
 * 按既定深链拉起对应电商 App 的取件身份码页面，并带多级兜底：
 *   拼多多：深链直达 → 拉起 App 首页 → 打开官网下载页
 *   淘宝  ：tbopen 深链 → https H5 → 拉起 App 首页 → 打开官网下载页
 *
 * 若某天对应 App 更新导致深链失效，只需修改下方对应常量即可。
 */
public class JumpActivity extends Activity {

    public static final String EXTRA_PLATFORM = "platform";
    public static final String PLATFORM_PDD = "pdd";
    public static final String PLATFORM_TAOBAO = "taobao";
    public static final String PLATFORM_CAINIAO = "cainiao";
    public static final String PLATFORM_SHUNFENG = "shunfeng";

    // ===== 拼多多 =====
    // 快递取件身份码深链（取快递-扫码亮灯页）
    private static final String PD_DEEPLINK = "pinduoduo://com.xunmeng.pinduoduo/mdkd/package";
    private static final String PD_PACKAGE = "com.xunmeng.pinduoduo";
    private static final String PD_DOWNLOAD_URL = "https://mobile.yangkeduo.com/";

    // ===== 淘宝 =====
    // 淘宝取件身份码 H5 页面（XN 开头的淘宝身份码，驿站取件用）
    private static final String TB_IDENTITY_URL =
            "https://pages-fast.m.taobao.com/wow/z/uniapp/1100410/last-mile-fe/m-end-identity-code/home";
    // 通过淘宝 App 打开上述页面的深链（tbopen 包裹 h5Url）
    private static final String TB_DEEPLINK =
            "taobao://m.taobao.com/tbopen/index.html?action=ali.open.nav&module=h5&h5Url="
                    + Uri.encode(TB_IDENTITY_URL);
    private static final String TB_PACKAGE = "com.taobao.taobao";
    private static final String TB_DOWNLOAD_URL = "https://m.taobao.com/";

    // ===== 菜鸟 =====
    // 安卓版菜鸟无可靠的身份码直达深链，直接拉起菜鸟 App 首页，由用户在首页进入取件
    private static final String CN_PACKAGE = "com.cainiao.wireless";
    private static final String CN_DOWNLOAD_URL = "https://www.cainiao.com/";

    // ===== 顺丰易收发（驿收发）=====
    // 身份码在微信小程序「驿收发」内，受微信平台限制无法从外部直接拉起指定页面
    // 方案：拉起微信，由用户手动进入小程序查看身份码
    private static final String SF_WECHAT_PACKAGE = "com.tencent.mm";
    private static final String SF_DOWNLOAD_URL = "https://weixin.qq.com/";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        String platform = getIntent().getStringExtra(EXTRA_PLATFORM);
        if (PLATFORM_PDD.equals(platform)) {
            openPdd();
        } else if (PLATFORM_TAOBAO.equals(platform)) {
            openTaobao();
        } else if (PLATFORM_CAINIAO.equals(platform)) {
            openCainiao();
        } else if (PLATFORM_SHUNFENG.equals(platform)) {
            openShunfeng();
        } else {
            finish();
        }
    }

    // ---------- 拼多多 ----------
    private void openPdd() {
        // 1) 深链直达身份码页
        if (tryOpen(PD_DEEPLINK, PD_PACKAGE)) return;
        // 2) 兜底：拉起拼多多首页
        if (launchApp(PD_PACKAGE)) return;
        // 3) 未安装：引导下载
        Toast.makeText(this, "未检测到拼多多，正在打开下载页…", Toast.LENGTH_SHORT).show();
        openWeb(PD_DOWNLOAD_URL);
        finish();
    }

    // ---------- 淘宝 ----------
    private void openTaobao() {
        // 1) tbopen 深链直达
        if (tryOpen(TB_DEEPLINK, TB_PACKAGE)) return;
        // 2) https H5 让淘宝处理
        if (tryOpen(TB_IDENTITY_URL, TB_PACKAGE)) return;
        // 3) 兜底：拉起淘宝首页
        if (launchApp(TB_PACKAGE)) return;
        // 4) 未安装：引导下载
        Toast.makeText(this, "未检测到淘宝，正在打开下载页…", Toast.LENGTH_SHORT).show();
        openWeb(TB_DOWNLOAD_URL);
        finish();
    }

    // ---------- 菜鸟 ----------
    private void openCainiao() {
        // 直接拉起菜鸟 App 首页（安卓版无可靠的身份码直达深链，避免误跳到淘宝）
        if (launchApp(CN_PACKAGE)) return;
        Toast.makeText(this, "未检测到菜鸟，正在打开下载页…", Toast.LENGTH_SHORT).show();
        openWeb(CN_DOWNLOAD_URL);
        finish();
    }

    // ---------- 顺丰易收发 ----------
    private void openShunfeng() {
        // 拉起微信，用户手动进入「驿收发」小程序查看身份码
        if (launchApp(SF_WECHAT_PACKAGE)) return;
        Toast.makeText(this, "未检测到微信，正在打开下载页…", Toast.LENGTH_SHORT).show();
        openWeb(SF_DOWNLOAD_URL);
        finish();
    }

    /**
     * 尝试用指定链接（深链或 https）在指定 App 中打开页面。
     * 成功返回 true 并结束当前无界面 Activity；失败（ActivityNotFoundException）返回 false。
     */
    private boolean tryOpen(String url, String pkg) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            intent.setPackage(pkg);
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            startActivity(intent);
            finish();
            return true;
        } catch (ActivityNotFoundException e) {
            return false;
        }
    }

    /** 直接拉起指定包名 App 的首页；成功结束并返回 true，否则返回 false。 */
    private boolean launchApp(String pkg) {
        try {
            Intent launch = getPackageManager().getLaunchIntentForPackage(pkg);
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(launch);
                finish();
                return true;
            }
        } catch (Exception ignored) {
            // 忽略
        }
        return false;
    }

    /** 用浏览器打开一个网页（兜底引导下载）。 */
    private void openWeb(String url) {
        try {
            Intent web = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            web.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(web);
        } catch (Exception ignored) {
            // 连浏览器都打不开时静默退出
        }
    }
}
