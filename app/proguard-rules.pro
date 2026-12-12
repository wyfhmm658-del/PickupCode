# 保留四大组件（小组件/快捷方式通过反射或字符串引用，需保留类名与方法）
-keep public class * extends android.app.Activity
-keep public class * extends android.appwidget.AppWidgetProvider
-keep public class * extends android.content.BroadcastReceiver
-keep public class * extends android.app.Service

# 保留所有 Activity 的默认构造与公有方法（Intent 显式类名启动需要）
-keepclasseswithmembers public class com.local.pickupcode.ai.** {
    public <init>();
}

# org.json 为系统框架类；应用无反射/序列化框架依赖
-dontwarn
