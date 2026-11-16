package org.passman.service;

import org.passman.model.crypto.bean.EncryptedData;
import org.passman.model.crypto.bean.KeyImpl;

import java.security.SecureRandom;

public interface CryptoService {
    EncryptedData encryptByPassword(byte[] pwd, byte[] msg, byte[] salt);
    EncryptedData encryptByDerivedKey(byte[] derivedKey, byte[] msg);
    byte[] decrypt(byte[] key, byte[] iv, byte[] cipherText);
    KeyImpl derive(byte[] password, byte[] salt);
    default void generateSalt(byte[] result){
        if(result == null || result.length != getSaltLength()) return;
        new SecureRandom().nextBytes(result);
    }
    int getSaltLength();

}
