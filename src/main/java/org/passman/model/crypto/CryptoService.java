package org.passman.model.crypto;

import org.bouncycastle.crypto.generators.Argon2BytesGenerator;
import org.bouncycastle.crypto.params.Argon2Parameters;
import org.passman.Main;
import org.passman.model.DerivedKeyExpiredException;
import org.passman.model.crypto.bean.EncryptedData;
import org.passman.model.crypto.bean.KeyImpl;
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

public class CryptoService {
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
    public static EncryptedData encryptByPassword(byte[] pwd, byte[] msg, byte[] salt){
        byte[] derivedKey = derive(pwd, salt).getKey();
        return encryptByDerivedKey(derivedKey, msg);
    }
    public static EncryptedData encryptByDerivedKey(byte[] derivedKey, byte[] msg){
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
    public static byte[] decrypt(byte[] key, byte[] iv, byte[] cipherText){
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
    private static KeyImpl derive(byte[] password, byte[] salt){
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

    /**
     * @param result The length must be 16.
     */
    public static void generateSalt(byte[] result){
        if(result.length != SALT_LEN) return;
        new SecureRandom().nextBytes(result);
    }

    public static class AESSupplier implements AutoCloseable{// TODO: 还需要精细考量一下，毕竟是第一次使用AtomicReference类
        private final AtomicReference<KeyImpl> keyRef = new AtomicReference<>();
        private final ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor((r -> {
            Thread t = new Thread(r);
            t.setDaemon(true);
            return t;
        }));
        private final Logger LOGGER = LoggerFactory.getLogger("AESSupplier");
        public AESSupplier(){}
        public AESSupplier(byte[] masterPassword, byte[] salt){
            this.unlock(masterPassword, salt);
        }
        public void unlock(byte[] masterPassword, byte[] salt){
            KeyImpl key = keyRef.get();
            if(key != null) key.clear();
            KeyImpl res = CryptoService.derive(masterPassword, salt);
            keyRef.set(res);
            timer.schedule(res::clear, 1L, TimeUnit.MINUTES);
        }

        /**
         * get the derived key.
         * @return derived key
         */
        public byte[] getKey() throws DerivedKeyExpiredException {
            KeyImpl key = keyRef.get();
            if(key == null) {
                throw new DerivedKeyExpiredException("No Derived key in it.");
            }
            byte[] temp = key.getKey();
            if(temp == null) throw new DerivedKeyExpiredException("The generated derived key is Expired.");
            return temp;
        }
        public boolean existsKey(){
            return keyRef.get() != null;
        }
        public void close(){
            KeyImpl key = this.keyRef.get();
            if(key != null) key.close();
            this.timer.shutdownNow();
        }
    }
}
