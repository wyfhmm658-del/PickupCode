package com.local.pickupcode;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.widget.RemoteViews;

/**
 * 桌面小组件：一条 4×1 的快捷栏，含「拼多多取件码」「淘宝取件码」两个按钮。
 * 点击即直接拉起对应 App 的身份码页，无需进主程序。
 */
public class PickupWidget extends AppWidgetProvider {

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        for (int appWidgetId : appWidgetIds) {
            RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_pickup);

            // 拼多多按钮
            Intent pdd = new Intent(context, JumpActivity.class);
            pdd.putExtra(JumpActivity.EXTRA_PLATFORM, JumpActivity.PLATFORM_PDD);
            pdd.setData(Uri.parse("pickup://pdd")); // 区分两个 PendingIntent
            pdd.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            PendingIntent pddPi = PendingIntent.getActivity(
                    context, 1, pdd, PendingIntent.FLAG_IMMUTABLE);

            // 淘宝按钮
            Intent tb = new Intent(context, JumpActivity.class);
            tb.putExtra(JumpActivity.EXTRA_PLATFORM, JumpActivity.PLATFORM_TAOBAO);
            tb.setData(Uri.parse("pickup://taobao"));
            tb.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            PendingIntent tbPi = PendingIntent.getActivity(
                    context, 2, tb, PendingIntent.FLAG_IMMUTABLE);

            views.setOnClickPendingIntent(R.id.btn_pdd, pddPi);
            views.setOnClickPendingIntent(R.id.btn_taobao, tbPi);

            appWidgetManager.updateAppWidget(appWidgetId, views);
        }
    }
}
