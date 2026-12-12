package com.local.pickupcode;

import android.Manifest;
import android.app.Activity;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 短信识别页：自动读取收件箱取件短信 → 本地正则解析 → 批量导入「待取包裹」。
 * 测试样例：【圆通快递】凭322-6-3124到和谐小区南门菜鸟驿站取尾号4174包裹
 */
public class SmsScanActivity extends Activity {

    private static final int REQ_READ_SMS = 2001;
    private static final String PREF_SMS = "sms_scan_pref";
    private static final String KEY_DONE_IDS = "done_ids";
    private static final SimpleDateFormat SDF = new SimpleDateFormat("MM-dd HH:mm", Locale.getDefault());

    private CodeStore store;
    private TextView status;
    private ListView list;
    private final List<Row> rows = new ArrayList<>();
    private final RowAdapter adapter = new RowAdapter();

    private static class Row {
        String code, note, raw, state;
        Row(String code, String note, String raw, String state) {
            this.code = code; this.note = note; this.raw = raw; this.state = state;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle(R.string.sms_title);
        setContentView(R.layout.activity_sms_scan);

        store = new CodeStore(this);
        status = findViewById(R.id.sms_status);
        list = findViewById(R.id.list_sms);
        list.setAdapter(adapter);

        findViewById(R.id.btn_scan).setOnClickListener(v -> startScan());
        findViewById(R.id.btn_done).setOnClickListener(v -> finish());

        if (SmsReader.hasPermission(this)) {
            startScan();
        } else {
            status.setText(R.string.sms_status_need_permission);
            requestPermissions(new String[]{Manifest.permission.READ_SMS}, REQ_READ_SMS);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_READ_SMS) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startScan();
            } else {
                status.setText(R.string.sms_status_denied);
                Toast.makeText(this, R.string.sms_toast_denied, Toast.LENGTH_LONG).show();
            }
        }
    }

    /** 扫描收件箱：识别取件短信并一次性批量导入，结果展示在列表中 */
    private void startScan() {
        List<SmsReader.SmsItem> smsList = SmsReader.readInbox(this, 200);
        SharedPreferences sp = getSharedPreferences(PREF_SMS, MODE_PRIVATE);
        Set<String> done = new HashSet<>(sp.getStringSet(KEY_DONE_IDS, new HashSet<String>()));

        // 预先取出现有取件码，用于本地判断「已存在」，避免逐条读写磁盘
        Set<String> existing = new HashSet<>();
        for (CodeStore.CodeItem it : store.load()) existing.add(CodeStore.normalize(it.code));

        rows.clear();
        List<CodeStore.CodeItem> toImport = new ArrayList<>();
        int smsMatched = 0, imported = 0, dup = 0;

        for (SmsReader.SmsItem sms : smsList) {
            List<CodeStore.CodeItem> parsed = SmsParser.parseSms(sms.body);
            if (parsed.isEmpty()) continue;
            smsMatched++;

            boolean wasDone = done.contains(sms.id);
            String raw = SDF.format(new Date(sms.date)) + "  " + sms.body;
            for (CodeStore.CodeItem it : parsed) {
                String key = CodeStore.normalize(it.code);
                String state;
                if (wasDone) {
                    state = getString(R.string.sms_state_recorded);
                } else if (existing.add(key)) {
                    // 本地判定为新码：加入待导入集合，稍后一次性写盘
                    toImport.add(it);
                    state = getString(R.string.sms_state_imported);
                    imported++;
                } else {
                    state = getString(R.string.sms_state_dup);
                    dup++;
                }
                rows.add(new Row(it.code, it.note, raw, state));
            }
            done.add(sms.id);
        }

        // 关键优化：N 条取件码只写一次磁盘（原逐条 add 会读写 N 次）
        if (!toImport.isEmpty()) store.addAll(toImport);
        sp.edit().putStringSet(KEY_DONE_IDS, done).apply();

        adapter.notifyDataSetChanged();
        status.setText(getString(R.string.sms_status_done, smsList.size(), smsMatched, imported, dup));
        if (imported > 0) {
            Toast.makeText(this, getString(R.string.sms_toast_imported, imported), Toast.LENGTH_SHORT).show();
        } else if (smsMatched == 0) {
            Toast.makeText(this, R.string.sms_toast_none, Toast.LENGTH_LONG).show();
        }
    }

    class RowAdapter extends BaseAdapter {
        @Override public int getCount() { return rows.size(); }
        @Override public Object getItem(int p) { return rows.get(p); }
        @Override public long getItemId(int p) { return p; }

        static class Holder {
            TextView code, note, raw, state;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            View v = convertView;
            Holder h;
            if (v == null) {
                v = LayoutInflater.from(parent.getContext())
                        .inflate(R.layout.item_sms_result, parent, false);
                h = new Holder();
                h.code = v.findViewById(R.id.tv_sms_code);
                h.note = v.findViewById(R.id.tv_sms_note);
                h.raw = v.findViewById(R.id.tv_sms_raw);
                h.state = v.findViewById(R.id.tv_sms_state);
                v.setTag(h);
            } else {
                h = (Holder) v.getTag();
            }
            Row r = rows.get(position);
            h.code.setText(r.code);
            h.note.setText(r.note);
            h.raw.setText(r.raw);
            h.state.setText(r.state);
            h.state.setTextColor(r.state.equals(getString(R.string.sms_state_imported))
                    ? getResources().getColor(R.color.pdd_red, getTheme())
                    : getResources().getColor(R.color.accent, getTheme()));
            return v;
        }
    }
}
