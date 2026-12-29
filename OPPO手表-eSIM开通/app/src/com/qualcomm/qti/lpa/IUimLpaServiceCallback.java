package com.qualcomm.qti.lpa;

import android.os.Binder;
import android.os.IBinder;
import android.os.IInterface;
import android.os.Parcel;
import android.os.RemoteException;

/* loaded from: classes.dex */
public interface IUimLpaServiceCallback extends IInterface {
    void uimLpaAddProfileResponse(int i, int i2, int i3) throws RemoteException;

    void uimLpaConfirmationCodeResponse(int i, int i2, int i3) throws RemoteException;

    void uimLpaDeleteProfileResponse(int i, int i2, int i3) throws RemoteException;

    void uimLpaDisableProfileResponse(int i, int i2, int i3) throws RemoteException;

    void uimLpaDownloadProgressIndication(int i, int i2, UimLpaDownloadProgress uimLpaDownloadProgress) throws RemoteException;

    void uimLpaEnableProfileResponse(int i, int i2, int i3) throws RemoteException;

    void uimLpaGetEidResponse(int i, int i2, int i3, byte[] bArr) throws RemoteException;

    void uimLpaGetProfilesResponse(int i, int i2, int i3, UimLpaProfile[] uimLpaProfileArr) throws RemoteException;

    void uimLpaGetSrvAddrResponse(int i, int i2, int i3, String str, String str2) throws RemoteException;

    void uimLpaRadioStateIndication(int i, int i2) throws RemoteException;

    void uimLpaSetSrvAddrResponse(int i, int i2, int i3) throws RemoteException;

    void uimLpaUpdateNicknameResponse(int i, int i2, int i3) throws RemoteException;

    void uimLpaeUICCMemoryResetResponse(int i, int i2, int i3) throws RemoteException;

    /* loaded from: classes.dex */
    public static abstract class Stub extends Binder implements IUimLpaServiceCallback {
        private static final String DESCRIPTOR = "com.qualcomm.qti.lpa.IUimLpaServiceCallback";
        static final int TRANSACTION_uimLpaAddProfileResponse = 1;
        static final int TRANSACTION_uimLpaConfirmationCodeResponse = 13;
        static final int TRANSACTION_uimLpaDeleteProfileResponse = 4;
        static final int TRANSACTION_uimLpaDisableProfileResponse = 3;
        static final int TRANSACTION_uimLpaDownloadProgressIndication = 11;
        static final int TRANSACTION_uimLpaEnableProfileResponse = 2;
        static final int TRANSACTION_uimLpaGetEidResponse = 8;
        static final int TRANSACTION_uimLpaGetProfilesResponse = 7;
        static final int TRANSACTION_uimLpaGetSrvAddrResponse = 9;
        static final int TRANSACTION_uimLpaRadioStateIndication = 12;
        static final int TRANSACTION_uimLpaSetSrvAddrResponse = 10;
        static final int TRANSACTION_uimLpaUpdateNicknameResponse = 5;
        static final int TRANSACTION_uimLpaeUICCMemoryResetResponse = 6;

        public Stub() {
            attachInterface(this, DESCRIPTOR);
        }

        public static IUimLpaServiceCallback asInterface(IBinder iBinder) {
            if (iBinder == null) {
                return null;
            }
            IInterface queryLocalInterface = iBinder.queryLocalInterface(DESCRIPTOR);
            if (queryLocalInterface != null && (queryLocalInterface instanceof IUimLpaServiceCallback)) {
                return (IUimLpaServiceCallback) queryLocalInterface;
            }
            return new Proxy(iBinder);
        }

        @Override // android.os.IInterface
        public IBinder asBinder() {
            return this;
        }

