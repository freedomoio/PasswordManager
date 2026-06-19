package org.passman.model.crypto;

import org.bouncycastle.crypto.generators.Argon2BytesGenerator;
import org.bouncycastle.crypto.params.Argon2Parameters;

import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.*;

public class CryptoService {
    private static final Cipher cipher;
    static{
        try{
            cipher = Cipher.getInstance("AES/GCM/NoPadding");
        } catch (NoSuchPaddingException | NoSuchAlgorithmException e) {
            throw new RuntimeException(e);
        }
    }
    public static EncryptedData encrypt(String password, String msg, byte[] salt){
        try{
            SecretKey key = derive(password, salt);
            byte[] iv = new byte[12];
            new SecureRandom().nextBytes(iv);
            GCMParameterSpec spec = new GCMParameterSpec(12, iv);

            cipher.init(Cipher.ENCRYPT_MODE, key, spec);
            byte[] res = cipher.doFinal(msg.getBytes(StandardCharsets.UTF_8));
            return new EncryptedData(iv, res);
        }catch(InvalidKeyException | InvalidAlgorithmParameterException | IllegalBlockSizeException |
               BadPaddingException e){
            throw new RuntimeException(e);
        }
    }
    private static SecretKey derive(String password, byte[] salt){
        Argon2Parameters params = new Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
                .withSalt(salt)
                .withIterations(3)
                .withParallelism(1)// serial
                .withMemoryAsKB(65536)
                .build();
        Argon2BytesGenerator gen = new Argon2BytesGenerator();
        gen.init(params);
        byte[] key = new byte[32];// 256
        gen.generateBytes(password.getBytes(), key);
        return new SecretKeySpec(key, "AES");
    }
    public static byte[] generateSalt(){
        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        return salt;
    }
}
