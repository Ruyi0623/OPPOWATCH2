package com.qualcomm.qti.lpa;

import android.os.Binder;
import android.os.IBinder;
import android.os.IInterface;
import android.os.Parcel;
import android.os.RemoteException;
import com.qualcomm.qti.lpa.IUimLpaServiceCallback;

/* loaded from: classes.dex */
public interface IUimLpaService extends IInterface {
    int deregisterCallback(IUimLpaServiceCallback iUimLpaServiceCallback) throws RemoteException;

    int registerCallback(IUimLpaServiceCallback iUimLpaServiceCallback) throws RemoteException;

    int uimLpaAddProfile(int i, int i2, String str, String str2) throws RemoteException;

    int uimLpaConfirmationcodeReq(int i, int i2, String str) throws RemoteException;

    int uimLpaDeleteProfile(int i, int i2, byte[] bArr) throws RemoteException;

    int uimLpaDisableProfile(int i, int i2, byte[] bArr) throws RemoteException;

    int uimLpaEnableProfile(int i, int i2, byte[] bArr) throws RemoteException;

    int uimLpaGetEid(int i, int i2) throws RemoteException;

    int uimLpaGetProfiles(int i, int i2) throws RemoteException;

    int uimLpaGetSrvAddr(int i, int i2) throws RemoteException;

    int uimLpaSetSrvAddr(int i, int i2, String str) throws RemoteException;

    int uimLpaUpdateNickname(int i, int i2, byte[] bArr, String str) throws RemoteException;

    int uimLpaUserConsent(int i, int i2, boolean z) throws RemoteException;

    int uimLpaUserConsent_1_1(int i, int i2, boolean z, int i3) throws RemoteException;

    int uimLpaeUICCMemoryReset(int i, int i2, int i3) throws RemoteException;

    /* loaded from: classes.dex */
    public static abstract class Stub extends Binder implements IUimLpaService {
        private static final String DESCRIPTOR = "com.qualcomm.qti.lpa.IUimLpaService";
        static final int TRANSACTION_deregisterCallback = 2;
        static final int TRANSACTION_registerCallback = 1;
        static final int TRANSACTION_uimLpaAddProfile = 3;
        static final int TRANSACTION_uimLpaConfirmationcodeReq = 14;
        static final int TRANSACTION_uimLpaDeleteProfile = 6;
        static final int TRANSACTION_uimLpaDisableProfile = 5;
        static final int TRANSACTION_uimLpaEnableProfile = 4;
        static final int TRANSACTION_uimLpaGetEid = 10;
        static final int TRANSACTION_uimLpaGetProfiles = 9;
        static final int TRANSACTION_uimLpaGetSrvAddr = 12;
        static final int TRANSACTION_uimLpaSetSrvAddr = 13;
        static final int TRANSACTION_uimLpaUpdateNickname = 7;
        static final int TRANSACTION_uimLpaUserConsent = 11;
        static final int TRANSACTION_uimLpaUserConsent_1_1 = 15;
        static final int TRANSACTION_uimLpaeUICCMemoryReset = 8;

        public Stub() {
            attachInterface(this, DESCRIPTOR);
        }

        public static IUimLpaService asInterface(IBinder iBinder) {
            if (iBinder == null) {
                return null;
            }
            IInterface queryLocalInterface = iBinder.queryLocalInterface(DESCRIPTOR);
            if (queryLocalInterface != null && (queryLocalInterface instanceof IUimLpaService)) {
                return (IUimLpaService) queryLocalInterface;
            }
            return new Proxy(iBinder);
        }

        @Override // android.os.IInterface
        public IBinder asBinder() {
            return this;
        }