        @Override // android.os.Binder
        public boolean onTransact(int i, Parcel parcel, Parcel parcel2, int i2) throws RemoteException {
            UimLpaDownloadProgress uimLpaDownloadProgress;
            switch (i) {
                case 1:
                    parcel.enforceInterface(DESCRIPTOR);
                    uimLpaAddProfileResponse(parcel.readInt(), parcel.readInt(), parcel.readInt());
                    parcel2.writeNoException();
                    return true;
                case 2:
                    parcel.enforceInterface(DESCRIPTOR);
                    uimLpaEnableProfileResponse(parcel.readInt(), parcel.readInt(), parcel.readInt());
                    parcel2.writeNoException();
                    return true;
                case 3:
                    parcel.enforceInterface(DESCRIPTOR);
                    uimLpaDisableProfileResponse(parcel.readInt(), parcel.readInt(), parcel.readInt());
                    parcel2.writeNoException();
                    return true;
                case 4:
                    parcel.enforceInterface(DESCRIPTOR);
                    uimLpaDeleteProfileResponse(parcel.readInt(), parcel.readInt(), parcel.readInt());
                    parcel2.writeNoException();
                    return true;
                case 5:
                    parcel.enforceInterface(DESCRIPTOR);
                    uimLpaUpdateNicknameResponse(parcel.readInt(), parcel.readInt(), parcel.readInt());
                    parcel2.writeNoException();
                    return true;
                case 6:
                    parcel.enforceInterface(DESCRIPTOR);
                    uimLpaeUICCMemoryResetResponse(parcel.readInt(), parcel.readInt(), parcel.readInt());
                    parcel2.writeNoException();
                    return true;
                case TRANSACTION_uimLpaGetProfilesResponse /* 7 */:
                    parcel.enforceInterface(DESCRIPTOR);
                    uimLpaGetProfilesResponse(parcel.readInt(), parcel.readInt(), parcel.readInt(), (UimLpaProfile[]) parcel.createTypedArray(UimLpaProfile.CREATOR));
                    parcel2.writeNoException();
                    return true;
                case TRANSACTION_uimLpaGetEidResponse /* 8 */:
                    parcel.enforceInterface(DESCRIPTOR);
                    uimLpaGetEidResponse(parcel.readInt(), parcel.readInt(), parcel.readInt(), parcel.createByteArray());
                    parcel2.writeNoException();
                    return true;
                case TRANSACTION_uimLpaGetSrvAddrResponse /* 9 */:
                    parcel.enforceInterface(DESCRIPTOR);
                    uimLpaGetSrvAddrResponse(parcel.readInt(), parcel.readInt(), parcel.readInt(), parcel.readString(), parcel.readString());
                    parcel2.writeNoException();
                    return true;
                case TRANSACTION_uimLpaSetSrvAddrResponse /* 10 */:
                    parcel.enforceInterface(DESCRIPTOR);
                    uimLpaSetSrvAddrResponse(parcel.readInt(), parcel.readInt(), parcel.readInt());
                    parcel2.writeNoException();
                    return true;
                case TRANSACTION_uimLpaDownloadProgressIndication /* 11 */:
                    parcel.enforceInterface(DESCRIPTOR);
                    int readInt = parcel.readInt();
                    int readInt2 = parcel.readInt();
                    if (parcel.readInt() != 0) {
                        uimLpaDownloadProgress = UimLpaDownloadProgress.CREATOR.createFromParcel(parcel);
                    } else {
                        uimLpaDownloadProgress = null;
                    }
                    uimLpaDownloadProgressIndication(readInt, readInt2, uimLpaDownloadProgress);
                    parcel2.writeNoException();
                    return true;
                case TRANSACTION_uimLpaRadioStateIndication /* 12 */:
                    parcel.enforceInterface(DESCRIPTOR);
                    uimLpaRadioStateIndication(parcel.readInt(), parcel.readInt());
                    parcel2.writeNoException();
                    return true;
                case TRANSACTION_uimLpaConfirmationCodeResponse /* 13 */:
                    parcel.enforceInterface(DESCRIPTOR);
                    uimLpaConfirmationCodeResponse(parcel.readInt(), parcel.readInt(), parcel.readInt());
                    parcel2.writeNoException();
                    return true;
                case 1598968902:
                    parcel2.writeString(DESCRIPTOR);
                    return true;
                default:
                    return super.onTransact(i, parcel, parcel2, i2);
            }
        }

        /* loaded from: classes.dex */
        private static class Proxy implements IUimLpaServiceCallback {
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

            @Override // com.qualcomm.qti.lpa.IUimLpaServiceCallback
            public void uimLpaAddProfileResponse(int i, int i2, int i3) throws RemoteException {
                Parcel obtain = Parcel.obtain();
                Parcel obtain2 = Parcel.obtain();
                try {
                    obtain.writeInterfaceToken(Stub.DESCRIPTOR);
                    obtain.writeInt(i);
                    obtain.writeInt(i2);
                    obtain.writeInt(i3);
                    this.mRemote.transact(1, obtain, obtain2, 0);
                    obtain2.readException();
                } finally {
                    obtain2.recycle();
                    obtain.recycle();
                }
            }

