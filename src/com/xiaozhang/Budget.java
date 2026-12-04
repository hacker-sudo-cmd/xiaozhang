package com.xiaozhang;

import java.util.Calendar;
import java.util.Locale;

public class Budget {
    public static final long DAY = 86400000L;

    public static String ymd(long ms) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(ms);
        return String.format(Locale.CHINA, "%04d-%02d-%02d",
                c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH));
    }

    public static Calendar dayCal(int y, int m, int day) {
        Calendar c = Calendar.getInstance();
        c.set(y, m, 1, 0, 0, 0);
        c.set(Calendar.MILLISECOND, 0);
        int last = c.getActualMaximum(Calendar.DAY_OF_MONTH);
        c.set(Calendar.DAY_OF_MONTH, Math.min(Math.max(day, 1), last));
        return c;
    }

    /** 当前预算周期 [start, end)，毫秒 */
    public static long[] period(int payday, long now) {
        Calendar n = Calendar.getInstance();
        n.setTimeInMillis(now);
        int y = n.get(Calendar.YEAR);
        int m = n.get(Calendar.MONTH);
        Calendar start = dayCal(y, m, payday);
        if (now < start.getTimeInMillis()) start = dayCal(y, m - 1, payday);
        Calendar end = dayCal(start.get(Calendar.YEAR), start.get(Calendar.MONTH) + 1, payday);
        return new long[]{start.getTimeInMillis(), end.getTimeInMillis()};
    }

    /** 剩余天数（含今天），最少 1 */
    public static int daysLeft(long endMs, long now) {
        Calendar t = Calendar.getInstance();
        t.setTimeInMillis(now);
        t.set(Calendar.HOUR_OF_DAY, 0);
        t.set(Calendar.MINUTE, 0);
        t.set(Calendar.SECOND, 0);
        t.set(Calendar.MILLISECOND, 0);
        Calendar e = Calendar.getInstance();
        e.setTimeInMillis(endMs);
        e.set(Calendar.HOUR_OF_DAY, 0);
        e.set(Calendar.MINUTE, 0);
        e.set(Calendar.SECOND, 0);
        e.set(Calendar.MILLISECOND, 0);
        long diff = Math.round((e.getTimeInMillis() - t.getTimeInMillis()) / (double) DAY);
        return (int) Math.max(diff, 1);
    }

    public static long disposable(long income, long fixed, long saving) {
        return Math.max(income - fixed - saving, 0);
    }

    /** "2026-12-05" → 当天 0 点毫秒 */
    public static long ms(String ymdStr) {
        String[] a = ymdStr.split("-");
        Calendar c = Calendar.getInstance();
        c.set(Integer.parseInt(a[0]), Integer.parseInt(a[1]) - 1, Integer.parseInt(a[2]), 0, 0, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    public static String nextDay(String ymdStr) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(ms(ymdStr));
        c.add(Calendar.DAY_OF_MONTH, 1);
        return ymd(c.getTimeInMillis());
    }

    public static String yuan(long cents) {
        long v = Math.round(cents / 100.0 * 100);
        if (v % 100 == 0) return String.valueOf(v / 100);
        return String.format(Locale.CHINA, "%.2f", v / 100.0);
    }
}
