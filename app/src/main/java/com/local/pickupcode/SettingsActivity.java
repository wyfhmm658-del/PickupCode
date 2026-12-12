package com.local.pickupcode;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.Switch;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/** 应用设置：弹出动画开关 + 主页取件码入口多选 */
public class SettingsActivity extends Activity {

    private SettingsStore store;
    private Switch switchAnim;
    private CheckBox cbPdd, cbTaobao, cbCainiao, cbShunfeng;
    private boolean restoringState = true; // 载入已保存状态时抑制勾选回调，避免误弹窗

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle(R.string.settings_title);
        setContentView(R.layout.activity_settings);

        store = new SettingsStore(this);
        switchAnim = findViewById(R.id.switch_anim);
        cbPdd = findViewById(R.id.cb_pdd);
        cbTaobao = findViewById(R.id.cb_taobao);
        cbCainiao = findViewById(R.id.cb_cainiao);
        cbShunfeng = findViewById(R.id.cb_shunfeng);

        // 载入已保存状态
        switchAnim.setChecked(store.isAnimEnabled());
        List<String> entries = store.getEntries();
        cbPdd.setChecked(entries.contains(SettingsStore.ENTRY_PDD));
        cbTaobao.setChecked(entries.contains(SettingsStore.ENTRY_TAOBAO));
        cbCainiao.setChecked(entries.contains(SettingsStore.ENTRY_CAINIAO));
        cbShunfeng.setChecked(entries.contains(SettingsStore.ENTRY_SHUNFENG));

        // 保证至少选中一个：取消最后一个时阻止；用户主动勾选顺丰时弹出说明
        CompoundButton.OnCheckedChangeListener guard = (button, isChecked) -> {
            if (restoringState) return;
            if (!cbPdd.isChecked() && !cbTaobao.isChecked()
                    && !cbCainiao.isChecked() && !cbShunfeng.isChecked()) {
                restoringState = true;
                button.setChecked(true);
                restoringState = false;
                Toast.makeText(this, R.string.settings_at_least_one, Toast.LENGTH_SHORT).show();
                return;
            }
            // 仅当用户主动勾选顺丰、且不在免打扰期时弹窗
            if (button == cbShunfeng && isChecked && store.shouldShowShunfengTip()) {
                showShunfengTipDialog();
            }
        };
        cbPdd.setOnCheckedChangeListener(guard);
        cbTaobao.setOnCheckedChangeListener(guard);
        cbCainiao.setOnCheckedChangeListener(guard);
        cbShunfeng.setOnCheckedChangeListener(guard);
        restoringState = false; // 载入完成，之后才响应用户勾选

        findViewById(R.id.btn_back).setOnClickListener(v -> finish());
        findViewById(R.id.btn_save).setOnClickListener(v -> {
            store.setAnimEnabled(switchAnim.isChecked());
            List<String> picked = new ArrayList<>();
            if (cbPdd.isChecked()) picked.add(SettingsStore.ENTRY_PDD);
            if (cbTaobao.isChecked()) picked.add(SettingsStore.ENTRY_TAOBAO);
            if (cbCainiao.isChecked()) picked.add(SettingsStore.ENTRY_CAINIAO);
            if (cbShunfeng.isChecked()) picked.add(SettingsStore.ENTRY_SHUNFENG);
            store.setEntries(picked);
            Toast.makeText(this, R.string.settings_saved, Toast.LENGTH_SHORT).show();
            finish();
        });
    }

    /** 用户首次勾选顺丰时弹出说明：鸿蒙圆角弹窗 + 互斥的免打扰选项 */
    private void showShunfengTipDialog() {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_shunfeng_tip, null);
        CheckBox cb7 = view.findViewById(R.id.cb_tip_7days);
        CheckBox cbForever = view.findViewById(R.id.cb_tip_forever);

        // 两个选项互斥
        cb7.setOnCheckedChangeListener((b, checked) -> {
            if (checked) cbForever.setChecked(false);
        });
        cbForever.setOnCheckedChangeListener((b, checked) -> {
            if (checked) cb7.setChecked(false);
        });

        AlertDialog dialog = new AlertDialog.Builder(this, R.style.Theme_HarmonyDialog)
                .setView(view)
                .setCancelable(false)
                .create();
        view.findViewById(R.id.btn_tip_ok).setOnClickListener(v -> {
            if (cbForever.isChecked()) {
                store.disableShunfengTipForever();
            } else if (cb7.isChecked()) {
                store.snoozeShunfengTip7Days();
            } else {
                store.resetShunfengTip();
            }
            dialog.dismiss();
        });
        dialog.show();
    }
}
