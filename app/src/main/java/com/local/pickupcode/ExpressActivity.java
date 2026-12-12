package com.local.pickupcode;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/**
 * 「查看待取」页：列出各电商 App 的待取件入口，点击直达对应平台的待取列表。
 * 只做跳转，不再输单号查物流。每个入口优先用深链直达订单/待取页，
 * 失败则拉起 App 首页；未安装则打开下载页。图标优先取真实 App 图标，取不到用彩色兜底。
 */
public class ExpressActivity extends Activity {

    /** 一个平台入口 */
    private static class Platform {
        String title;
        String sub;
        String deepLink;     // 深链（可为 null，则直接拉起首页）
        String pkg;          // 包名
        String downloadUrl;  // 未安装兜底下载页
        int fallbackColor;   // 无真实图标时的兜底底色
        String fallbackText; // 兜底文字

        Platform(String title, String sub, String deepLink, String pkg,
                 String downloadUrl, int fallbackColor, String fallbackText) {
            this.title = title;
            this.sub = sub;
            this.deepLink = deepLink;
            this.pkg = pkg;
            this.downloadUrl = downloadUrl;
            this.fallbackColor = fallbackColor;
            this.fallbackText = fallbackText;
        }
    }

    private final List<Platform> platforms = new ArrayList<>();
    private final PlatformAdapter adapter = new PlatformAdapter();
    private boolean animEnabled = true;
    private boolean fromSwipe = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_express);

        buildPlatforms();

        boolean anim = getIntent().getBooleanExtra("anim", true);
        animEnabled = anim;
        fromSwipe = getIntent().getBooleanExtra("fromSwipe", false);

        // 标题栏从上方回弹落入
        View header = findViewById(R.id.header_bar);
        if (anim && header != null) {
            header.startAnimation(android.view.animation.AnimationUtils.loadAnimation(
                    this, R.anim.duang_header));
        }

        ListView list = findViewById(R.id.list_platforms);
        list.setAdapter(adapter);
        if (anim) {
            // 列表项依次 duang 入场
            android.view.animation.LayoutAnimationController lac =
                    new android.view.animation.LayoutAnimationController(
                            android.view.animation.AnimationUtils.loadAnimation(
                                    this, R.anim.duang_item), 0.12f);
            list.setLayoutAnimation(lac);
            list.startLayoutAnimation();
        }
        list.setOnItemClickListener((parent, view, position, id) ->
                openPlatform(platforms.get(position)));

        findViewById(R.id.btn_back).setOnClickListener(v -> closePage());
    }

    /** 关闭页面：动画开时无转场；关时按入口区分——上滑入口向下退出，图标入口用系统默认侧滑 */
    private void closePage() {
        finish();
        if (animEnabled) {
            overridePendingTransition(0, 0);
        } else if (fromSwipe) {
            // 上滑入口：向下滑出，底层主页保持静止
            overridePendingTransition(R.anim.stay, R.anim.slide_out_bottom);
        }
        // 图标入口关动效：系统默认右→左侧滑返回
    }

    @Override
    public void onBackPressed() {
        closePage();
    }

    private void buildPlatforms() {
        // 淘宝：取件身份码页（此前验证可用的深链，tbopen 包裹身份码 H5）
        String tbIdentity = "https://pages-fast.m.taobao.com/wow/z/uniapp/1100410/last-mile-fe/m-end-identity-code/home";
        String tbDeep = "taobao://m.taobao.com/tbopen/index.html?action=ali.open.nav&module=h5&h5Url="
                + Uri.encode(tbIdentity);

        // 拼多多：取快递页（扫码亮灯 / 取件列表）
        String pddDeep = "pinduoduo://com.xunmeng.pinduoduo/mdkd/package";

        // 京东：待收货订单列表（此深链此前已验证正确，保持不变）
        String jdDeep = "openapp.jdmobile://virtual?params="
                + Uri.encode("{\"category\":\"jump\",\"des\":\"orderlist\"}");

        // 菜鸟：查裹裹页面（cainiao scheme 兜底拉起首页）
        String cnDeep = "cainiao://home";

        // 抖音：商城「全部订单」页。截图即抖音内嵌 webview 打开的订单中心，
        // 顶部含「全部订单/商城/团购/服务」标签。用商城域名让抖音带登录态自己渲染，
        // 避免 views/order/index 落到「订单详情」空页。
        String dyOrders = "https://haohuo.jinritemai.com/";
        String dyDeep = "snssdk1128://webview?url=" + Uri.encode(dyOrders)
                + "&from=webview&refer=web";

        platforms.add(new Platform(
                "淘宝待取快递", "打开淘宝待取列表",
                tbDeep, "com.taobao.taobao", "https://m.taobao.com/",
                0xFFFF6600, "淘"));
        platforms.add(new Platform(
                "拼多多待取快递", "打开拼多多包裹待取列表",
                pddDeep, "com.xunmeng.pinduoduo", "https://mobile.yangkeduo.com/",
                0xFFE02E24, "拼"));
        platforms.add(new Platform(
                "京东待取快递", "打开京东订单列表",
                jdDeep, "com.jingdong.app.mall", "https://m.jd.com/",
                0xFFE1251B, "京"));
        platforms.add(new Platform(
                "菜鸟待取快递", "打开菜鸟驿站待取列表",
                cnDeep, "com.cainiao.wireless", "https://www.cainiao.com/",
                0xFF2B7FE0, "菜"));
        platforms.add(new Platform(
                "抖音待取快递", "打开抖音订单列表",
                dyDeep, "com.ss.android.ugc.aweme", "https://www.douyin.com/",
                0xFF161823, "抖"));
    }

    /** 打开平台：深链直达 → 拉起首页 → 下载页 */
    private void openPlatform(Platform p) {
        if (p == null) return;
        if (p.deepLink != null && tryOpen(p.deepLink, p.pkg)) return;
        if (launchApp(p.pkg)) return;
        Toast.makeText(this, "未检测到" + p.title.replace("待取快递", "")
                + "，正在打开下载页…", Toast.LENGTH_SHORT).show();
        openWeb(p.downloadUrl);
    }

    private boolean tryOpen(String url, String pkg) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            intent.setPackage(pkg);
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            startActivity(intent);
            return true;
        } catch (ActivityNotFoundException e) {
            return false;
        } catch (Exception e) {
            return false;
        }
    }

    private boolean launchApp(String pkg) {
        try {
            PackageManager pm = getPackageManager();
            Intent launch = pm.getLaunchIntentForPackage(pkg);
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(launch);
                return true;
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    private void openWeb(String url) {
        try {
            Intent web = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            web.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(web);
        } catch (Exception ignored) {
        }
    }

    /** 取真实 App 图标；取不到返回 null 用兜底 */
    private Drawable loadAppIcon(String pkg) {
        try {
            PackageManager pm = getPackageManager();
            ApplicationInfo info = pm.getApplicationInfo(pkg, 0);
            if ((info.flags & ApplicationInfo.FLAG_SYSTEM) != 0 && pkg.contains("cainiao")) {
                // 系统预置占位也允许
            }
            return pm.getApplicationIcon(info);
        } catch (Exception e) {
            return null;
        }
    }

    class PlatformAdapter extends BaseAdapter {
        @Override public int getCount() { return platforms.size(); }
        @Override public Object getItem(int position) { return platforms.get(position); }
        @Override public long getItemId(int position) { return position; }

        static class Holder {
            ImageView bg, icon;
            TextView title, sub;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            View view = convertView;
            Holder h;
            if (view == null || !(view.getTag() instanceof Holder)) {
                view = LayoutInflater.from(ExpressActivity.this)
                        .inflate(R.layout.item_platform, parent, false);
                h = new Holder();
                h.bg = view.findViewById(R.id.platform_icon_bg);
                h.icon = view.findViewById(R.id.platform_icon);
                h.title = view.findViewById(R.id.platform_title);
                h.sub = view.findViewById(R.id.platform_sub);
                view.setTag(h);
            } else {
                h = (Holder) view.getTag();
            }

            Platform p = platforms.get(position);
            h.title.setText(p.title);
            h.sub.setText(p.sub);

            Drawable real = loadAppIcon(p.pkg);
            if (real != null) {
                h.icon.setImageDrawable(real);
                h.bg.setImageDrawable(null);
            } else {
                h.icon.setImageDrawable(null);
                h.bg.setImageDrawable(new RoundColorDrawable(p.fallbackColor, p.fallbackText));
            }
            return view;
        }
    }

    /** 兜底图标：圆角色块 + 居中文字 */
    private static class RoundColorDrawable extends android.graphics.drawable.Drawable {
        private final int color;
        private final String text;
        private final android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);

        RoundColorDrawable(int color, String text) {
            this.color = color;
            this.text = text;
            paint.setColor(0xFFFFFFFF);
            paint.setTextAlign(android.graphics.Paint.Align.CENTER);
            paint.setTextSize(56);
            paint.setFakeBoldText(true);
        }

        @Override
        public void draw(android.graphics.Canvas canvas) {
            android.graphics.Rect b = getBounds();
            paint.setColor(color);
            canvas.drawRoundRect(b.left, b.top, b.right, b.bottom,
                    b.width() * 0.24f, b.height() * 0.24f, paint);
            paint.setColor(0xFFFFFFFF);
            android.graphics.Rect textBounds = new android.graphics.Rect();
            paint.getTextBounds(text, 0, text.length(), textBounds);
            int y = (int) (b.centerY() + (textBounds.bottom - textBounds.top) / 2f - textBounds.bottom);
            canvas.drawText(text, b.centerX(), y, paint);
        }

        @Override
        public void setAlpha(int alpha) { paint.setAlpha(alpha); }

        @Override
        public void setColorFilter(android.graphics.ColorFilter cf) { paint.setColorFilter(cf); }

        @Override
        public int getOpacity() { return android.graphics.PixelFormat.OPAQUE; }
    }
}
