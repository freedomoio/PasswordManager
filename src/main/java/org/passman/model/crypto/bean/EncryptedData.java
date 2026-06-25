package org.passman.model.crypto.bean;

/**
 *
 * @param iv         length = 12
 * @param cipherText length is variable
 */
public record EncryptedData(byte[] iv, byte[] cipherText) {
    public static final int IV_LEN = 12;
    public byte[] getData(){
        byte[] res = new byte[iv.length+cipherText.length];
        System.arraycopy(iv, 0, res, 0, IV_LEN);
        System.arraycopy(cipherText, 0, res, IV_LEN, cipherText.length);
        return res;
    }
}
