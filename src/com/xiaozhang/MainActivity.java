package com.xiaozhang;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;

import java.util.Collections;
import java.util.Comparator;
import java.util.List;

public class MainActivity extends Activity {

    private TextView tvPeriod, tvBig, tvSub, tvSaved, tvDiag, tvPending;
    private LinearLayout listRecent;
    private Button btnPerm;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        tvPeriod = findViewById(R.id.tvPeriod);
        tvBig = findViewById(R.id.tvBig);
        tvSub = findViewById(R.id.tvSub);
        tvSaved = findViewById(R.id.tvSaved);
        tvDiag = findViewById(R.id.tvDiag);
        tvPending = findViewById(R.id.tvPending);
        listRecent = findViewById(R.id.listRecent);
        btnPerm = findViewById(R.id.btnPerm);

        Notify.ensureChannel(this);
        Notify.scheduleDaily(this);

        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
        }

        findViewById(R.id.btnAdd).setOnClickListener(v ->
                new AlertDialog.Builder(this)
                        .setTitle("记一笔")
                        .setItems(new String[]{"支出", "收入"}, (d, w) -> {
                            if (w == 0) showAddDialog();
                            else showIncomeInput();
                        })
                        .show());

        // 长按大数字 → 查看最近抓到的通知原文（校准用）
        tvBig.setOnLongClickListener(v -> {
            new AlertDialog.Builder(this)
                    .setTitle("最近抓到的通知")
                    .setMessage(new Store(this).debugLog())
                    .setPositiveButton("知道了", null)
                    .show();
            return true;
        });
        btnPerm.setOnClickListener(v -> openListenerSettings());
        findViewById(R.id.btnSettings).setOnClickListener(v ->
                startActivity(new Intent(this, SettingsActivity.class)));

        tvPending.setOnClickListener(v -> showPendingDialog());

        // 点「已存」→ 直接去设置里改数字
        tvSaved.setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));

        // 长按「已存」→ 手动存入 / 清零
        tvSaved.setOnLongClickListener(v -> {
            Store st = new Store(this);
            String[] items = {"手动存入一笔", "清空已存"};
            new AlertDialog.Builder(this)
                    .setTitle("已存 " + Budget.yuan(st.saved()) + " 元")
                    .setItems(items, (d, w) -> {
                        if (w == 0) showSaveInDialog();
                        else {
                            st.setSaved(0);
                            refresh();
                        }
                    })
                    .setNegativeButton("取消", null)
                    .show();
            return true;
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        Settle.run(new Store(this), System.currentTimeMillis());
        refresh();
    }

    /** 相对时间，判断监听是不是还活着 */
    private String ago(long ts) {
        if (ts <= 0) return "还没有过";
        long d = System.currentTimeMillis() - ts;
        if (d < 0) d = 0;
        long min = d / 60000;
        if (min < 1) return "刚刚";
        if (min < 60) return min + " 分钟前";
        long h = min / 60;
        if (h < 24) return h + " 小时前";
        return (h / 24) + " 天前";
    }

    private boolean listenerEnabled() {
        String flat = Settings.Secure.getString(getContentResolver(), "enabled_notification_listeners");
        return flat != null && flat.contains(getPackageName());
    }

    private void openListenerSettings() {
        try {
            startActivity(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"));
        } catch (Exception e) {
            startActivity(new Intent(Settings.ACTION_SETTINGS));
        }
    }

    private void refresh() {
        Store st = new Store(this);
        long now = System.currentTimeMillis();
        long[] p = Budget.period(st.payday(), now);
        long disp = st.effectiveDisp();

        List<JSONObject> list = st.inPeriod(p);
        long spent = 0, planned = 0, todaySpent = 0;
        for (JSONObject o : list) {
            long amt = o.optLong("amt");
            if (o.optBoolean("plan")) planned += amt;
            else spent += amt;
            if (o.optString("d").equals(Budget.ymd(now))) todaySpent += amt;
        }
        int left = Budget.daysLeft(p[1], now);
        long allowance = (disp - spent) / left;

        tvPeriod.setText(Budget.ymd(p[0]) + " 至 " + Budget.ymd(p[1]) + "　剩 " + left + " 天");
        tvBig.setText(Budget.yuan(allowance));
        tvBig.setTextColor(allowance < 0 ? Color.parseColor("#FF453A") : Color.WHITE);

        int pct = disp > 0 ? (int) Math.round(spent * 100.0 / disp) : 0;
        long pending = disp - spent;
        String sub = "本期已花 " + Budget.yuan(spent) + " / 可支配 " + Budget.yuan(disp) + " 元（" + pct + "%）\n"
                + "今天已花 " + Budget.yuan(todaySpent) + " 元"
                + (pending > 0 ? "\n本周期还剩 " + Budget.yuan(pending) + " 元，下个发薪日结入已存" : "")
                + (planned > 0 ? "\n另有计划支出 " + Budget.yuan(planned) + " 元" : "");
        tvSub.setText(sub);
        tvSaved.setText("已存 " + Budget.yuan(st.saved()) + " 元");

        String on = listenerEnabled() ? "监听已开" : "监听已关";
        tvDiag.setText(on + " · 最后一次收到通知：" + ago(st.lastCapture()));

        org.json.JSONArray pend = st.pendingIncomes();
        if (pend.length() > 0) {
            long sum = 0;
            for (int i = 0; i < pend.length(); i++) {
                org.json.JSONObject o = pend.optJSONObject(i);
                if (o != null) sum += o.optLong("amt");
            }
            tvPending.setText("待确认收入 " + pend.length() + " 笔 · 共 " + Budget.yuan(sum) + " 元（点我处理）");
            tvPending.setVisibility(View.VISIBLE);
        } else {
            tvPending.setVisibility(View.GONE);
        }

        btnPerm.setText(listenerEnabled() ? "自动读取已开启 ✓" : "开启自动读取（通知权限）");
        btnPerm.setEnabled(!listenerEnabled());

        renderRecent(list);
    }

    private void renderRecent(List<JSONObject> list) {
        listRecent.removeAllViews();
        if (list.isEmpty()) {
            TextView t = new TextView(this);
            t.setText("还没有记录。开着自动读取，下一次付款就会自动进来。");
            t.setTextColor(Color.parseColor("#8E8E93"));
            t.setTextSize(12);
            listRecent.addView(t);
            return;
        }

        Collections.sort(list, new Comparator<JSONObject>() {
            @Override
            public int compare(JSONObject a, JSONObject b) {
                return Long.compare(b.optLong("ts"), a.optLong("ts"));
            }
        });

        int count = Math.min(list.size(), 8);
        for (int i = 0; i < count; i++) {
            JSONObject o = list.get(i);
            String d = o.optString("d");
            String note = o.optString("note");
            long amt = o.optLong("amt");
            boolean plan = o.optBoolean("plan");

            TextView t = new TextView(this);
            String line = d.substring(5) + "　" + (note.isEmpty() ? "支付" : note)
                    + (plan ? "（计划）" : "") + "　" + (amt < 0 ? "+" : "-") + Budget.yuan(Math.abs(amt));
            t.setText(line);
            t.setTextSize(13);
            t.setTextColor(Color.parseColor("#111111"));
            t.setPadding(0, 10, 0, 10);

            long ts = o.optLong("ts");
            t.setOnLongClickListener(v -> {
                String[] items = {
                        "删除这条",
                        plan ? "取消「计划支出」标记（计入日额度）" : "标为计划支出（不计入日额度）"
                };
                new AlertDialog.Builder(this)
                        .setTitle(line)
                        .setItems(items, (dd, ww) -> {
                            Store st = new Store(this);
                            if (ww == 0) st.removeBill(ts);
                            else st.setPlan(ts, !plan);
                            refresh();
                        })
                        .setNegativeButton("取消", null)
                        .show();
                return true;
            });
            listRecent.addView(t);
        }
    }

    private void showAddDialog() {
        EditText et = new EditText(this);
        et.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        et.setHint("例如 23.5");

        new AlertDialog.Builder(this)
                .setTitle("补记一笔（元）")
                .setView(et)
                .setPositiveButton("记下", (d, w) -> {
                    long cents = 0;
                    try {
                        cents = Math.round(Double.parseDouble(et.getText().toString()) * 100);
                    } catch (Exception ignored) {
                    }
                    if (cents <= 0) return;
                    Store st = new Store(this);
                    long now = System.currentTimeMillis();
                    st.addBill(Budget.ymd(now), now, cents, "手动补记", false);
                    refresh();
                    Alert.check(MainActivity.this, st, now);
                })
                .setNegativeButton("取消", null)
                .show();
    }

    /** 待确认收款：逐笔决定去哪，避免 AA 还款、借款把额度吹高 */
    private void showPendingDialog() {
        Store st = new Store(this);
        org.json.JSONArray arr = st.pendingIncomes();
        if (arr.length() == 0) {
            refresh();
            return;
        }
        String[] labels = new String[arr.length()];
        for (int i = 0; i < arr.length(); i++) {
            org.json.JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            String d = Budget.ymd(o.optLong("ts"));
            String note = o.optString("note");
            labels[i] = d.substring(5) + "　" + note + "　+" + Budget.yuan(o.optLong("amt"))
                    + (note.contains("汇总") ? "　【累计，别整笔记】" : "");
        }
        new AlertDialog.Builder(this)
                .setTitle("这是一笔什么钱？")
                .setItems(labels, (d, w) -> askOne(arr.optJSONObject(w)))
                .setPositiveButton("全部进已存", (d, w) -> applyAll(arr, 0))
                .setNeutralButton("全部计入额度", (d, w) -> applyAll(arr, 1))
                .setNegativeButton("稍后再说", null)
                .show();
    }

    /** 单笔：计入额度 / 进已存 / 忽略 */
    private void askOne(org.json.JSONObject o) {
        if (o == null) return;
        if (o.optString("note").contains("汇总")) {
            askDigest(o);
            return;
        }
        long ts = o.optLong("ts");
        long cents = o.optLong("amt");
        String[] items = {"这是真收入 → 计入本期可花额度", "这是真收入 → 存进已存", "资金回流（AA/借款/退款）→ 忽略"};
        new AlertDialog.Builder(this)
                .setTitle("+" + Budget.yuan(cents) + " 元")
                .setItems(items, (d, w) -> {
                    Store st = new Store(this);
                    if (w == 0) st.addExtraIncome(cents);
                    else if (w == 1) st.addSaved(cents);
                    st.removePendingIncome(ts);
                    refresh();
                    if (st.pendingIncomes().length() > 0) showPendingDialog();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    /** 汇总通知：整体不能记，只能补记漏掉的差额 */
    private void askDigest(org.json.JSONObject o) {
        long ts = o.optLong("ts");
        String[] items = {
                "这是累计总额 → 忽略，不重复记",
                "补记漏掉的部分（转账这类没单笔通知的）"
        };
        new AlertDialog.Builder(this)
                .setTitle("汇总 +" + Budget.yuan(o.optLong("amt")) + " 元")
                .setMessage("微信把一段时间的入账合计推过来了。整笔记会重复，只能补差额。")
                .setItems(items, (d, w) -> {
                    Store st = new Store(this);
                    st.removePendingIncome(ts);
                    refresh();
                    if (w == 1) showIncomeInput();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    /** 手动补记一笔收入 */
    private void showIncomeInput() {
        EditText et = new EditText(this);
        et.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        et.setHint("漏掉的那部分金额，例如 120");
        new AlertDialog.Builder(this)
                .setTitle("补记一笔收入（元）")
                .setView(et)
                .setPositiveButton("下一步", (d, w) -> {
                    long cents = 0;
                    try {
                        cents = Math.round(Double.parseDouble(et.getText().toString().trim()) * 100);
                    } catch (Exception ignored) {
                    }
                    if (cents <= 0) return;
                    try {
                        org.json.JSONObject o = new org.json.JSONObject();
                        o.put("ts", System.currentTimeMillis());
                        o.put("amt", cents);
                        o.put("note", "补记收入");
                        askOne(o);
                    } catch (Exception ignored) {
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void applyAll(org.json.JSONArray arr, int mode) {
        Store st = new Store(this);
        for (int i = 0; i < arr.length(); i++) {
            org.json.JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            long cents = o.optLong("amt");
            if (mode == 0) st.addSaved(cents);
            else st.addExtraIncome(cents);
            st.removePendingIncome(o.optLong("ts"));
        }
        refresh();
    }

    /** 手动存入已存 */
    private void showSaveInDialog() {
        EditText et = new EditText(this);
        et.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        et.setHint("例如 100");

        new AlertDialog.Builder(this)
                .setTitle("存入已存（元）")
                .setView(et)
                .setPositiveButton("存入", (d, w) -> {
                    long cents = 0;
                    try {
                        cents = Math.round(Double.parseDouble(et.getText().toString()) * 100);
                    } catch (Exception ignored) {
                    }
                    if (cents <= 0) return;
                    new Store(this).addSaved(cents);
                    refresh();
                })
                .setNegativeButton("取消", null)
                .show();
    }
}
