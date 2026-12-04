package com.xiaozhang;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public class Store {
    private final SharedPreferences sp;

    public Store(Context c) {
        sp = c.getApplicationContext().getSharedPreferences("xiao", Context.MODE_PRIVATE);
    }

    public long income() { return sp.getLong("income", 0); }
    public int payday() { return sp.getInt("payday", 10); }
    public long fixed() { return sp.getLong("fixed", 0); }
    public long saving() { return sp.getLong("saving", 0); }
    public String fixedText() { return sp.getString("fixedText", ""); }

    /** 已存（分）：手动存入 + 每月结余 */
    public long saved() { return sp.getLong("saved", 0); }
    public void addSaved(long cents) { sp.edit().putLong("saved", saved() + cents).apply(); }
    public void setSaved(long cents) { sp.edit().putLong("saved", cents).apply(); }

    /** 收款的处理方式：1=计入本期可花（抬高额度），0=计入已存 */
    public int incomeMode() { return sp.getInt("incomeMode", 0); }
    public void setIncomeMode(int mode) { sp.edit().putInt("incomeMode", mode).apply(); }

    /** 本期额外收入（收款计入额度时用），跨周期自动归零 */
    public long extraIncome() {
        long[] p = Budget.period(payday(), System.currentTimeMillis());
        String cur = Budget.ymd(p[0]);
        if (!cur.equals(sp.getString("extraPeriod", ""))) return 0;
        return sp.getLong("extra", 0);
    }

    public void addExtraIncome(long cents) {
        long[] p = Budget.period(payday(), System.currentTimeMillis());
        String cur = Budget.ymd(p[0]);
        long base = extraIncome();
        sp.edit().putString("extraPeriod", cur).putLong("extra", base + cents).apply();
    }

    /** 本期真正能花的钱：可支配 + 计入额度的收款 */
    public long effectiveDisp() {
        return Budget.disposable(income(), fixed(), saving()) + extraIncome();
    }

    /** 待确认的收款：先落袋，由用户决定计入额度 / 进已存 / 忽略 */
    public JSONArray pendingIncomes() {
        try {
            return new JSONArray(sp.getString("pendingIncome", "[]"));
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    public void addPendingIncome(long ts, long cents, String note) {
        try {
            JSONArray arr = pendingIncomes();
            JSONObject o = new JSONObject();
            o.put("ts", ts);
            o.put("amt", cents);
            o.put("note", note);
            arr.put(o);
            sp.edit().putString("pendingIncome", arr.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    public void removePendingIncome(long ts) {
        JSONArray arr = pendingIncomes();
        JSONArray keep = new JSONArray();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            if (o.optLong("ts") == ts) continue;
            keep.put(o);
        }
        sp.edit().putString("pendingIncome", keep.toString()).apply();
    }

    public void clearPendingIncomes() {
        sp.edit().putString("pendingIncome", "[]").apply();
    }

    /** 今天开始时的额度基准，用于判断「今日超支」；跨天自动重取 */
    public long baseToday(String today, long fallback) {
        String d = sp.getString("baseDate", "");
        if (!today.equals(d)) {
            sp.edit().putString("baseDate", today).putLong("baseCents", fallback).apply();
            return fallback;
        }
        return sp.getLong("baseCents", fallback);
    }

    public boolean overAlerted(String day) { return day.equals(sp.getString("overDay", "")); }
    public void markOverAlerted(String day) { sp.edit().putString("overDay", day).apply(); }

    /** 最后一次收到微信/支付宝通知的时间，用来判断监听是否还在工作 */
    public long lastCapture() { return sp.getLong("lastCapture", 0); }
    public void setLastCapture(long ts) { sp.edit().putLong("lastCapture", ts).apply(); }

    /** 上次结算完成所属的预算周期起始日（"yyyy-MM-dd"） */
    public String settlePeriod() { return sp.getString("settlePeriod", ""); }
    public void setSettlePeriod(String day) { sp.edit().putString("settlePeriod", day).apply(); }

    public void saveSettings(long income, int payday, long fixed, long saving, String fixedText) {
        sp.edit()
                .putLong("income", income)
                .putInt("payday", payday)
                .putLong("fixed", fixed)
                .putLong("saving", saving)
                .putString("fixedText", fixedText)
                .apply();
    }

    /** 收款是否自动计入已存，默认开 */
    public boolean collectToSaving() { return sp.getBoolean("collectSaving", true); }
    public void setCollectToSaving(boolean on) { sp.edit().putBoolean("collectSaving", on).apply(); }

    public JSONArray bills() {
        try {
            return new JSONArray(sp.getString("bills", "[]"));
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    private void writeBills(JSONArray arr) {
        sp.edit().putString("bills", arr.toString()).apply();
    }

    /** 简单去重：postTime + 金额 组成的 key 只允许出现一次 */
    public boolean seen(String key) {
        String all = sp.getString("seen", "");
        return all.contains("|" + key + "|");
    }

    public void markSeen(String key) {
        String all = sp.getString("seen", "|");
        all = all + key + "|";
        int max = 1200;
        if (all.length() > max) all = all.substring(all.length() - max);
        sp.edit().putString("seen", all).apply();
    }

    public void addBill(String date, long ts, long amtCents, String note, boolean plan) {
        JSONArray arr = bills();
        try {
            JSONObject o = new JSONObject();
            o.put("d", date);
            o.put("ts", ts);
            o.put("amt", amtCents);
            o.put("note", note == null ? "" : note);
            o.put("plan", plan);
            arr.put(o);
            writeBills(arr);
        } catch (Exception ignored) {
        }
    }

    public void clearBills() {
        sp.edit().putString("bills", "[]").apply();
    }

    /** 按时间戳删掉一笔（用于误记/误判计划支出） */
    public void removeBill(long ts) {
        JSONArray arr = bills();
        JSONArray keep = new JSONArray();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            if (o.optLong("ts") == ts) continue;
            keep.put(o);
        }
        writeBills(keep);
    }

    /** 最近 windowMs 内是否已有同金额的某条记录（用于退款去重） */
    public boolean recentBillExists(long amtCents, long ts, long windowMs) {
        JSONArray arr = bills();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            if (o.optLong("amt") == amtCents && Math.abs(o.optLong("ts") - ts) <= windowMs) return true;
        }
        return false;
    }

    /** 把某笔改成/取消「计划支出」（计划支出不计入日额度） */
    public void setPlan(long ts, boolean plan) {
        JSONArray arr = bills();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null || o.optLong("ts") != ts) continue;
            try {
                o.put("plan", plan);
            } catch (Exception ignored) {
            }
        }
        writeBills(arr);
    }

    /** 存最近收到的通知原文，用来核对正则是否匹配 */
    public void pushDebug(String s) {
        String all = s + "\n--------\n" + sp.getString("debug", "");
        if (all.length() > 4000) all = all.substring(0, 4000);
        sp.edit().putString("debug", all).apply();
    }

    public String debugLog() {
        return sp.getString("debug", "（还没有抓到任何通知）");
    }

    /** 某天是否已经提醒过超支 */
    public boolean alertedToday(String day) {
        return day.equals(sp.getString("alertDay", ""));
    }

    public void markAlerted(String day) {
        sp.edit().putString("alertDay", day).apply();
    }

    public List<JSONObject> inPeriod(long[] p) {
        String start = Budget.ymd(p[0]);
        String end = Budget.ymd(p[1]);
        List<JSONObject> out = new ArrayList<>();
        JSONArray arr = bills();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            String d = o.optString("d", "");
            if (d.compareTo(start) >= 0 && d.compareTo(end) < 0) out.add(o);
        }
        return out;
    }
}
