package org.passman.service;

public interface KeyProvider {
    /**
     * Get password from the specific stream.
     * @return null if no password
     */
    byte[] getPassword();
}
