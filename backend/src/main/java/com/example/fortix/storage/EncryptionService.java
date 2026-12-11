package com.example.fortix.storage;

import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class EncryptionService {

    public record Encrypted(byte[] data, byte[] encryptedKey, byte[] keyIv, byte[] fileIv) {}

    private final byte[] masterKey;
    private final SecureRandom random = new SecureRandom();

    public EncryptionService(@Value("${app.master-key}") String key) {
        masterKey = Base64.getDecoder().decode(key);
        if (masterKey.length != 32) throw new IllegalStateException("MASTER_KEY must be 32 bytes");
    }

    public Encrypted encrypt(byte[] plain) throws Exception {
        byte[] fileKey = randomBytes(32), fileIv = randomBytes(12), keyIv = randomBytes(12);
        return new Encrypted(
            aes(Cipher.ENCRYPT_MODE, fileKey, fileIv, plain),
            aes(Cipher.ENCRYPT_MODE, masterKey, keyIv, fileKey),
            keyIv, fileIv);
    }

    private byte[] aes(int mode, byte[] key, byte[] iv, byte[] input) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, iv));
        return cipher.doFinal(input);
    }

    private byte[] randomBytes(int length) {
        byte[] bytes = new byte[length];
        random.nextBytes(bytes);
        return bytes;
    }

    public byte[] decrypt(byte[] data, byte[] encryptedKey, byte[] keyIv, byte[] fileIv) throws Exception {
        byte[] fileKey = aes(Cipher.DECRYPT_MODE, masterKey, keyIv, encryptedKey);
        return aes(Cipher.DECRYPT_MODE, fileKey, fileIv, data);
    }
}