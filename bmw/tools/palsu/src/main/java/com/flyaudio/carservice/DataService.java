package com.flyaudio.carservice;

import android.app.Service;
import android.content.Intent;
import android.os.Binder;
import android.os.Handler;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;
import java.util.concurrent.CopyOnWriteArrayList;

public class DataService extends Service {
    static volatile int pintu = 0, rpm = 848;
    private static final String D = "com.flyaudio.carserviceinterface.ICarServiceInterface";
    private static final String CB = "com.flyaudio.carserviceinterface.ICarDataCallback";
    private final CopyOnWriteArrayList<IBinder> pendengar = new CopyOnWriteArrayList<>();
    private final Handler masa = new Handler();

    private final Binder b = new Binder() {
        { attachInterface(null, D); }
        @Override protected boolean onTransact(int kod, Parcel d, Parcel r, int f) throws RemoteException {
            if (kod < 1 || kod > 100) return super.onTransact(kod, d, r, f);
            d.enforceInterface(D);
            if (kod == 5) pendengar.addIfAbsent(d.readStrongBinder());
            else if (kod == 6) pendengar.remove(d.readStrongBinder());
            else if (kod != 9 && kod != 10) throw new IllegalStateException("kod tak dibenarkan " + kod);
            r.writeNoException();
            return true;
        }
    };

    private void hantar(int jenis, int... data) {
        char[] c = new char[data.length + 5];
        c[0] = 0x5A; c[1] = 0xA5; c[2] = (char) (data.length + 1); c[3] = (char) jenis;
        int j = c[2] + jenis;
        for (int i = 0; i < data.length; i++) { c[4 + i] = (char) data[i]; j += data[i]; }
        c[c.length - 1] = (char) ((j - 1) & 0xFF);
        for (IBinder p : pendengar) {
            Parcel d = Parcel.obtain(), r = Parcel.obtain();
            try {
                d.writeInterfaceToken(CB);
                d.writeCharArray(c);
                p.transact(1, d, r, 0);
                r.readException();
            } catch (RemoteException e) { pendengar.remove(p); } finally { d.recycle(); r.recycle(); }
        }
    }

    @Override public IBinder onBind(Intent i) {
        masa.removeCallbacksAndMessages(null);
        masa.post(new Runnable() {
            @Override public void run() {
                hantar(0x12, 0, 0, pintu, 0);
                hantar(0x32, rpm >> 8, rpm & 0xFF, 35, 70);
                masa.postDelayed(this, 400);
            }
        });
        return b;
    }

    @Override public void onDestroy() { masa.removeCallbacksAndMessages(null); }
}
