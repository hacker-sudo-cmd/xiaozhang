package com.xiaozhang;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import org.json.JSONObject;

import java.util.List;

/** 每天 21:30 的日报 */
public class ReminderReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context ctx, Intent intent) {
        try {
            long now = System.currentTimeMillis();
            Store store = new Store(ctx);
            Settle.run(store, now);
            long[] p = Budget.period(store.payday(), now);
            long disp = store.effectiveDisp();

            List<JSONObject> list = store.inPeriod(p);
            long spent = 0, planned = 0, todaySpent = 0;
            for (JSONObject o : list) {
                long amt = o.optLong("amt");
                if (o.optBoolean("plan")) planned += amt;
                else spent += amt;
                if (o.optString("d").equals(Budget.ymd(now))) todaySpent += amt;
            }
            int left = Budget.daysLeft(p[1], now);
            long allowance = (disp - spent) / left;

            String title = allowance > 0 ? "今天还能花 " + Budget.yuan(allowance) + " 元" : "额度用完了";
            String text = "本期已花 " + Budget.yuan(spent) + " / 可支配 " + Budget.yuan(disp) + " 元\n"
                    + "今天花了 " + Budget.yuan(todaySpent) + " 元\n"
                    + "还剩 " + left + " 天到发薪"
                    + "\n已存 " + Budget.yuan(store.saved()) + " 元"
                    + (planned > 0 ? "\n另有计划支出 " + Budget.yuan(planned) + " 元不计入日额度" : "");

            Notify.send(ctx, Notify.ID_DAILY, title, text);
        } catch (Exception ignored) {
        }
        Notify.scheduleDaily(ctx);
    }
}
