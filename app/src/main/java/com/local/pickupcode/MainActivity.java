package com.local.pickupcode;

import android.app.Activity;
import android.view.MotionEvent;
import android.view.animation.Animation;
import android.view.animation.AnimationUtils;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ListView;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 取件码首页：
 * 顶部图标入口（粘贴 / 短信）；中部按取件点分组的紧凑圆角列表；
 * 每条右侧三点弹出菜单、最右空心圆点一下变对号即签收；底部一键签收全部。
 */
public class MainActivity extends Activity {

    private static final String PREF_CLIP = "auto_clip_pref";
    private static final String KEY_LAST_CLIP = "last_clip_text";
    private static final SimpleDateFormat SDF = new SimpleDateFormat("MM-dd HH:mm", Locale.getDefault());

    private static final int TYPE_HEADER = 0;
    private static final int TYPE_ITEM = 1;

    private CodeStore store;
    private HistoryStore historyStore;
    private List<CodeStore.CodeItem> codes = new ArrayList<>();
    private final List<Row> rows = new ArrayList<>();
    private ListView listCodes;
    private TextView tvCount;
    private Button btnSign;
    private final CodeAdapter adapter = new CodeAdapter();
    private SettingsStore settingsStore;

    /** 上滑手势阈值（像素）：超过则视为上滑 */
    private int swipeSlop;
    private Animation floatAnim;

    /** 列表显示行：分组头 or 取件码条目 */
    private static class Row {
        int type;
        String point;                 // header
        int count;                    // header
        CodeStore.CodeItem item;      // item
        static Row header(String p, int c) {
            Row r = new Row(); r.type = TYPE_HEADER; r.point = p; r.count = c; return r;
        }
        static Row item(CodeStore.CodeItem it) {
            Row r = new Row(); r.type = TYPE_ITEM; r.item = it; return r;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        String platform = getIntent().getStringExtra(JumpActivity.EXTRA_PLATFORM);
        if (JumpActivity.PLATFORM_PDD.equals(platform)) {
            jump(JumpActivity.PLATFORM_PDD);
            return;
        } else if (JumpActivity.PLATFORM_TAOBAO.equals(platform)) {
            jump(JumpActivity.PLATFORM_TAOBAO);
            return;
        }

        setContentView(R.layout.activity_main);
        store = new CodeStore(this);
        historyStore = new HistoryStore(this);

        findViewById(R.id.btn_history).setOnClickListener(v ->
                startActivity(new Intent(this, HistoryActivity.class)));
        findViewById(R.id.btn_express).setOnClickListener(v -> openExpress(false));
        findViewById(R.id.btn_paste).setOnClickListener(v ->
                startActivity(new Intent(this, PasteScanActivity.class)));
        findViewById(R.id.btn_sms_scan).setOnClickListener(v ->
                startActivity(new Intent(this, SmsScanActivity.class)));
        // 原加号位置改为设置入口
        findViewById(R.id.btn_add_code).setOnClickListener(v ->
                startActivity(new Intent(this, SettingsActivity.class)));

        // 按设置动态生成主页取件码入口按钮
        settingsStore = new SettingsStore(this);
        buildEntryButtons();

        setupSwipeArea();

        listCodes = findViewById(R.id.list_codes);
        tvCount = findViewById(R.id.tv_count);
        btnSign = findViewById(R.id.btn_sign);
        listCodes.setAdapter(adapter);
        listCodes.setEmptyView(findViewById(R.id.empty_codes));

        btnSign.setOnClickListener(v -> confirmSignAll());

        reload();
    }

    /** 按设置动态生成主页取件码入口按钮：
     *  1 个占满整行；2/3 个平分一行；4 个及以上两行、每行 2 个。 */
    private void buildEntryButtons() {
        LinearLayout container = findViewById(R.id.entry_container);
        if (container == null || settingsStore == null) return;
        container.removeAllViews();

        List<String> entries = settingsStore.getEntries();
        int n = entries.size();
        if (n == 0) return;

        // 每行按钮数：1 个→1；2/3 个→全部一行；4 个及以上→每行 2 个
        int perRow;
        if (n == 1) perRow = 1;
        else if (n <= 3) perRow = n;
        else perRow = 2;

        int index = 0;
        while (index < n) {
            int count = Math.min(perRow, n - index);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setLayoutParams(new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    (int) (64 * getResources().getDisplayMetrics().density)));
            if (index > 0) {
                LinearLayout.LayoutParams rp = (LinearLayout.LayoutParams) row.getLayoutParams();
                rp.topMargin = (int) (8 * getResources().getDisplayMetrics().density);
            }
            for (int j = 0; j < count; j++) {
                final String key = entries.get(index + j);
                Button b = makeEntryButton(key);
                LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(
                        0, LinearLayout.LayoutParams.MATCH_PARENT, 1f);
                if (j > 0) bp.leftMargin = (int) (6 * getResources().getDisplayMetrics().density);
                b.setLayoutParams(bp);
                b.setOnClickListener(v -> jump(key));
                row.addView(b);
            }
            container.addView(row);
            index += count;
        }
    }

