package com.louskyfly.reveilecoledirecte.data;

/** Une gare SNCF (code UIC). */
public class TrainStation {
    public final String uic;
    public final String name;

    public TrainStation(String uic, String name) {
        this.uic = uic;
        this.name = name;
    }
}
