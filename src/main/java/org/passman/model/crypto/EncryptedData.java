package org.passman.model.crypto;

public record EncryptedData(byte[] iv, byte[] cipherText) {
}
