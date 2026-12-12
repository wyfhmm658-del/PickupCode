package com.local.pickupcode;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.provider.Telephony;

import java.util.ArrayList;
import java.util.List;

/**
 * 短信读取：从系统收件箱读取最近的短信（纯本地，不联网）。
 * 需要 READ_SMS 权限，且由调用方先完成运行时申请。
 */
public class SmsReader {

    public static class SmsItem {
        public String id;
        public String address;
        public long date;
        public String body;

        SmsItem(String id, String address, long date, String body) {
            this.id = id;
            this.address = address;
            this.date = date;
            this.body = body;
        }
    }

    public static boolean hasPermission(Context c) {
        return c.checkSelfPermission(Manifest.permission.READ_SMS)
                == PackageManager.PERMISSION_GRANTED;
    }

    /** 读取收件箱最近 limit 条短信，按时间倒序 */
    @SuppressWarnings("MissingPermission")
    public static List<SmsItem> readInbox(Context c, int limit) {
        List<SmsItem> out = new ArrayList<>();
        if (!hasPermission(c)) return out;
        String[] projection = new String[]{
                Telephony.Sms._ID,
                Telephony.Sms.ADDRESS,
                Telephony.Sms.DATE,
                Telephony.Sms.BODY
        };
        Uri uri = Telephony.Sms.CONTENT_URI;
        String sort = Telephony.Sms.DATE + " DESC LIMIT " + limit;
        Cursor cur = null;
        try {
            cur = c.getContentResolver().query(uri, projection, null, null, sort);
            if (cur != null) {
                while (cur.moveToNext()) {
                    String body = cur.getString(cur.getColumnIndex(Telephony.Sms.BODY));
                    String id = cur.getString(cur.getColumnIndex(Telephony.Sms._ID));
                    String addr = cur.getString(cur.getColumnIndex(Telephony.Sms.ADDRESS));
                    long date = cur.getLong(cur.getColumnIndex(Telephony.Sms.DATE));
                    if (body == null) body = "";
                    if (id == null) id = "";
                    if (addr == null) addr = "";
                    out.add(new SmsItem(id, addr, date, body));
                }
            }
        } catch (Exception ignored) {
        } finally {
            if (cur != null) {
                try { cur.close(); } catch (Exception ignored) { }
            }
        }
        return out;
    }
}
