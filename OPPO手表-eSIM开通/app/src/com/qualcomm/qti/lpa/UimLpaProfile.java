package com.qualcomm.qti.lpa;

import android.os.Parcel;
import android.os.Parcelable;
import java.util.Arrays;

/* loaded from: classes.dex */
public class UimLpaProfile implements Parcelable {
    public static final Parcelable.Creator<UimLpaProfile> CREATOR = new Parcelable.Creator<UimLpaProfile>() { // from class: com.qualcomm.qti.lpa.UimLpaProfile.1
        /* JADX WARN: Can't rename method to resolve collision */
        @Override // android.os.Parcelable.Creator
        public UimLpaProfile createFromParcel(Parcel parcel) {
            return new UimLpaProfile(parcel);
        }

        /* JADX WARN: Can't rename method to resolve collision */
        @Override // android.os.Parcelable.Creator
        public UimLpaProfile[] newArray(int i) {
            return new UimLpaProfile[i];
        }
    };
    public final int UIM_LPA_ICON_TYPE_JPEG = 0;
    public final int UIM_LPA_ICON_TYPE_PNG = 1;
    public byte[] iccid;
    public byte[] icon;
    public int iconType;
    public String nickname;
    public boolean nicknamePresent;
    public int profileClass;
    public String profileName;
    public boolean profileNamePresent;
    public int profilePolicyMask;
    public boolean profileState;
    public String spnName;
    public boolean spnNamePresent;

    public UimLpaProfile() {
    }

    public UimLpaProfile(Parcel parcel) {
        this.profileNamePresent = parcel.readInt() != 0;
        if (this.profileNamePresent) {
            this.profileName = parcel.readString();
        }
        this.nicknamePresent = parcel.readInt() != 0;
        if (this.nicknamePresent) {
            this.nickname = parcel.readString();
        }
        this.profileState = parcel.readInt() != 0;
        int readInt = parcel.readInt();
        if (readInt > 0) {
            this.iccid = new byte[readInt];
            parcel.readByteArray(this.iccid);
        }
        this.spnNamePresent = parcel.readInt() != 0;
        if (this.spnNamePresent) {
            this.spnName = parcel.readString();
        }
        this.iconType = parcel.readInt();
        int readInt2 = parcel.readInt();
        if (readInt2 > 0) {
            this.icon = new byte[readInt2];
            parcel.readByteArray(this.icon);
        }
        this.profileClass = parcel.readInt();
        this.profilePolicyMask = parcel.readInt();
    }

    @Override // android.os.Parcelable
    public int describeContents() {
        return 0;
    }

    @Override // android.os.Parcelable
    public void writeToParcel(Parcel parcel, int i) {
        if (this.profileName != null) {
            parcel.writeInt(1);
            parcel.writeString(this.profileName);
        } else {
            parcel.writeInt(0);
        }
        if (this.nickname != null) {
            parcel.writeInt(1);
            parcel.writeString(this.nickname);
        } else {
            parcel.writeInt(0);
        }
        parcel.writeInt(this.profileState ? 1 : 0);
        if (this.iccid != null) {
            parcel.writeInt(this.iccid.length);
            parcel.writeByteArray(this.iccid);
        } else {
            parcel.writeInt(0);
        }
        if (this.spnName != null) {
            parcel.writeInt(1);
            parcel.writeString(this.spnName);
        } else {
            parcel.writeInt(0);
        }
        parcel.writeInt(this.iconType);
        if (this.icon != null) {
            parcel.writeInt(this.icon.length);
            parcel.writeByteArray(this.icon);
        } else {
            parcel.writeInt(0);
        }
        parcel.writeInt(this.profileClass);
        parcel.writeInt(this.profilePolicyMask);
    }

    public void setProfileState(boolean z) {
        this.profileState = z;
    }

    public boolean getProfileState() {
        return this.profileState;
    }

    public void setNickname(String str) {
        this.nickname = str;
    }

    public String getNickname() {
        return this.nickname;
    }

    public void setProfilename(String str) {
        this.profileName = str;
    }

    public String getProfileName() {
        return this.profileName;
    }

    public void setIccid(byte[] bArr) {
        if (bArr != null) {
            this.iccid = Arrays.copyOf(bArr, bArr.length);
        }
    }

    public byte[] geticcid() {
        return this.iccid;
    }

    public void setSpnName(String str) {
        this.spnName = str;
    }

    public String getSpnName() {
        return this.spnName;
    }

    public void setIconType(int i) {
        this.iconType = i;
    }

    public int getIconType() {
        return this.iconType;
    }

    public void setIcon(byte[] bArr) {
        if (bArr != null) {
            this.icon = Arrays.copyOf(bArr, bArr.length);
        }
    }

    public byte[] getIcon() {
        return this.icon;
    }

    public void setProfileClass(int i) {
        this.profileClass = i;
    }

    public int getProfileClass() {
        return this.profileClass;
    }

    public void setProfilePolicy(int i) {
        this.profilePolicyMask = i;
    }

    public int getProfilePolicy() {
        return this.profilePolicyMask;
    }

    public String toString() {
        if (this.profileName != null) {
            return this.profileName.toString();
        }
        return new String("No name");
    }
}
