package com.xiaozhang;

import android.content.Context;

import org.json.JSONObject;

import java.util.List;

/**
 * 记账后的两类提醒，都由「记完这一笔」触发，每类每天最多一条。
 *
 * 1) 今日超支：今天花的 > 今天开始时的额度 → 告诉他超了多少、明天降到多少
 * 2) 周期见底：剩余可支配摊到每天已经 <= 0 → 提示额度用完
 */
public class Alert {

    public static void check(Context ctx, Store st, long now) {
        String today = Budget.ymd(now);
        long[] p = Budget.period(st.payday(), now);
        long disp = st.effectiveDisp();
        if (disp <= 0) return;

        long total = 0, before = 0, todaySpent = 0;
        List<JSONObject> list = st.inPeriod(p);
        for (JSONObject o : list) {
            if (o.optBoolean("plan")) continue;
            long amt = o.optLong("amt");
            String d = o.optString("d");
            total += amt;
            if (d.compareTo(today) < 0) before += amt;
            else if (d.equals(today)) todaySpent += amt;
        }

        int left = Budget.daysLeft(p[1], now);

        // 1) 今日超支：以「今天开始时的额度」为基准，不随今天的花费重算，否则永远不触发
        long base = st.baseToday(today, (disp - before) / Math.max(left, 1));
        if (base > 0 && todaySpent > base && !st.overAlerted(today)) {
            long over = todaySpent - base;
            long tomorrow = (disp - total) / Math.max(left - 1, 1);
            String msg = "今天额度 " + Budget.yuan(base) + " 元，已花 " + Budget.yuan(todaySpent)
                    + " 元，超了 " + Budget.yuan(over) + " 元。\n"
                    + "明天降到 " + Budget.yuan(tomorrow) + " 元，超出的部分摊到后面几天。";
            Notify.send(ctx, Notify.ID_OVER, "今天超了 " + Budget.yuan(over) + " 元", msg);
            st.markOverAlerted(today);
            return;
        }

        // 2) 周期见底
        if ((disp - total) / Math.max(left, 1) <= 0 && !st.alertedToday(today)) {
            String msg = "本期已花 " + Budget.yuan(total) + " 元，额度用完了。\n"
                    + "还剩 " + left + " 天到发薪。";
            Notify.send(ctx, Notify.ID_ALERT, "额度已用完", msg);
            st.markAlerted(today);
        }
    }
}
