package com.flyaudio.carservice;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class Kawal extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        DataService.pintu = i.getIntExtra("pintu", 0);
        DataService.undur = i.getIntExtra("undur", 0);
        DataService.rpm = i.getIntExtra("rpm", 848);
    }
}
