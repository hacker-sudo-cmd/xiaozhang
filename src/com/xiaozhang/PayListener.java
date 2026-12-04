package com.xiaozhang;

import android.app.Notification;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import org.json.JSONObject;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 从「微信支付」「支付宝」的通知里抠出金额，记进账本。
 * 支出吃额度，退款冲减，收款不自动入账。
 */
public class PayListener extends NotificationListenerService {

    /** 「¥12.34」这种 */
    private static final Pattern AMOUNT = Pattern.compile("[¥\uffe5]\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)");
    /** 「12.34元」这种（支付宝常用） */
    private static final Pattern YUAN = Pattern.compile("([0-9][0-9,]*(?:\\.[0-9]{1,2})?)\\s*元");

    private static final String PKG_WECHAT = "com.tencent.mm";
    private static final String PKG_ALIPAY = "com.eg.android.AlipayGphone";

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        try {
            handle(sbn);
        } catch (Exception ignored) {
        }
    }

    private void handle(StatusBarNotification sbn) {
        if (sbn == null) return;
        String pkg = sbn.getPackageName();
        if (!PKG_WECHAT.equals(pkg) && !PKG_ALIPAY.equals(pkg)) return;
        final String app = PKG_WECHAT.equals(pkg) ? "微信" : "支付宝";

        Notification n = sbn.getNotification();
        if (n == null || n.extras == null) return;

        Bundle ex = n.extras;
        String title = str(ex.getCharSequence(Notification.EXTRA_TITLE));
        String text = str(ex.getCharSequence(Notification.EXTRA_TEXT));
        String big = str(ex.getCharSequence(Notification.EXTRA_BIG_TEXT));
        String all = (title + " " + text + " " + big).replace('\n', ' ').trim();

        // 先留原始样本，方便在首页长按大数字查看并校准正则
        new Store(this).pushDebug("[" + app + "·" + title + "] " + text + " || " + big);

        long ts = sbn.getPostTime();
        if (ts <= 0) ts = System.currentTimeMillis();

        // 心跳：证明监听服务还在工作
        Store beat = new Store(this);
        beat.setLastCapture(System.currentTimeMillis());

        // 换周期了就先把上个周期结掉，再判今天的额度
        Settle.run(beat, ts);

        // 汇总通知（本月已入账 / x 月账单）：金额是累计的，不能整笔记进去
        if (isDigest(all)) return;

        // 退款：钱回来了，记一条负数把当期支出冲减掉
        if (all.contains("退款") || all.contains("退回") || all.contains("退还")) {
            Matcher rm = findAmount(all);
            if (rm != null) {
                long cents = parseCents(rm.group(1));
                if (cents > 0) {
                    Store rs = new Store(this);
                    // 同一条退款通知可能被系统重复播报，10 分钟内同金额只记一次
                    if (!rs.recentBillExists(-cents, ts, 10 * 60 * 1000L)) {
                        rs.addBill(Budget.ymd(ts), ts, -cents, "退款", false);
                    }
                }
            }
            return;
        }

        // 收款不自动记：金额累计口径对不上，收入交给用户手动录
        if (isIncome(all)) return;

        // 必须像一笔付款
        if (!(all.contains("支付") || all.contains("付款") || all.contains("消费"))) return;

        Matcher m = findAmount(all);
        if (m == null) return;

        long cents = parseCents(m.group(1));
        if (cents <= 0) return;

        String key = ts + "/" + cents;
        Store store = new Store(this);
        if (store.seen(key)) return;

        String note = extractMerchant(all, m.end(), app);

        // 不按金额自动判定「计划支出」：预算池里本来就是日常可花的钱，
        // 大额同样要吃额度，否则会把真实超支藏起来。是否移出池子由用户长按决定。
        store.addBill(Budget.ymd(ts), ts, cents, note, false);
        store.markSeen(key);

        Alert.check(this, store, ts);
    }

    /** 汇总类通知：整月账单、月度统计，金额不是单笔，不能记 */
    private boolean isDigest(String all) {
        if (all.contains("本月") || all.contains("上月") || all.contains("月度")
                || all.contains("汇总") || all.contains("合计") || all.contains("统计")
                || all.contains("账单") || all.contains("年度") || all.contains("季度")
                || all.contains("累计") || all.contains("总计")) return true;
        return all.matches("(?s).*共\\s*[0-9]+\\s*笔.*");
    }

    /** 金额字符串 → 分，去掉千分位逗号 */
    private long parseCents(String raw) {
        try {
            return Math.round(Double.parseDouble(raw.replace(",", "")) * 100);
        } catch (Exception e) {
            return 0;
        }
    }

    /** 先认「¥12.34」，不认再认「12.34元」 */
    private Matcher findAmount(String all) {
        Matcher m = AMOUNT.matcher(all);
        if (m.find()) return m;
        Matcher m2 = YUAN.matcher(all);
        if (m2.find()) return m2;
        return null;
    }

    /** 收款/到账类：不进支出。提现、还款不算收入 */
    private boolean isIncome(String all) {
        if (all.contains("提现") || all.contains("还款")) return false;
        return all.contains("收款") || all.contains("已收钱") || all.contains("到账")
                || all.contains("转入") || all.contains("入账") || all.contains("收到")
                || all.contains("充值");
    }

    /** 金额后面的文字当商户名，最多 12 个字 */
    private String extractMerchant(String all, int from, String app) {
        String rest = all.substring(Math.min(from, all.length())).trim();
        rest = rest.replaceAll("^[元：:，,\\s]+", "");
        if (rest.isEmpty()) return app + "支付";
        if (rest.length() > 12) rest = rest.substring(0, 12);
        return rest;
    }

    private String str(CharSequence cs) {
        return cs == null ? "" : cs.toString();
    }
}
