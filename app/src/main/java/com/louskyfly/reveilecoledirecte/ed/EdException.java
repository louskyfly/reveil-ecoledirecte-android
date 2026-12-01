package com.louskyfly.reveilecoledirecte.ed;

/** Erreur renvoyée par EcoleDirecte ou par le réseau. */
public class EdException extends Exception {
    public final int code;

    public EdException(String message, int code) {
        super(message);
        this.code = code;
    }
}
