package org.passman.model;

public class DerivedKeyExpiredException extends RuntimeException {
    public DerivedKeyExpiredException(String message) {
        super(message);
    }
    public DerivedKeyExpiredException(){ super(); }
}
