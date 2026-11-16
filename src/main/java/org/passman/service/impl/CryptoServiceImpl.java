package org.passman.service.impl;

import org.bouncycastle.crypto.generators.Argon2BytesGenerator;
import org.bouncycastle.crypto.params.Argon2Parameters;
import org.passman.model.DerivedKeyExpiredException;
import org.passman.model.crypto.bean.EncryptedData;
import org.passman.model.crypto.bean.KeyImpl;
import org.passman.service.CryptoService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.security.*;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

public class CryptoServiceImpl implements CryptoService {
    private static final Cipher cipher;
    public static final int IV_LEN = 12;
    public static final int SALT_LEN = 16;
    static{
        try{
            cipher = Cipher.getInstance("AES/GCM/NoPadding");
        } catch (NoSuchPaddingException | NoSuchAlgorithmException e) {
            throw new RuntimeException(e);
        }
    }
    public EncryptedData encryptByPassword(byte[] pwd, byte[] msg, byte[] salt){
        try(KeyImpl key = derive(pwd, salt)){
            byte[] derivedKey = key.getKey();
            return encryptByDerivedKey(derivedKey, msg);
        }
    }
    public EncryptedData encryptByDerivedKey(byte[] derivedKey, byte[] msg){
        try{
            byte[] iv = new byte[IV_LEN];
            new SecureRandom().nextBytes(iv);
            GCMParameterSpec spec = new GCMParameterSpec(128, iv);

            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(derivedKey, "AES"), spec);
            byte[] res = cipher.doFinal(msg);
            return new EncryptedData(iv, res);
        }catch(InvalidKeyException | InvalidAlgorithmParameterException | IllegalBlockSizeException |
               BadPaddingException e){
            throw new RuntimeException(e);
        }
    }
    public byte[] decrypt(byte[] key, byte[] iv, byte[] cipherText){
        if(key == null || iv == null || cipherText == null) return null;
        try{
            GCMParameterSpec spec = new GCMParameterSpec(128, iv);
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"), spec);
            return cipher.doFinal(cipherText);
        } catch (InvalidKeyException | IllegalBlockSizeException | BadPaddingException |
                 InvalidAlgorithmParameterException e) {
            throw new RuntimeException(e);
        }
    }
    // get the derived key
    public KeyImpl derive(byte[] password, byte[] salt){
        Argon2Parameters params = new Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
                .withSalt(salt)
                .withIterations(3)
                .withParallelism(1)// serial
                .withMemoryAsKB(65536)
                .build();
        Argon2BytesGenerator gen = new Argon2BytesGenerator();
        gen.init(params);
        byte[] key = new byte[32];// 256
        gen.generateBytes(password, key);
        return new KeyImpl(key);
    }
    @Deprecated(since = "0.5")
    public static byte[] generateSalt(){
        byte[] salt = new byte[SALT_LEN];
        new SecureRandom().nextBytes(salt);
        return salt;
    }

    @Override
    public int getSaltLength() {
        return SALT_LEN;
    }
}
