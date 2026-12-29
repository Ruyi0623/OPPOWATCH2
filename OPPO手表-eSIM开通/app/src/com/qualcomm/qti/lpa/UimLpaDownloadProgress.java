package com.qualcomm.qti.lpa;

import android.os.Parcel;
import android.os.Parcelable;

/* loaded from: classes.dex */
public class UimLpaDownloadProgress implements Parcelable {
    public static final Parcelable.Creator<UimLpaDownloadProgress> CREATOR = new Parcelable.Creator<UimLpaDownloadProgress>() { // from class: com.qualcomm.qti.lpa.UimLpaDownloadProgress.1
        /* JADX WARN: Can't rename method to resolve collision */
        @Override // android.os.Parcelable.Creator
        public UimLpaDownloadProgress createFromParcel(Parcel parcel) {
            return new UimLpaDownloadProgress(parcel);
        }

        /* JADX WARN: Can't rename method to resolve collision */
        @Override // android.os.Parcelable.Creator
        public UimLpaDownloadProgress[] newArray(int i) {
            return new UimLpaDownloadProgress[i];
        }
    };
    private int cause;
    private int profilePolicyMask;
    private String profile_name;
    private int progress;
    private int status;
    private boolean userConsent;

    public UimLpaDownloadProgress() {
    }

    public UimLpaDownloadProgress(int i, int i2, int i3) {
        this.status = i;
        this.cause = i2;
        this.progress = i3;
    }

    public void setStatus(int i) {
        this.status = i;
    }

    public void setProfileName(String str) {
        this.profile_name = str;
    }

    public int getStatus() {
        return this.status;
    }

    public void setProgress(int i) {
        this.progress = i;
    }

    public int getProgress() {
        return this.progress;
    }

    public void setCause(int i) {
        this.cause = i;
    }

    public int getCause() {
        return this.cause;
    }

    public void setProfilePolicyMask(int i) {
        this.profilePolicyMask = i;
    }

    public int getProfilePolicyMask() {
        return this.profilePolicyMask;
    }

    public void setUserConsent(boolean z) {
        this.userConsent = z;
    }

    public boolean getUserConsent() {
        return this.userConsent;
    }

    public UimLpaDownloadProgress(Parcel parcel) {
        this.status = parcel.readInt();
        this.cause = parcel.readInt();
        this.progress = parcel.readInt();
        this.profilePolicyMask = parcel.readInt();
        this.userConsent = parcel.readByte() != 0;
    }

    @Override // android.os.Parcelable
    public int describeContents() {
        return 0;
    }

    @Override // android.os.Parcelable
    public void writeToParcel(Parcel parcel, int i) {
        parcel.writeInt(this.status);
        parcel.writeInt(this.cause);
        parcel.writeInt(this.progress);
        parcel.writeInt(this.profilePolicyMask);
        parcel.writeByte((byte) (this.userConsent ? 1 : 0));
    }
}