        @Override // android.os.Binder
        public boolean onTransact(int i, Parcel parcel, Parcel parcel2, int i2) throws RemoteException {
            switch (i) {
                case 1:
                    parcel.enforceInterface(DESCRIPTOR);
                    int registerCallback = registerCallback(IUimLpaServiceCallback.Stub.asInterface(parcel.readStrongBinder()));
                    parcel2.writeNoException();
                    parcel2.writeInt(registerCallback);
                    return true;
                case 2:
                    parcel.enforceInterface(DESCRIPTOR);
                    int deregisterCallback = deregisterCallback(IUimLpaServiceCallback.Stub.asInterface(parcel.readStrongBinder()));
                    parcel2.writeNoException();
                    parcel2.writeInt(deregisterCallback);
                    return true;
                case 3:
                    parcel.enforceInterface(DESCRIPTOR);
                    int uimLpaAddProfile = uimLpaAddProfile(parcel.readInt(), parcel.readInt(), parcel.readString(), parcel.readString());
                    parcel2.writeNoException();
                    parcel2.writeInt(uimLpaAddProfile);
                    return true;
                case 4:
                    parcel.enforceInterface(DESCRIPTOR);
                    int uimLpaEnableProfile = uimLpaEnableProfile(parcel.readInt(), parcel.readInt(), parcel.createByteArray());
                    parcel2.writeNoException();
                    parcel2.writeInt(uimLpaEnableProfile);
                    return true;
                case 5:
                    parcel.enforceInterface(DESCRIPTOR);
                    int uimLpaDisableProfile = uimLpaDisableProfile(parcel.readInt(), parcel.readInt(), parcel.createByteArray());
                    parcel2.writeNoException();
                    parcel2.writeInt(uimLpaDisableProfile);
                    return true;
                case 6:
                    parcel.enforceInterface(DESCRIPTOR);
                    int uimLpaDeleteProfile = uimLpaDeleteProfile(parcel.readInt(), parcel.readInt(), parcel.createByteArray());
                    parcel2.writeNoException();
                    parcel2.writeInt(uimLpaDeleteProfile);
                    return true;
                case TRANSACTION_uimLpaUpdateNickname /* 7 */:
                    parcel.enforceInterface(DESCRIPTOR);
                    int uimLpaUpdateNickname = uimLpaUpdateNickname(parcel.readInt(), parcel.readInt(), parcel.createByteArray(), parcel.readString());
                    parcel2.writeNoException();
                    parcel2.writeInt(uimLpaUpdateNickname);
                    return true;
                case TRANSACTION_uimLpaeUICCMemoryReset /* 8 */:
                    parcel.enforceInterface(DESCRIPTOR);
                    int uimLpaeUICCMemoryReset = uimLpaeUICCMemoryReset(parcel.readInt(), parcel.readInt(), parcel.readInt());
                    parcel2.writeNoException();
                    parcel2.writeInt(uimLpaeUICCMemoryReset);
                    return true;
                case TRANSACTION_uimLpaGetProfiles /* 9 */:
                    parcel.enforceInterface(DESCRIPTOR);
                    int uimLpaGetProfiles = uimLpaGetProfiles(parcel.readInt(), parcel.readInt());
                    parcel2.writeNoException();
                    parcel2.writeInt(uimLpaGetProfiles);
                    return true;
                case TRANSACTION_uimLpaGetEid /* 10 */:
                    parcel.enforceInterface(DESCRIPTOR);
                    int uimLpaGetEid = uimLpaGetEid(parcel.readInt(), parcel.readInt());
                    parcel2.writeNoException();
                    parcel2.writeInt(uimLpaGetEid);
                    return true;
                case TRANSACTION_uimLpaUserConsent /* 11 */:
                    parcel.enforceInterface(DESCRIPTOR);
                    int uimLpaUserConsent = uimLpaUserConsent(parcel.readInt(), parcel.readInt(), parcel.readInt() != 0);
                    parcel2.writeNoException();
                    parcel2.writeInt(uimLpaUserConsent);
                    return true;
                case TRANSACTION_uimLpaGetSrvAddr /* 12 */:
                    parcel.enforceInterface(DESCRIPTOR);
                    int uimLpaGetSrvAddr = uimLpaGetSrvAddr(parcel.readInt(), parcel.readInt());
                    parcel2.writeNoException();
                    parcel2.writeInt(uimLpaGetSrvAddr);
                    return true;
                case TRANSACTION_uimLpaSetSrvAddr /* 13 */:
                    parcel.enforceInterface(DESCRIPTOR);
                    int uimLpaSetSrvAddr = uimLpaSetSrvAddr(parcel.readInt(), parcel.readInt(), parcel.readString());
                    parcel2.writeNoException();
                    parcel2.writeInt(uimLpaSetSrvAddr);
                    return true;
                case TRANSACTION_uimLpaConfirmationcodeReq /* 14 */:
                    parcel.enforceInterface(DESCRIPTOR);
                    int uimLpaConfirmationcodeReq = uimLpaConfirmationcodeReq(parcel.readInt(), parcel.readInt(), parcel.readString());
                    parcel2.writeNoException();
                    parcel2.writeInt(uimLpaConfirmationcodeReq);
                    return true;
                case TRANSACTION_uimLpaUserConsent_1_1 /* 15 */:
                    parcel.enforceInterface(DESCRIPTOR);
                    int uimLpaUserConsent_1_1 = uimLpaUserConsent_1_1(parcel.readInt(), parcel.readInt(), parcel.readInt() != 0, parcel.readInt());
                    parcel2.writeNoException();
                    parcel2.writeInt(uimLpaUserConsent_1_1);
                    return true;
                case 1598968902:
                    parcel2.writeString(DESCRIPTOR);
                    return true;
                default:
                    return super.onTransact(i, parcel, parcel2, i2);
            }
        }

