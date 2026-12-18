package de.mediathek.rekorder.core;

/** Fehler, bei dem ein erneuter Versuch sinnlos ist. */
public class FatalException extends Exception {
    public FatalException(String msg) { super(msg); }
    public FatalException(String msg, Throwable cause) { super(msg, cause); }
}
