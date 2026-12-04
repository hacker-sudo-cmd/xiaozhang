package com.xiaozhang;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** 重启/更新后重新排日报闹钟，否则定时会失效 */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context ctx, Intent intent) {
        Notify.scheduleDaily(ctx);
    }
}
