package com.zcode.heyagent;

import android.content.ComponentName;
import android.content.Intent;
import android.os.IBinder;
import android.os.Parcel;

public class Main {
    public static void main(String[] args) throws Exception {
        if (args.length < 1) {
            System.out.println("usage: Main <activationCode> [confirmationCode]");
            return;
        }
        String code = args[0];
        String cc = args.length > 1 ? args[1] : null;

        Intent in = new Intent("AgentService.ACTION_ADD_PROFILE");
        in.setClassName("com.heytap.wearable.lpa",
                "com.heytap.wearable.lpa.sdk.profileassistant.internal.AgentService");
        in.putExtra("AgentService.EXTRA_ACTION_ID", System.currentTimeMillis());
        in.putExtra("AgentService.EXTRA_ACTIVATION_CODE", code);
        if (cc != null) in.putExtra("AgentService.EXTRA_CONFIRMATION_CODE", cc);
        in.putExtra("AgentService.EXTRA_TARGET_SERVER",
                com.heytap.wearable.lpa.sdk.profileassistant.internal.b.b$b.SMDP_SERVER);

        Class<?> smc = Class.forName("android.os.ServiceManager");
        IBinder am = (IBinder) smc.getMethod("getService", String.class).invoke(null, "activity");
        if (am == null) { System.out.println("no activity service"); return; }

        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken("android.app.IActivityManager");
            data.writeStrongBinder(null);            // caller
            data.writeInt(1);                        // intent 存在标记（AIDL nullable Parcelable）
            in.writeToParcel(data, 0);               // service intent (含 Serializable 枚举)
            data.writeString(null);                  // resolvedType
            data.writeInt(0);                        // requireForeground
            data.writeString("com.android.shell");   // callingPackage
            data.writeInt(0);                        // userId
            boolean ok = am.transact(26, data, reply, 0);
            reply.readException();
            ComponentName res = null;
            if (reply.readInt() != 0) {
                res = ComponentName.CREATOR.createFromParcel(reply);
            }
            System.out.println("transact=" + ok + " result=" + res);
        } finally {
            reply.recycle();
            data.recycle();
        }
    }
}