        /* loaded from: classes.dex */
        private static class Proxy implements IUimLpaService {
            private IBinder mRemote;

            Proxy(IBinder iBinder) {
                this.mRemote = iBinder;
            }

            @Override // android.os.IInterface
            public IBinder asBinder() {
                return this.mRemote;
            }

            public String getInterfaceDescriptor() {
                return Stub.DESCRIPTOR;
            }

            @Override // com.qualcomm.qti.lpa.IUimLpaService
            public int registerCallback(IUimLpaServiceCallback iUimLpaServiceCallback) throws RemoteException {
                Parcel obtain = Parcel.obtain();
                Parcel obtain2 = Parcel.obtain();
                try {
                    obtain.writeInterfaceToken(Stub.DESCRIPTOR);
                    obtain.writeStrongBinder(iUimLpaServiceCallback != null ? iUimLpaServiceCallback.asBinder() : null);
                    this.mRemote.transact(1, obtain, obtain2, 0);
                    obtain2.readException();
                    return obtain2.readInt();
                } finally {
                    obtain2.recycle();
                    obtain.recycle();
                }
            }

            @Override // com.qualcomm.qti.lpa.IUimLpaService
            public int deregisterCallback(IUimLpaServiceCallback iUimLpaServiceCallback) throws RemoteException {
                Parcel obtain = Parcel.obtain();
                Parcel obtain2 = Parcel.obtain();
                try {
                    obtain.writeInterfaceToken(Stub.DESCRIPTOR);
                    obtain.writeStrongBinder(iUimLpaServiceCallback != null ? iUimLpaServiceCallback.asBinder() : null);
                    this.mRemote.transact(2, obtain, obtain2, 0);
                    obtain2.readException();
                    return obtain2.readInt();
                } finally {
                    obtain2.recycle();
                    obtain.recycle();
                }
            }

            @Override // com.qualcomm.qti.lpa.IUimLpaService
            public int uimLpaAddProfile(int i, int i2, String str, String str2) throws RemoteException {
                Parcel obtain = Parcel.obtain();
                Parcel obtain2 = Parcel.obtain();
                try {
                    obtain.writeInterfaceToken(Stub.DESCRIPTOR);
                    obtain.writeInt(i);
                    obtain.writeInt(i2);
                    obtain.writeString(str);
                    obtain.writeString(str2);
                    this.mRemote.transact(3, obtain, obtain2, 0);
                    obtain2.readException();
                    return obtain2.readInt();
                } finally {
                    obtain2.recycle();
                    obtain.recycle();
                }
            }

            @Override // com.qualcomm.qti.lpa.IUimLpaService
            public int uimLpaEnableProfile(int i, int i2, byte[] bArr) throws RemoteException {
                Parcel obtain = Parcel.obtain();
                Parcel obtain2 = Parcel.obtain();
                try {
                    obtain.writeInterfaceToken(Stub.DESCRIPTOR);
                    obtain.writeInt(i);
                    obtain.writeInt(i2);
                    obtain.writeByteArray(bArr);
                    this.mRemote.transact(4, obtain, obtain2, 0);
                    obtain2.readException();
                    return obtain2.readInt();
                } finally {
                    obtain2.recycle();
                    obtain.recycle();
                }
            }

