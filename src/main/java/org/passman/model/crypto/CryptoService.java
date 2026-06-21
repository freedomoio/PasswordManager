package org.passman.model.crypto;

import org.bouncycastle.crypto.generators.Argon2BytesGenerator;
import org.bouncycastle.crypto.params.Argon2Parameters;

import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.security.*;
import java.util.Arrays;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

public class CryptoService {
    private static final Cipher cipher;
    static{
        try{
            cipher = Cipher.getInstance("AES/GCM/NoPadding");
        } catch (NoSuchPaddingException | NoSuchAlgorithmException e) {
            throw new RuntimeException(e);
        }
    }
    public static EncryptedData encrypt(byte[] password, byte[] msg, byte[] salt){
        try{
            SecretKey key = derive(password, salt);
            byte[] iv = new byte[12];
            new SecureRandom().nextBytes(iv);
            GCMParameterSpec spec = new GCMParameterSpec(12, iv);

            cipher.init(Cipher.ENCRYPT_MODE, key, spec);
            byte[] res = cipher.doFinal(msg);
            return new EncryptedData(iv, res);
        }catch(InvalidKeyException | InvalidAlgorithmParameterException | IllegalBlockSizeException |
               BadPaddingException e){
            throw new RuntimeException(e);
        }
    }
    // get the derived key
    private static SecretKey derive(byte[] password, byte[] salt){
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
        return new SecretKeySpec(key, "AES");
    }
    public static byte[] generateSalt(){
        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        return salt;
    }
    public static void generateSalt(byte[] result){
        new SecureRandom().nextBytes(result);
    }

    public static class AESSupplier{// TODO: 还需要精细考量一下，毕竟是第一次使用AtomicReference类
        private final AtomicReference<Key> keyRef = new AtomicReference<>();
        private final ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor();
        public AESSupplier(){}
        public AESSupplier(byte[] masterPassword, byte[] salt){
            this.unlock(masterPassword, salt);
        }
        public void unlock(byte[] masterPassword, byte[] salt){
            if(!keyRef.get().isCleared()) return;
            SecretKey key = CryptoService.derive(masterPassword, salt);
            Key res = new Key(key.getEncoded());
            keyRef.set(res);
            timer.schedule(res::clear, 1L, TimeUnit.MINUTES);
        }
        public byte[] getKey(){
            return keyRef.get().getKey();
        }

        private static class Key {
            private final byte[] key;
            public byte[] getKey() {
                return cleared ? null : this.key.clone();
            }
            private boolean cleared = false;
            public Key(byte[] key){
                this.key = key;
            }

            public void clear() {
                Arrays.fill(key, (byte) 0);
                this.cleared = true;
            }
            public boolean isCleared(){
                return this.cleared;
            }
        }
    }
}
