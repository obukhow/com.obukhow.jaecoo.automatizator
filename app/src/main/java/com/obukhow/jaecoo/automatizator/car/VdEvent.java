package com.obukhow.jaecoo.automatizator.car;

import android.os.Bundle;
import android.os.Parcel;
import android.os.Parcelable;
import android.os.SystemClock;

/** Parcel layout matches Desay IVDBus events on the head unit. */
public class VdEvent implements Parcelable {
    public static final Creator<VdEvent> CREATOR = new Creator<VdEvent>() {
        @Override
        public VdEvent createFromParcel(Parcel in) {
            return new VdEvent(in);
        }

        @Override
        public VdEvent[] newArray(int size) {
            return new VdEvent[size];
        }
    };

    private final int id;
    private Bundle payload;
    private int threadType;
    private long timeMillis;

    public VdEvent(int id, Bundle payload) {
        this.id = id;
        this.payload = payload;
    }

    private VdEvent(Parcel parcel) {
        id = parcel.readInt();
        payload = parcel.readBundle(VdEvent.class.getClassLoader());
        threadType = parcel.readInt();
        timeMillis = parcel.readLong();
    }

    public void stamp() {
        timeMillis = SystemClock.elapsedRealtime();
    }

    public int getId() {
        return id;
    }

    public Bundle getPayload() {
        return payload;
    }

    @Override
    public int describeContents() {
        return 0;
    }

    @Override
    public void writeToParcel(Parcel parcel, int flags) {
        parcel.writeInt(id);
        parcel.writeBundle(payload);
        parcel.writeInt(threadType);
        parcel.writeLong(timeMillis);
    }
}
