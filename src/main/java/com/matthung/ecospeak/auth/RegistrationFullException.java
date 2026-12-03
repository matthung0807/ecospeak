package com.matthung.ecospeak.auth;

public class RegistrationFullException extends RuntimeException {
    public RegistrationFullException() {
        super("Registration capacity has been reached");
    }
}