            @Override // com.qualcomm.qti.lpa.IUimLpaService
            public int uimLpaDisableProfile(int i, int i2, byte[] bArr) throws RemoteException {
                Parcel obtain = Parcel.obtain();
                Parcel obtain2 = Parcel.obtain();
                try {
                    obtain.writeInterfaceToken(Stub.DESCRIPTOR);
                    obtain.writeInt(i);
                    obtain.writeInt(i2);
                    obtain.writeByteArray(bArr);
                    this.mRemote.transact(5, obtain, obtain2, 0);
                    obtain2.readException();
                    return obtain2.readInt();
                } finally {
                    obtain2.recycle();
                    obtain.recycle();
                }
            }

            @Override // com.qualcomm.qti.lpa.IUimLpaService
            public int uimLpaDeleteProfile(int i, int i2, byte[] bArr) throws RemoteException {
                Parcel obtain = Parcel.obtain();
                Parcel obtain2 = Parcel.obtain();
                try {
                    obtain.writeInterfaceToken(Stub.DESCRIPTOR);
                    obtain.writeInt(i);
                    obtain.writeInt(i2);
                    obtain.writeByteArray(bArr);
                    this.mRemote.transact(6, obtain, obtain2, 0);
                    obtain2.readException();
                    return obtain2.readInt();
                } finally {
                    obtain2.recycle();
                    obtain.recycle();
                }
            }

            @Override // com.qualcomm.qti.lpa.IUimLpaService
            public int uimLpaUpdateNickname(int i, int i2, byte[] bArr, String str) throws RemoteException {
                Parcel obtain = Parcel.obtain();
                Parcel obtain2 = Parcel.obtain();
                try {
                    obtain.writeInterfaceToken(Stub.DESCRIPTOR);
                    obtain.writeInt(i);
                    obtain.writeInt(i2);
                    obtain.writeByteArray(bArr);
                    obtain.writeString(str);
                    this.mRemote.transact(Stub.TRANSACTION_uimLpaUpdateNickname, obtain, obtain2, 0);
                    obtain2.readException();
                    return obtain2.readInt();
                } finally {
                    obtain2.recycle();
                    obtain.recycle();
                }
            }

            @Override // com.qualcomm.qti.lpa.IUimLpaService
            public int uimLpaeUICCMemoryReset(int i, int i2, int i3) throws RemoteException {
                Parcel obtain = Parcel.obtain();
                Parcel obtain2 = Parcel.obtain();
                try {
                    obtain.writeInterfaceToken(Stub.DESCRIPTOR);
                    obtain.writeInt(i);
                    obtain.writeInt(i2);
                    obtain.writeInt(i3);
                    this.mRemote.transact(Stub.TRANSACTION_uimLpaeUICCMemoryReset, obtain, obtain2, 0);
                    obtain2.readException();
                    return obtain2.readInt();
                } finally {
                    obtain2.recycle();
                    obtain.recycle();
                }
            }

            @Override // com.qualcomm.qti.lpa.IUimLpaService
            public int uimLpaGetProfiles(int i, int i2) throws RemoteException {
                Parcel obtain = Parcel.obtain();
                Parcel obtain2 = Parcel.obtain();
                try {
                    obtain.writeInterfaceToken(Stub.DESCRIPTOR);
                    obtain.writeInt(i);
                    obtain.writeInt(i2);
                    this.mRemote.transact(Stub.TRANSACTION_uimLpaGetProfiles, obtain, obtain2, 0);
                    obtain2.readException();
                    return obtain2.readInt();
                } finally {
                    obtain2.recycle();
                    obtain.recycle();
                }
            }

