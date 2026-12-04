package com.xiaozhang;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.widget.EditText;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class SettingsActivity extends Activity {

    private EditText etIncome, etPayday, etSaving, etFixed, etSaved;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        etIncome = findViewById(R.id.etIncome);
        etPayday = findViewById(R.id.etPayday);
        etSaving = findViewById(R.id.etSaving);
        etFixed = findViewById(R.id.etFixed);
        etSaved = findViewById(R.id.etSaved);

        Store st = new Store(this);
        if (st.income() > 0) etIncome.setText(Budget.yuan(st.income()));
        etPayday.setText(String.valueOf(st.payday()));
        if (st.saving() > 0) etSaving.setText(Budget.yuan(st.saving()));
        etFixed.setText(st.fixedText());
        etSaved.setText(Budget.yuan(st.saved()));

        findViewById(R.id.btnSave).setOnClickListener(v -> save());
        findViewById(R.id.btnClear).setOnClickListener(v -> {
            new AlertDialog.Builder(this)
                    .setTitle("清空所有记录？")
                    .setMessage("设置会保留，只删账单记录。不可恢复。")
                    .setPositiveButton("清空", (d, w) -> {
                        new Store(this).clearBills();
                        finish();
                    })
                    .setNegativeButton("取消", null)
                    .show();
        });
    }

    private long toCents(EditText et) {
        try {
            double v = Double.parseDouble(et.getText().toString().trim());
            if (v < 0) return 0;
            return Math.round(v * 100);
        } catch (Exception e) {
            return 0;
        }
    }

    /** 固定支出每行「名称 金额」 */
    private long sumFixed(String text) {
        long sum = 0;
        Pattern p = Pattern.compile("^(.*?)[\\s:：]+([0-9.]+)\\s*$");
        for (String line : text.split("\n")) {
            String t = line.trim();
            if (t.isEmpty()) continue;
            Matcher m = p.matcher(t);
            if (m.find()) {
                try {
                    sum += Math.round(Double.parseDouble(m.group(2)) * 100);
                } catch (Exception ignored) {
                }
            }
        }
        return sum;
    }

    private void save() {
        long income = toCents(etIncome);
        int payday = 10;
        try {
            payday = Integer.parseInt(etPayday.getText().toString().trim());
        } catch (Exception ignored) {
        }
        if (payday < 1) payday = 1;
        if (payday > 31) payday = 31;

        String fixedText = etFixed.getText().toString();
        Store st = new Store(this);
        st.saveSettings(income, payday, sumFixed(fixedText), toCents(etSaving), fixedText);
        st.setSaved(toCents(etSaved));   // 直接覆盖成填写的实际存款
        finish();
    }
}
