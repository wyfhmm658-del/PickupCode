package com.local.pickupcode;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Outline;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** 签收历史页：展示已确认收货的取件码（最近签收在前），点击复制，可清空。 */
public class HistoryActivity extends Activity {

    private static final SimpleDateFormat SDF = new SimpleDateFormat("MM-dd HH:mm", Locale.getDefault());

    private HistoryStore store;
    private List<HistoryStore.HistoryItem> items = new ArrayList<>();
    private final HistoryAdapter adapter = new HistoryAdapter();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle(R.string.history_title);
        setContentView(R.layout.activity_history);

        store = new HistoryStore(this);
        ListView list = findViewById(R.id.list_history);
        list.setAdapter(adapter);
        list.setEmptyView(findViewById(R.id.empty_history));

        Button btnClear = findViewById(R.id.btn_clear_history);
        // 系统原生圆角：用 Outline 裁剪出 iOS 风格胶囊圆角，无需额外 drawable 资源
        btnClear.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(),
                        view.getHeight() / 2f);
            }
        });
        btnClear.setClipToOutline(true);
        btnClear.setOnClickListener(v -> confirmClear());
    }

    @Override
    protected void onResume() {
        super.onResume();
        reload();
    }

    private void reload() {
        items = store.reload();
        adapter.notifyDataSetChanged();
    }

    private void confirmClear() {
        int n = items.size();
        if (n == 0) {
            Toast.makeText(this, R.string.history_empty, Toast.LENGTH_SHORT).show();
            return;
        }
        new AlertDialog.Builder(this, R.style.Theme_RoundedDialog)
                .setTitle(R.string.history_clear_title)
                .setMessage(getString(R.string.history_clear_msg, n))
                .setPositiveButton(R.string.history_clear, (d, w) -> {
                    store.clear();
                    reload();
                    Toast.makeText(this, R.string.history_cleared, Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }

    private void copyCode(String code) {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("pickup_code", code));
            Toast.makeText(this, R.string.history_copied, Toast.LENGTH_SHORT).show();
        }
    }

    class HistoryAdapter extends BaseAdapter {
        @Override public int getCount() { return items.size(); }
        @Override public Object getItem(int p) { return items.get(p); }
        @Override public long getItemId(int p) { return p; }

        static class Holder {
            TextView code, remark, note, signed, added;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            View v = convertView;
            Holder h;
            if (v == null) {
                v = LayoutInflater.from(HistoryActivity.this)
                        .inflate(R.layout.item_history, parent, false);
                h = new Holder();
                h.code = v.findViewById(R.id.h_code);
                h.remark = v.findViewById(R.id.h_remark);
                h.note = v.findViewById(R.id.h_note);
                h.signed = v.findViewById(R.id.h_signed);
                h.added = v.findViewById(R.id.h_added);
                v.setTag(h);
            } else {
                h = (Holder) v.getTag();
            }

            final HistoryStore.HistoryItem it = items.get(position);
            h.code.setText(it.code);
            if (it.remark != null && !it.remark.isEmpty()) {
                h.remark.setVisibility(View.VISIBLE);
                h.remark.setText("（" + it.remark + "）");
            } else {
                h.remark.setVisibility(View.GONE);
            }
            h.note.setText(it.note == null || it.note.isEmpty()
                    ? getString(R.string.address_add_hint) : it.note);
            h.signed.setText(getString(R.string.history_signed_at,
                    it.signedAt > 0 ? SDF.format(new Date(it.signedAt)) : "--"));
            if (it.addedAt > 0) {
                h.added.setVisibility(View.VISIBLE);
                h.added.setText(getString(R.string.history_added_at, SDF.format(new Date(it.addedAt))));
            } else {
                h.added.setVisibility(View.GONE);
            }
            v.setOnClickListener(x -> copyCode(it.code));
            return v;
        }
    }
}