            @Override // com.qualcomm.qti.lpa.IUimLpaService
            public int uimLpaGetEid(int i, int i2) throws RemoteException {
                Parcel obtain = Parcel.obtain();
                Parcel obtain2 = Parcel.obtain();
                try {
                    obtain.writeInterfaceToken(Stub.DESCRIPTOR);
                    obtain.writeInt(i);
                    obtain.writeInt(i2);
                    this.mRemote.transact(Stub.TRANSACTION_uimLpaGetEid, obtain, obtain2, 0);
                    obtain2.readException();
                    return obtain2.readInt();
                } finally {
                    obtain2.recycle();
                    obtain.recycle();
                }
            }

            @Override // com.qualcomm.qti.lpa.IUimLpaService
            public int uimLpaUserConsent(int i, int i2, boolean z) throws RemoteException {
                Parcel obtain = Parcel.obtain();
                Parcel obtain2 = Parcel.obtain();
                try {
                    obtain.writeInterfaceToken(Stub.DESCRIPTOR);
                    obtain.writeInt(i);
                    obtain.writeInt(i2);
                    obtain.writeInt(z ? 1 : 0);
                    this.mRemote.transact(Stub.TRANSACTION_uimLpaUserConsent, obtain, obtain2, 0);
                    obtain2.readException();
                    return obtain2.readInt();
                } finally {
                    obtain2.recycle();
                    obtain.recycle();
                }
            }

            @Override // com.qualcomm.qti.lpa.IUimLpaService
            public int uimLpaGetSrvAddr(int i, int i2) throws RemoteException {
                Parcel obtain = Parcel.obtain();
                Parcel obtain2 = Parcel.obtain();
                try {
                    obtain.writeInterfaceToken(Stub.DESCRIPTOR);
                    obtain.writeInt(i);
                    obtain.writeInt(i2);
                    this.mRemote.transact(Stub.TRANSACTION_uimLpaGetSrvAddr, obtain, obtain2, 0);
                    obtain2.readException();
                    return obtain2.readInt();
                } finally {
                    obtain2.recycle();
                    obtain.recycle();
                }
            }

            @Override // com.qualcomm.qti.lpa.IUimLpaService
            public int uimLpaSetSrvAddr(int i, int i2, String str) throws RemoteException {
                Parcel obtain = Parcel.obtain();
                Parcel obtain2 = Parcel.obtain();
                try {
                    obtain.writeInterfaceToken(Stub.DESCRIPTOR);
                    obtain.writeInt(i);
                    obtain.writeInt(i2);
                    obtain.writeString(str);
                    this.mRemote.transact(Stub.TRANSACTION_uimLpaSetSrvAddr, obtain, obtain2, 0);
                    obtain2.readException();
                    return obtain2.readInt();
                } finally {
                    obtain2.recycle();
                    obtain.recycle();
                }
            }

            @Override // com.qualcomm.qti.lpa.IUimLpaService
            public int uimLpaConfirmationcodeReq(int i, int i2, String str) throws RemoteException {
                Parcel obtain = Parcel.obtain();
                Parcel obtain2 = Parcel.obtain();
                try {
                    obtain.writeInterfaceToken(Stub.DESCRIPTOR);
                    obtain.writeInt(i);
                    obtain.writeInt(i2);
                    obtain.writeString(str);
                    this.mRemote.transact(Stub.TRANSACTION_uimLpaConfirmationcodeReq, obtain, obtain2, 0);
                    obtain2.readException();
                    return obtain2.readInt();
                } finally {
                    obtain2.recycle();
                    obtain.recycle();
                }
            }

            @Override // com.qualcomm.qti.lpa.IUimLpaService
            public int uimLpaUserConsent_1_1(int i, int i2, boolean z, int i3) throws RemoteException {
                Parcel obtain = Parcel.obtain();
                Parcel obtain2 = Parcel.obtain();
                try {
                    obtain.writeInterfaceToken(Stub.DESCRIPTOR);
                    obtain.writeInt(i);
                    obtain.writeInt(i2);
                    obtain.writeInt(z ? 1 : 0);
                    obtain.writeInt(i3);
                    this.mRemote.transact(Stub.TRANSACTION_uimLpaUserConsent_1_1, obtain, obtain2, 0);
                    obtain2.readException();
                    return obtain2.readInt();
                } finally {
                    obtain2.recycle();
                    obtain.recycle();
                }
            }
        }
    }
}