            @Override // com.qualcomm.qti.lpa.IUimLpaServiceCallback
            public void uimLpaEnableProfileResponse(int i, int i2, int i3) throws RemoteException {
                Parcel obtain = Parcel.obtain();
                Parcel obtain2 = Parcel.obtain();
                try {
                    obtain.writeInterfaceToken(Stub.DESCRIPTOR);
                    obtain.writeInt(i);
                    obtain.writeInt(i2);
                    obtain.writeInt(i3);
                    this.mRemote.transact(2, obtain, obtain2, 0);
                    obtain2.readException();
                } finally {
                    obtain2.recycle();
                    obtain.recycle();
                }
            }

            @Override // com.qualcomm.qti.lpa.IUimLpaServiceCallback
            public void uimLpaDisableProfileResponse(int i, int i2, int i3) throws RemoteException {
                Parcel obtain = Parcel.obtain();
                Parcel obtain2 = Parcel.obtain();
                try {
                    obtain.writeInterfaceToken(Stub.DESCRIPTOR);
                    obtain.writeInt(i);
                    obtain.writeInt(i2);
                    obtain.writeInt(i3);
                    this.mRemote.transact(3, obtain, obtain2, 0);
                    obtain2.readException();
                } finally {
                    obtain2.recycle();
                    obtain.recycle();
                }
            }

            @Override // com.qualcomm.qti.lpa.IUimLpaServiceCallback
            public void uimLpaDeleteProfileResponse(int i, int i2, int i3) throws RemoteException {
                Parcel obtain = Parcel.obtain();
                Parcel obtain2 = Parcel.obtain();
                try {
                    obtain.writeInterfaceToken(Stub.DESCRIPTOR);
                    obtain.writeInt(i);
                    obtain.writeInt(i2);
                    obtain.writeInt(i3);
                    this.mRemote.transact(4, obtain, obtain2, 0);
                    obtain2.readException();
                } finally {
                    obtain2.recycle();
                    obtain.recycle();
                }
            }

            @Override // com.qualcomm.qti.lpa.IUimLpaServiceCallback
            public void uimLpaUpdateNicknameResponse(int i, int i2, int i3) throws RemoteException {
                Parcel obtain = Parcel.obtain();
                Parcel obtain2 = Parcel.obtain();
                try {
                    obtain.writeInterfaceToken(Stub.DESCRIPTOR);
                    obtain.writeInt(i);
                    obtain.writeInt(i2);
                    obtain.writeInt(i3);
                    this.mRemote.transact(5, obtain, obtain2, 0);
                    obtain2.readException();
                } finally {
                    obtain2.recycle();
                    obtain.recycle();
                }
            }

            @Override // com.qualcomm.qti.lpa.IUimLpaServiceCallback
            public void uimLpaeUICCMemoryResetResponse(int i, int i2, int i3) throws RemoteException {
                Parcel obtain = Parcel.obtain();
                Parcel obtain2 = Parcel.obtain();
                try {
                    obtain.writeInterfaceToken(Stub.DESCRIPTOR);
                    obtain.writeInt(i);
                    obtain.writeInt(i2);
                    obtain.writeInt(i3);
                    this.mRemote.transact(6, obtain, obtain2, 0);
                    obtain2.readException();
                } finally {
                    obtain2.recycle();
                    obtain.recycle();
                }
            }

            @Override // com.qualcomm.qti.lpa.IUimLpaServiceCallback
            public void uimLpaGetProfilesResponse(int i, int i2, int i3, UimLpaProfile[] uimLpaProfileArr) throws RemoteException {
                Parcel obtain = Parcel.obtain();
                Parcel obtain2 = Parcel.obtain();
                try {
                    obtain.writeInterfaceToken(Stub.DESCRIPTOR);
                    obtain.writeInt(i);
                    obtain.writeInt(i2);
                    obtain.writeInt(i3);
                    obtain.writeTypedArray(uimLpaProfileArr, 0);
                    this.mRemote.transact(Stub.TRANSACTION_uimLpaGetProfilesResponse, obtain, obtain2, 0);
                    obtain2.readException();
                } finally {
                    obtain2.recycle();
                    obtain.recycle();
                }
            }

