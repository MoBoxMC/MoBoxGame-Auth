package org.moboxmc.MoBoxGame.Auth.Security;

import javax.crypto.SecretKey;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * PBKDF2WithHmacSHA256 密码哈希。
 *
 * 存储格式：pbkdf2_sha256$1$迭代次数$盐$哈希。
 * 哈希和明文只存在于方法调用栈中，不写入日志。
 */
public final class PasswordHasher {
    private static final String PREFIX = "pbkdf2_sha256";
    private static final String VERSION = "1";
    private static final String ALGORITHM = "PBKDF2WithHmacSHA256";
    private static final int MAX_ENCODED_ITERATIONS = 5000000;

    private final int iterations;
    private final int saltBytes;
    private final int keyLengthBits;
    private final SecureRandom random;

    public PasswordHasher(int iterations, int saltBytes, int keyLengthBits) {
        if (iterations < 1 || saltBytes < 8 || keyLengthBits < 128 || keyLengthBits % 8 != 0) {
            throw new IllegalArgumentException("密码哈希参数不合法");
        }
        this.iterations = iterations;
        this.saltBytes = saltBytes;
        this.keyLengthBits = keyLengthBits;
        this.random = new SecureRandom();
    }

    public String hash(String password) {
        if (password == null) {
            throw new IllegalArgumentException("密码不能为空");
        }
        byte[] salt = new byte[saltBytes];
        random.nextBytes(salt);
        byte[] derived = derive(password,salt,iterations,keyLengthBits);
        Base64.Encoder encoder = Base64.getEncoder();
        return PREFIX + "$" + VERSION
                + "$" + iterations
                + "$" + encoder.encodeToString(salt)
                + "$" + encoder.encodeToString(derived);
    }

    public boolean verify(String password, String encoded) {
        if (password == null || encoded == null) {
            return false;
        }
        String[] parts = encoded.split("\\$", -1);
        if (parts.length != 5 || !PREFIX.equals(parts[0]) || !VERSION.equals(parts[1])) {
            return false;
        }
        int encodedIterations;
        try {
            encodedIterations = Integer.parseInt(parts[2]);
            if (encodedIterations < 1 || encodedIterations > MAX_ENCODED_ITERATIONS) {
                return false;
            }
            byte[] salt = Base64.getDecoder().decode(parts[3]);
            byte[] expected = Base64.getDecoder().decode(parts[4]);
            if (salt.length < 8 || expected.length < 16) {
                return false;
            }
            byte[] actual = derive(password,salt,encodedIterations,expected.length * 8);
            return MessageDigest.isEqual(expected,actual);
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    public boolean needsUpgrade(String encoded) {
        if (encoded == null) {
            return true;
        }
        String[] parts = encoded.split("\\$", -1);
        if (parts.length != 5 || !PREFIX.equals(parts[0]) || !VERSION.equals(parts[1])) {
            return true;
        }
        try {
            int storedIterations = Integer.parseInt(parts[2]);
            byte[] salt = Base64.getDecoder().decode(parts[3]);
            byte[] hash = Base64.getDecoder().decode(parts[4]);
            return storedIterations < iterations
                    || salt.length < saltBytes
                    || hash.length * 8 < keyLengthBits;
        } catch (IllegalArgumentException e) {
            return true;
        }
    }

    private byte[] derive(String password, byte[] salt, int useIterations, int useKeyLengthBits) {
        char[] chars = password.toCharArray();
        PBEKeySpec spec = new PBEKeySpec(chars,salt,useIterations,useKeyLengthBits);
        try {
            SecretKeyFactory factory = SecretKeyFactory.getInstance(ALGORITHM);
            SecretKey key = factory.generateSecret(spec);
            return key.getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("当前 Java 运行时不支持 " + ALGORITHM,e);
        } finally {
            spec.clearPassword();
            java.util.Arrays.fill(chars,'\u0000');
        }
    }
}