    /** 创建单个取件码入口按钮（鸿蒙圆角、按平台配色） */
    private Button makeEntryButton(String key) {
        Button b = new Button(this);
        b.setTextSize(17);
        b.setTypeface(null, android.graphics.Typeface.BOLD);
        b.setTextColor(0xFFFFFFFF);
        b.setAllCaps(false);
        if (SettingsStore.ENTRY_PDD.equals(key)) {
            b.setText(R.string.btn_pdd);
            b.setBackgroundResource(R.drawable.bg_btn_red);
        } else if (SettingsStore.ENTRY_TAOBAO.equals(key)) {
            b.setText(R.string.btn_taobao);
            b.setBackgroundResource(R.drawable.bg_btn_orange);
        } else if (SettingsStore.ENTRY_CAINIAO.equals(key)) {
            b.setText(R.string.settings_entry_cainiao);
            b.setBackgroundResource(R.drawable.bg_btn_cainiao);
        } else if (SettingsStore.ENTRY_SHUNFENG.equals(key)) {
            b.setText("顺丰 取件码");
            b.setBackgroundResource(R.drawable.bg_btn_shunfeng);
        } else {
            b.setText(key);
            b.setBackgroundResource(R.drawable.bg_btn_accent);
        }
        return b;
    }

    /** 底部中间空白区：两个箭头持续上下浮动提示；上滑打开「查看待取」页 */
    private void setupSwipeArea() {
        View area = findViewById(R.id.swipe_area);
        if (area == null) return;

        swipeSlop = (int) (36 * getResources().getDisplayMetrics().density);
        floatAnim = AnimationUtils.loadAnimation(this, R.anim.swipe_hint_float);
        ImageView top = findViewById(R.id.swipe_arrow_top);
        ImageView bottom = findViewById(R.id.swipe_arrow_bottom);
        if (top != null) top.startAnimation(floatAnim);
        if (bottom != null) {
            // 两个箭头错开节奏，形成连续的上滑提示波纹
            Animation a2 = AnimationUtils.loadAnimation(this, R.anim.swipe_hint_float);
            a2.setStartOffset(450);
            bottom.startAnimation(a2);
        }

        area.setOnTouchListener((v, event) -> {
            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    motionStartY = event.getY();
                    v.setPressed(true);
                    return true;
                case MotionEvent.ACTION_UP:
                    v.setPressed(false);
                    float dy = event.getY() - motionStartY;
                    if (dy < -swipeSlop) {   // 手指向上滑动超过阈值 → 打开查看待取页
                        openExpress(true);
                        return true;
                    }
                    // 轻点也打开，避免手势不好触发
                    if (Math.abs(dy) < swipeSlop / 2f) {
                        openExpress(true);
                    }
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    v.setPressed(false);
                    return true;
                default:
                    return false;
            }
        });
    }

    private float motionStartY = 0f;

    /** 打开「查看待取」页。fromSwipe=true 表示底部上滑入口，false 表示顶部快递图标入口。 */
    private void openExpress(boolean fromSwipe) {
        Intent i = new Intent(this, ExpressActivity.class);
        boolean anim = settingsStore == null || settingsStore.isAnimEnabled();
        i.putExtra("anim", anim);
        i.putExtra("fromSwipe", fromSwipe);
        startActivity(i);
        if (anim) {
            // 开关开：无窗口转场，内容在纯白页内 duang 弹出
            overridePendingTransition(0, 0);
        } else if (fromSwipe) {
            // 关动效 + 上滑入口：从下往上滑入（底层主页保持静止）
            overridePendingTransition(R.anim.slide_in_bottom, R.anim.stay);
        }
        // 关动效 + 图标入口：不干预，系统默认右→左侧滑（与打开剪贴板页一致）
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (store == null) return;
        // 从设置页返回时按最新设置重建按钮布局
        buildEntryButtons();
        reload();
        autoImportClipboard();
    }

    private void autoImportClipboard() {
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm == null || !cm.hasPrimaryClip() || cm.getPrimaryClip().getItemCount() == 0) return;
            CharSequence seq = cm.getPrimaryClip().getItemAt(0).getText();
            if (seq == null) return;
            String text = seq.toString().trim();
            if (text.isEmpty()) return;

            SharedPreferences sp = getSharedPreferences(PREF_CLIP, MODE_PRIVATE);
            if (text.equals(sp.getString(KEY_LAST_CLIP, ""))) return;

            List<CodeStore.CodeItem> parsed = TextParser.parse(text);
            sp.edit().putString(KEY_LAST_CLIP, text).apply();
            if (parsed.isEmpty()) return;

            int added = store.addAll(parsed);
            if (added > 0) {
                clearClipboard();
                reload();
                String msg = getString(R.string.auto_clip_imported, added);
                if (added < parsed.size()) msg += "，" + (parsed.size() - added) + " 条重复已跳过";
                Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
            }
        } catch (Exception ignored) {
        }
    }

    private void clearClipboard() {
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("", ""));
        } catch (Exception ignored) {
        }
    }

    private void reload() {
        codes = store.reload();
        buildRows();
        adapter.notifyDataSetChanged();
        updateFooter();
    }

    /** 按取件点分组构建显示行：每组一个头 + 该组条目（组内已按取件码升序） */
    private void buildRows() {
        rows.clear();
        // 先按分组名归类，保留分组首次出现顺序
        Map<String, List<CodeStore.CodeItem>> groups = new LinkedHashMap<>();
        for (CodeStore.CodeItem it : codes) {
            String p = (it.point == null || it.point.isEmpty())
                    ? PickupPoint.detect(it.note) : it.point;
            List<CodeStore.CodeItem> g = groups.get(p);
            if (g == null) { g = new ArrayList<>(); groups.put(p, g); }
            g.add(it);
        }
        for (Map.Entry<String, List<CodeStore.CodeItem>> e : groups.entrySet()) {
            rows.add(Row.header(e.getKey(), e.getValue().size()));
            for (CodeStore.CodeItem it : e.getValue()) rows.add(Row.item(it));
        }
    }

    private void updateFooter() {
        tvCount.setText(getString(R.string.label_count, codes.size()));
    }

    /** 签收单条：圆圈变对号，删除该取件码并记入历史 */
    private void signOne(CodeStore.CodeItem it) {
        if (it == null) return;
        String code = it.code;
        historyStore.add(it);
        java.util.Set<String> key = new java.util.HashSet<>();
        key.add(CodeStore.normalize(code));
        store.removeByCodes(key);
        reload();
        Toast.makeText(this, getString(R.string.toast_signed, 1) + "：" + code,
                Toast.LENGTH_SHORT).show();
    }

    /** 一键签收全部：确认后清空所有取件码，并写入历史 */
    private void confirmSignAll() {
        int total = codes.size();
        if (total == 0) {
            Toast.makeText(this, R.string.hint_no_codes, Toast.LENGTH_SHORT).show();
            return;
        }
        new AlertDialog.Builder(this, R.style.Theme_RoundedDialog)
                .setTitle(R.string.confirm_sign_all_title)
                .setMessage(getString(R.string.confirm_sign_all_msg, total))
                .setPositiveButton(R.string.btn_sign_all, (d, w) -> {
                    List<CodeStore.CodeItem> signed = new ArrayList<>(codes);
                    historyStore.addAll(signed);
                    int n = store.clear();
                    reload();
                    Toast.makeText(this, getString(R.string.toast_signed, n), Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }

    private void showAddDialog() {
        View v = LayoutInflater.from(this).inflate(R.layout.dialog_add_code, null);
        EditText seg1 = v.findViewById(R.id.code_seg1);
        EditText seg2 = v.findViewById(R.id.code_seg2);
        EditText seg3 = v.findViewById(R.id.code_seg3);
        EditText etNote = v.findViewById(R.id.input_note);

        seg1.addTextChangedListener(new JumpWatcher(seg2, 3));
        seg2.addTextChangedListener(new JumpWatcher(seg3, 2));
        seg1.setOnEditorActionListener(new NextAction(seg2));
        seg2.setOnEditorActionListener(new NextAction(seg3));
        seg3.setOnEditorActionListener(new NextAction(null));

        AlertDialog dialog = new AlertDialog.Builder(this, R.style.Theme_RoundedDialog)
                .setTitle(R.string.dialog_add_code_title)
                .setView(v)
                .setPositiveButton(R.string.btn_add, null)
                .setNegativeButton(R.string.btn_cancel, null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(btn -> {
                    String s1 = seg1.getText().toString().trim();
                    String s2 = seg2.getText().toString().trim();
                    String s3 = seg3.getText().toString().trim();
                    if (s1.isEmpty() && s2.isEmpty() && s3.isEmpty()) {
                        Toast.makeText(this, R.string.toast_code_empty, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    String code = joinCode(s1, s2, s3);
                    boolean added = store.add(code, etNote.getText().toString().trim());
                    reload();
                    Toast.makeText(this, added ? R.string.toast_code_added
                            : R.string.toast_code_dup, Toast.LENGTH_SHORT).show();
                    dialog.dismiss();
                }));
        dialog.show();
        seg1.requestFocus();
    }

    private static String joinCode(String s1, String s2, String s3) {
        StringBuilder sb = new StringBuilder();
        if (!s1.isEmpty()) sb.append(s1);
        if (!s2.isEmpty()) { if (sb.length() > 0) sb.append("-"); sb.append(s2); }
        if (!s3.isEmpty()) { if (sb.length() > 0) sb.append("-"); sb.append(s3); }
        return sb.toString();
    }

    private static class JumpWatcher implements TextWatcher {
        private final EditText next;
        private final int max;
        JumpWatcher(EditText next, int max) { this.next = next; this.max = max; }
        @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
        @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
        @Override public void afterTextChanged(Editable s) {
            if (s.length() >= max && next != null) next.requestFocus();
        }
    }

    private static class NextAction implements TextView.OnEditorActionListener {
        private final EditText next;
        NextAction(EditText next) { this.next = next; }
        @Override public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
            if (next != null) { next.requestFocus(); return true; }
            return false;
        }
    }

    private void copyCode(String code) {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("pickup_code", code));
            Toast.makeText(this, R.string.toast_code_copied, Toast.LENGTH_SHORT).show();
        }
    }

    /** 单行文本编辑弹窗：isRemark=true 改备注，false 改地址 */
    private void showEditDialog(int titleRes, int hintRes, String current,
                                String code, boolean isRemark, int savedMsgRes) {
        EditText et = new EditText(this);
        et.setHint(hintRes);
        et.setText(current == null ? "" : current);
        et.setSelection(et.getText().length());
        et.setSingleLine(true);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        et.setPadding(pad, pad, pad, pad);
        new AlertDialog.Builder(this, R.style.Theme_RoundedDialog)
                .setTitle(titleRes)
                .setView(et)
                .setPositiveButton(R.string.btn_save, (d, w) -> {
                    String val = et.getText().toString().trim();
                    if (isRemark) store.updateRemark(code, val);
                    else store.updateNote(code, val);
                    reload();
                    Toast.makeText(this, savedMsgRes, Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }

    /** 编辑取件点分组名 */
    private void showEditPointDialog(String oldPoint) {
        EditText et = new EditText(this);
        et.setHint(R.string.edit_point_hint);
        et.setText(oldPoint);
        et.setSelection(et.getText().length());
        et.setSingleLine(true);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        et.setPadding(pad, pad, pad, pad);
        new AlertDialog.Builder(this, R.style.Theme_RoundedDialog)
                .setTitle(R.string.dialog_edit_point_title)
                .setView(et)
                .setPositiveButton(R.string.btn_save, (d, w) -> {
                    String val = et.getText().toString().trim();
                    if (val.isEmpty()) return;
                    if (!val.equals(oldPoint)) {
                        store.renamePoint(oldPoint, val);
                        reload();
                        Toast.makeText(this, R.string.edit_point_saved, Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }

    /** 三点菜单：锚定在按钮附近弹出（PopupMenu），菜单项沿用原有逻辑 */
    private void showMoreMenu(View anchor, CodeStore.CodeItem it) {
        PopupMenu pm = new PopupMenu(this, anchor);
        pm.getMenuInflater().inflate(R.menu.menu_code_actions, pm.getMenu());
        pm.setOnMenuItemClickListener(item -> {
            int id = item.getItemId();
            if (id == R.id.action_edit_remark) {
                showEditDialog(R.string.dialog_edit_remark_title, R.string.edit_remark_hint,
                        it.remark, it.code, true, R.string.edit_remark_saved);
                return true;
            } else if (id == R.id.action_edit_address) {
                showEditDialog(R.string.dialog_edit_address_title, R.string.edit_address_hint,
                        it.note, it.code, false, R.string.edit_address_saved);
                return true;
            } else if (id == R.id.action_copy) {
                copyCode(it.code);
                return true;
            } else if (id == R.id.action_delete) {
                signOne(it);
                return true;
            }
            return false;
        });
        pm.show();
    }

    private void jump(String platform) {
        Intent intent = new Intent(this, JumpActivity.class);
        intent.putExtra(JumpActivity.EXTRA_PLATFORM, platform);
        startActivity(intent);
    }

    class CodeAdapter extends BaseAdapter {
        @Override public int getCount() { return rows.size(); }
        @Override public Object getItem(int position) { return rows.get(position); }
        @Override public long getItemId(int position) { return position; }
        @Override public int getViewTypeCount() { return 2; }
        @Override public int getItemViewType(int position) { return rows.get(position).type; }
        @Override public boolean isEnabled(int position) { return rows.get(position).type == TYPE_ITEM; }

        static class ItemHolder {
            TextView code, remark, note;
            CheckBox done;
            ImageButton more;
            View touch;
        }

        static class HeaderHolder {
            TextView name, count;
            View touch;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            Row row = rows.get(position);
            if (row.type == TYPE_HEADER) {
                View view = convertView;
                HeaderHolder hh;
                if (view == null || !(view.getTag() instanceof HeaderHolder)) {
                    view = LayoutInflater.from(MainActivity.this)
                            .inflate(R.layout.item_group_header, parent, false);
                    hh = new HeaderHolder();
                    hh.name = view.findViewById(R.id.group_name);
                    hh.count = view.findViewById(R.id.group_count);
                    hh.touch = view.findViewById(R.id.group_title_touch);
                    view.setTag(hh);
                } else {
                    hh = (HeaderHolder) view.getTag();
                }
                final String point = row.point;
                hh.name.setText(point);
                hh.count.setText(getString(R.string.label_count, row.count));
                hh.touch.setOnClickListener(v -> showEditPointDialog(point));
                return view;
            }

            // TYPE_ITEM
            View view = convertView;
            ItemHolder h;
            if (view == null || !(view.getTag() instanceof ItemHolder)) {
                view = LayoutInflater.from(MainActivity.this)
                        .inflate(R.layout.item_code, parent, false);
                h = new ItemHolder();
                h.code = view.findViewById(R.id.code_value);
                h.remark = view.findViewById(R.id.code_remark);
                h.note = view.findViewById(R.id.code_note);
                h.done = view.findViewById(R.id.cb_item);
                h.more = view.findViewById(R.id.btn_more);
                h.touch = view.findViewById(R.id.code_touch);
                view.setTag(h);
            } else {
                h = (ItemHolder) view.getTag();
            }

            final CodeStore.CodeItem it = row.item;
            h.code.setText(it.code);
            if (it.remark != null && !it.remark.isEmpty()) {
                h.remark.setVisibility(View.VISIBLE);
                h.remark.setText("（" + it.remark + "）");
            } else {
                h.remark.setVisibility(View.GONE);
            }
            String addr = (it.note == null || it.note.isEmpty())
                    ? getString(R.string.address_add_hint) : it.note;
            if (it.addedAt > 0) addr = addr + "    " + SDF.format(new Date(it.addedAt));
            h.note.setText(addr);

            // 圆圈点一下变对号的同时签收删除；整行复制；三点弹锚定菜单
            h.done.setOnCheckedChangeListener(null);
            h.done.setChecked(false);
            h.done.setOnCheckedChangeListener((button, isChecked) -> {
                if (isChecked) signOne(it);
            });
            h.touch.setOnClickListener(v -> copyCode(it.code));
            h.more.setOnClickListener(v -> showMoreMenu(v, it));
            return view;
        }
    }
}