            @Override // com.qualcomm.qti.lpa.IUimLpaServiceCallback
            public void uimLpaGetEidResponse(int i, int i2, int i3, byte[] bArr) throws RemoteException {
                Parcel obtain = Parcel.obtain();
                Parcel obtain2 = Parcel.obtain();
                try {
                    obtain.writeInterfaceToken(Stub.DESCRIPTOR);
                    obtain.writeInt(i);
                    obtain.writeInt(i2);
                    obtain.writeInt(i3);
                    obtain.writeByteArray(bArr);
                    this.mRemote.transact(Stub.TRANSACTION_uimLpaGetEidResponse, obtain, obtain2, 0);
                    obtain2.readException();
                } finally {
                    obtain2.recycle();
                    obtain.recycle();
                }
            }

            @Override // com.qualcomm.qti.lpa.IUimLpaServiceCallback
            public void uimLpaGetSrvAddrResponse(int i, int i2, int i3, String str, String str2) throws RemoteException {
                Parcel obtain = Parcel.obtain();
                Parcel obtain2 = Parcel.obtain();
                try {
                    obtain.writeInterfaceToken(Stub.DESCRIPTOR);
                    obtain.writeInt(i);
                    obtain.writeInt(i2);
                    obtain.writeInt(i3);
                    obtain.writeString(str);
                    obtain.writeString(str2);
                    this.mRemote.transact(Stub.TRANSACTION_uimLpaGetSrvAddrResponse, obtain, obtain2, 0);
                    obtain2.readException();
                } finally {
                    obtain2.recycle();
                    obtain.recycle();
                }
            }

            @Override // com.qualcomm.qti.lpa.IUimLpaServiceCallback
            public void uimLpaSetSrvAddrResponse(int i, int i2, int i3) throws RemoteException {
                Parcel obtain = Parcel.obtain();
                Parcel obtain2 = Parcel.obtain();
                try {
                    obtain.writeInterfaceToken(Stub.DESCRIPTOR);
                    obtain.writeInt(i);
                    obtain.writeInt(i2);
                    obtain.writeInt(i3);
                    this.mRemote.transact(Stub.TRANSACTION_uimLpaSetSrvAddrResponse, obtain, obtain2, 0);
                    obtain2.readException();
                } finally {
                    obtain2.recycle();
                    obtain.recycle();
                }
            }

            @Override // com.qualcomm.qti.lpa.IUimLpaServiceCallback
            public void uimLpaDownloadProgressIndication(int i, int i2, UimLpaDownloadProgress uimLpaDownloadProgress) throws RemoteException {
                Parcel obtain = Parcel.obtain();
                Parcel obtain2 = Parcel.obtain();
                try {
                    obtain.writeInterfaceToken(Stub.DESCRIPTOR);
                    obtain.writeInt(i);
                    obtain.writeInt(i2);
                    if (uimLpaDownloadProgress != null) {
                        obtain.writeInt(1);
                        uimLpaDownloadProgress.writeToParcel(obtain, 0);
                    } else {
                        obtain.writeInt(0);
                    }
                    this.mRemote.transact(Stub.TRANSACTION_uimLpaDownloadProgressIndication, obtain, obtain2, 0);
                    obtain2.readException();
                } finally {
                    obtain2.recycle();
                    obtain.recycle();
                }
            }

            @Override // com.qualcomm.qti.lpa.IUimLpaServiceCallback
            public void uimLpaRadioStateIndication(int i, int i2) throws RemoteException {
                Parcel obtain = Parcel.obtain();
                Parcel obtain2 = Parcel.obtain();
                try {
                    obtain.writeInterfaceToken(Stub.DESCRIPTOR);
                    obtain.writeInt(i);
                    obtain.writeInt(i2);
                    this.mRemote.transact(Stub.TRANSACTION_uimLpaRadioStateIndication, obtain, obtain2, 0);
                    obtain2.readException();
                } finally {
                    obtain2.recycle();
                    obtain.recycle();
                }
            }

            @Override // com.qualcomm.qti.lpa.IUimLpaServiceCallback
            public void uimLpaConfirmationCodeResponse(int i, int i2, int i3) throws RemoteException {
                Parcel obtain = Parcel.obtain();
                Parcel obtain2 = Parcel.obtain();
                try {
                    obtain.writeInterfaceToken(Stub.DESCRIPTOR);
                    obtain.writeInt(i);
                    obtain.writeInt(i2);
                    obtain.writeInt(i3);
                    this.mRemote.transact(Stub.TRANSACTION_uimLpaConfirmationCodeResponse, obtain, obtain2, 0);
                    obtain2.readException();
                } finally {
                    obtain2.recycle();
                    obtain.recycle();
                }
            }
        }
    }
}
