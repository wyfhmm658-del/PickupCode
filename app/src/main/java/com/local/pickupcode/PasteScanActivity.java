package com.local.pickupcode;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/**
 * 粘贴文本识别页：粘贴取件文本 → 本地正则识别（离线、零成本）
 * → 勾选结果 → 导入「我的取件码」。
 */
public class PasteScanActivity extends Activity {

    private CodeStore store;
    private EditText inputText;
    private Button btnLocal, btnImport;
    private ListView listResult;
    private List<CodeStore.CodeItem> results = new ArrayList<>();
    private boolean[] checked = new boolean[0];
    private ResultAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle(R.string.paste_title);
        setContentView(R.layout.activity_paste_scan);

        store = new CodeStore(this);

        inputText = findViewById(R.id.input_text);
        btnLocal = findViewById(R.id.btn_local);
        btnImport = findViewById(R.id.btn_import);
        listResult = findViewById(R.id.list_result);

        adapter = new ResultAdapter(new ResultAdapter.DataProvider() {
            @Override public List<CodeStore.CodeItem> items() { return results; }
            @Override public boolean[] checked() { return checked; }
            @Override public String emptyNoteHint() { return "（无地点）"; }
        });
        listResult.setAdapter(adapter);

        // 自动读取剪贴板，省去手动长按粘贴
        String clip = readClipboard();
        if (!clip.isEmpty() && inputText.getText().length() == 0) inputText.setText(clip);

        btnLocal.setOnClickListener(v -> doLocal());
        btnImport.setOnClickListener(v -> importSelected());
        findViewById(R.id.btn_add_manual).setOnClickListener(v -> showAddDialog());
    }

    /** 鸿蒙圆角风格：手动添加取件码弹窗 */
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

        AlertDialog dialog = new AlertDialog.Builder(this, R.style.Theme_HarmonyDialog)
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
                    Toast.makeText(this, added ? R.string.toast_code_added
                            : R.string.toast_code_dup, Toast.LENGTH_SHORT).show();
                    if (added) {
                        seg1.setText(""); seg2.setText(""); seg3.setText(""); etNote.setText("");
                        seg1.requestFocus();
                    }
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

    /** 本地识别：TextParser 正则，立即返回 */
    private void doLocal() {
        String text = inputText.getText().toString().trim();
        if (text.isEmpty()) {
            Toast.makeText(this, R.string.paste_empty, Toast.LENGTH_SHORT).show();
            return;
        }
        results = TextParser.parse(text);
        checked = new boolean[results.size()];
        for (int i = 0; i < results.size(); i++) checked[i] = true;
        adapter.notifyDataSetChanged();
        if (results.isEmpty()) {
            Toast.makeText(this, R.string.paste_local_none, Toast.LENGTH_LONG).show();
        } else {
            Toast.makeText(this, getString(R.string.paste_local_done) + "：" + results.size() + " 条",
                    Toast.LENGTH_SHORT).show();
        }
    }

    private void importSelected() {
        List<CodeStore.CodeItem> picked = new ArrayList<>();
        for (int i = 0; i < results.size(); i++) {
            if (checked[i]) picked.add(results.get(i));
        }
        if (picked.isEmpty()) {
            Toast.makeText(this, R.string.paste_no_select, Toast.LENGTH_SHORT).show();
            return;
        }
        int added = store.addAll(picked);
        if (added == 0) {
            Toast.makeText(this, R.string.toast_all_dup, Toast.LENGTH_SHORT).show();
            return;
        }
        String msg = getString(R.string.paste_imported, added);
        if (added < picked.size()) msg += "，" + (picked.size() - added) + " 条重复已跳过";
        Toast.makeText(this, msg + "，可继续粘贴下一条", Toast.LENGTH_SHORT).show();

        // 导入成功后清空已粘贴文本与剪贴板，方便直接粘贴下一条
        inputText.setText("");
        clearClipboard();
        results.clear();
        checked = new boolean[0];
        adapter.notifyDataSetChanged();
    }

    private String readClipboard() {
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip().getItemCount() > 0) {
                CharSequence seq = cm.getPrimaryClip().getItemAt(0).getText();
                if (seq != null) return seq.toString();
            }
        } catch (Exception ignored) {
        }
        return "";
    }

    /** 清空剪贴板，避免返回首页时又被自动填入上一条旧短信 */
    private void clearClipboard() {
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(android.content.ClipData.newPlainText("", ""));
        } catch (Exception ignored) {
        }
    }
}
