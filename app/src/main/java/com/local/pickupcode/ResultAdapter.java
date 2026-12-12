package com.local.pickupcode;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.CheckBox;
import android.widget.TextView;

import java.util.List;

/**
 * 识别结果列表适配器：粘贴识别页展示本地识别结果（勾选框 + 取件码 + 备注）。
 */
class ResultAdapter extends BaseAdapter {

    interface DataProvider {
        List<CodeStore.CodeItem> items();
        boolean[] checked();
        String emptyNoteHint();
    }

    private final DataProvider data;

    ResultAdapter(DataProvider data) {
        this.data = data;
    }

    @Override public int getCount() {
        List<CodeStore.CodeItem> items = data.items();
        return items == null ? 0 : items.size();
    }

    @Override public Object getItem(int p) { return data.items().get(p); }
    @Override public long getItemId(int p) { return p; }

    static class Holder {
        CheckBox cb;
        TextView code, note;
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        View view = convertView;
        Holder h;
        if (view == null) {
            view = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_ai_result, parent, false);
            h = new Holder();
            h.cb = view.findViewById(R.id.cb_select);
            h.code = view.findViewById(R.id.tv_code);
            h.note = view.findViewById(R.id.tv_note);
            view.setTag(h);
        } else {
            h = (Holder) view.getTag();
        }

        final int pos = position;
        CodeStore.CodeItem it = data.items().get(position);
        h.code.setText(it.code);
        h.note.setText(it.note == null || it.note.isEmpty()
                ? data.emptyNoteHint() : it.note);

        h.cb.setOnCheckedChangeListener(null);
        h.cb.setChecked(data.checked()[position]);
        h.cb.setOnCheckedChangeListener((btn, isChecked) -> data.checked()[pos] = isChecked);
        return view;
    }
}
