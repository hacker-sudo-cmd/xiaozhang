package com.xiaozhang;

import org.json.JSONObject;

import java.util.List;

/**
 * 按月结算：到一个发薪日，把上个周期没花完的可支配一次性划进「已存」。
 *
 * 例：15 号发工资，12-15 至 01-15 为一个周期，
 *     01-15 那天结算，结余 = 可支配 - 本周期已花，>0 就加到已存。
 *
 * 周期内不做任何扣减，「今天还能花」照旧按 (可支配 - 已花) / 剩余天数 算。
 */
public class Settle {

    /** 上次已经结算完的周期起始日 */
    public static void run(Store st, long now) {
        long[] p = Budget.period(st.payday(), now);
        String cur = Budget.ymd(p[0]);
        String last = st.settlePeriod();

        if (last.isEmpty()) {
            st.setSettlePeriod(cur);
            return;
        }
        if (cur.equals(last)) return;

        long start = Budget.ms(last);
        int guard = 0;
        while (guard++ < 60) {
            long[] pp = Budget.period(st.payday(), start);
            String ps = Budget.ymd(pp[0]);
            if (ps.compareTo(cur) >= 0) break;
            settleOne(st, pp);
            start = pp[1];
        }
        st.setSettlePeriod(cur);
    }

    private static void settleOne(Store st, long[] pp) {
        long surplus = pending(st, pp);
        if (surplus > 0) st.addSaved(surplus);
    }

    /** 某周期能结存多少（结余；超支为负，不划转） */
    public static long pending(Store st, long[] pp) {
        long disp = st.effectiveDisp();
        if (disp <= 0) return 0;
        long spent = 0;
        for (JSONObject o : st.inPeriod(pp)) {
            if (!o.optBoolean("plan")) spent += o.optLong("amt");
        }
        return disp - spent;
    }
}
