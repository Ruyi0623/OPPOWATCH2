package com.zcode.fanqie;

import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;

import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * 番茄 App 阅读协议用到的密码学原语：
 * MD5 / SM3 / AES-128-CBC / SIMON-128/128（X-Argus 混淆）。
 * 全部为纯 Java 实现，可在桌面 JDK 上先行验证。
 */
final class FqCrypto {
    static final byte[] HARD_KEY = hex("ac25c67ddd8f38c1b37a2348828e222e");
    private static final byte[] SIGN_KEY =
            hex("ac1adaae95a7af94a5114ab3b3a97dd80050aa0a39314c40528caec95256c28c");

    private FqCrypto() {}

    // ---------------------------------------------------------------- 基础

    static byte[] md5(byte[] data) {
        try {
            return MessageDigest.getInstance("MD5").digest(data);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    static byte[] aes(byte[] key, byte[] iv, byte[] data, boolean encrypt) {
        try {
            Cipher c = Cipher.getInstance("AES/CBC/PKCS5Padding");
            c.init(encrypt ? Cipher.ENCRYPT_MODE : Cipher.DECRYPT_MODE,
                    new SecretKeySpec(key, "AES"), new IvParameterSpec(iv));
            return c.doFinal(data);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    static String b64(byte[] data) {
        return Base64.getEncoder().encodeToString(data);
    }

    static byte[] unb64(String s) {
        return Base64.getDecoder().decode(s);
    }

    static byte[] hex(String s) {
        int n = s.length();
        byte[] out = new byte[n / 2];
        for (int i = 0; i < n; i += 2) {
            out[i / 2] = (byte) Integer.parseInt(s.substring(i, i + 2), 16);
        }
        return out;
    }

    static String hex(byte[] data) {
        StringBuilder sb = new StringBuilder(data.length * 2);
        for (byte b : data) sb.append(String.format("%02x", b & 0xff));
        return sb.toString();
    }

    static byte[] utf8(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    /** 十进制字符串 -> 8 字节小端（19 位设备号也不会丢精度）。 */
    static byte[] le64(String decimal) {
        BigInteger n = new BigInteger(decimal);
        byte[] out = new byte[8];
        for (int i = 0; i < 8; i++) {
            out[i] = n.and(BigInteger.valueOf(0xff)).byteValue();
            n = n.shiftRight(8);
        }
        return out;
    }

    static byte[] pkcs7(byte[] data) {
        int pad = 16 - (data.length % 16);
        byte[] out = new byte[data.length + pad];
        System.arraycopy(data, 0, out, 0, data.length);
        for (int i = data.length; i < out.length; i++) out[i] = (byte) pad;
        return out;
    }

    // ---------------------------------------------------------------- 64 位工具

    static long left(long x, int bits) {
        return (x << bits) | (x >>> (64 - bits));
    }

    static long right(long x, int bits) {
        return left(x, 64 - bits);
    }

    static long[] words(byte[] data) {
        int n = data.length / 8;
        long[] out = new long[n];
        for (int i = 0; i < n; i++) {
            long v = 0;
            for (int j = 0; j < 8; j++) {
                v |= (data[i * 8 + j] & 0xffL) << (8 * j);
            }
            out[i] = v;
        }
        return out;
    }

    static byte[] packWords(long[] values) {
        byte[] out = new byte[values.length * 8];
        for (int i = 0; i < values.length; i++) {
            long v = values[i];
            for (int j = 0; j < 8; j++) {
                out[i * 8 + j] = (byte) (v >>> (8 * j));
            }
        }
        return out;
    }

    // ---------------------------------------------------------------- SM3

    static byte[] sm3(byte[] input) {
        int[] v = {
                0x7380166f, 0x4914b2b9, 0x172442d7, 0xda8a0600,
                0xa96f30bc, 0x163138aa, 0xe38dee4d, 0xb0fb0e4e
        };
        long bitLen = (long) input.length * 8;
        int padLen = (56 - (input.length + 1) % 64 + 64) % 64;
        byte[] msg = new byte[input.length + 1 + padLen + 8];
        System.arraycopy(input, 0, msg, 0, input.length);
        msg[input.length] = (byte) 0x80;
        for (int i = 0; i < 8; i++) {
            msg[msg.length - 1 - i] = (byte) (bitLen >>> (8 * i));
        }

        int[] w = new int[68];
        int[] w1 = new int[64];
        for (int off = 0; off < msg.length; off += 64) {
            for (int i = 0; i < 16; i++) {
                w[i] = ((msg[off + i * 4] & 0xff) << 24)
                        | ((msg[off + i * 4 + 1] & 0xff) << 16)
                        | ((msg[off + i * 4 + 2] & 0xff) << 8)
                        | (msg[off + i * 4 + 3] & 0xff);
            }
            for (int i = 16; i < 68; i++) {
                w[i] = p1(w[i - 16] ^ w[i - 9] ^ rol(w[i - 3], 15))
                        ^ rol(w[i - 13], 7) ^ w[i - 6];
            }
            for (int i = 0; i < 64; i++) w1[i] = w[i] ^ w[i + 4];

            int a = v[0], b = v[1], c = v[2], d = v[3];
            int e = v[4], f = v[5], g = v[6], h = v[7];
            for (int j = 0; j < 64; j++) {
                int t = j < 16 ? 0x79cc4519 : 0x7a879d8a;
                int ss1 = rol(rol(a, 12) + e + rol(t, j), 7);
                int ss2 = ss1 ^ rol(a, 12);
                int ff = j < 16 ? (a ^ b ^ c) : ((a & b) | (a & c) | (b & c));
                int gg = j < 16 ? (e ^ f ^ g) : ((e & f) | (~e & g));
                int tt1 = ff + d + ss2 + w1[j];
                int tt2 = gg + h + ss1 + w[j];
                d = c;
                c = rol(b, 9);
                b = a;
                a = tt1;
                h = g;
                g = rol(f, 19);
                f = e;
                e = p0(tt2);
            }
            v[0] ^= a;
            v[1] ^= b;
            v[2] ^= c;
            v[3] ^= d;
            v[4] ^= e;
            v[5] ^= f;
            v[6] ^= g;
            v[7] ^= h;
        }

        byte[] out = new byte[32];
        for (int i = 0; i < 8; i++) {
            out[i * 4] = (byte) (v[i] >>> 24);
            out[i * 4 + 1] = (byte) (v[i] >>> 16);
            out[i * 4 + 2] = (byte) (v[i] >>> 8);
            out[i * 4 + 3] = (byte) v[i];
        }
        return out;
    }

    private static int rol(int x, int n) {
        n &= 31;
        return (x << n) | (x >>> (32 - n));
    }

    private static int p0(int x) {
        return x ^ rol(x, 9) ^ rol(x, 17);
    }

    private static int p1(int x) {
        return x ^ rol(x, 15) ^ rol(x, 23);
    }

    // ---------------------------------------------------------------- SIMON-128/128

    static byte[] simon(byte[] data, byte[] key) {
        long[] rk = new long[72];
        long[] kw = words(key);
        System.arraycopy(kw, 0, rk, 0, kw.length);
        int filled = kw.length;
        while (filled < 72) {
            int i = filled;
            long t = right(rk[i - 1], 3) ^ rk[i - 3];
            long bit = (0x3dc94c3a046d678bL >>> ((i - 4) % 62)) & 1L;
            rk[i] = (~rk[i - 4] ^ t ^ right(t, 1) ^ bit ^ 3L);
            filled++;
        }

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (int off = 0; off < data.length; off += 16) {
            long[] w = words(slice(data, off, 16));
            long a = w[0], b = w[1];
            for (long k : rk) {
                long na = b;
                long nb = a ^ (left(b, 1) & left(b, 8)) ^ left(b, 2) ^ k;
                a = na;
                b = nb;
            }
            byte[] block = packWords(new long[]{a, b});
            out.write(block, 0, block.length);
        }
        return out.toByteArray();
    }

    static byte[] slice(byte[] data, int off, int len) {
        byte[] out = new byte[len];
        System.arraycopy(data, off, out, 0, Math.min(len, data.length - off));
        return out;
    }

    // ---------------------------------------------------------------- 协议加解密

    /** registerkey 的 content：AES(le64(device_id) || le64(0))，iv 拼在前面。 */
    static String buildRegisterContent(String deviceId, String ivText) {
        byte[] iv = utf8(ivText);
        byte[] plain = new byte[16];
        System.arraycopy(le64(deviceId), 0, plain, 0, 8);
        System.arraycopy(le64("0"), 0, plain, 8, 8);
        byte[] ct = aes(HARD_KEY, iv, plain, true);
        byte[] out = new byte[16 + ct.length];
        System.arraycopy(iv, 0, out, 0, 16);
        System.arraycopy(ct, 0, out, 16, ct.length);
        return b64(out);
    }

    /** 服务端 key：base64(iv || AES(v1_key_hex))，用硬编码 key 解出 v1。 */
    static String decryptServerKey(String keyB64) {
        byte[] raw = unb64(keyB64);
        byte[] iv = slice(raw, 0, 16);
        byte[] ct = slice(raw, 16, raw.length - 16);
        return hex(aes(HARD_KEY, iv, ct, false)).toUpperCase();
    }

    /** 正文：base64(iv || AES(正文))，解完按需 gunzip。 */
    static byte[] decryptContent(String contentB64, String v1KeyHex) {
        byte[] raw = unb64(contentB64);
        byte[] iv = slice(raw, 0, 16);
        byte[] ct = slice(raw, 16, raw.length - 16);
        byte[] plain = aes(hex(v1KeyHex.toLowerCase()), iv, ct, false);
        if (plain.length > 2 && (plain[0] & 0xff) == 0x1f && (plain[1] & 0xff) == 0x8b) {
            try {
                java.util.zip.GZIPInputStream in =
                        new java.util.zip.GZIPInputStream(new java.io.ByteArrayInputStream(plain));
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                in.close();
                return out.toByteArray();
            } catch (Exception ignored) {
                // 解压失败就返回原始数据
            }
        }
        if (plain.length > 2 && (plain[0] & 0xff) == 0x78) {
            try {
                java.util.zip.InflaterInputStream in =
                        new java.util.zip.InflaterInputStream(new java.io.ByteArrayInputStream(plain));
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                in.close();
                return out.toByteArray();
            } catch (Exception ignored) {
            }
        }
        return plain;
    }

    // ---------------------------------------------------------------- X-Argus 内部

    static byte[] signKey() {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(SIGN_KEY, 0, SIGN_KEY.length);
        out.write(hex("f281616f"), 0, 4);
        out.write(SIGN_KEY, 0, SIGN_KEY.length);
        return sm3(out.toByteArray());
    }

    static byte[] magicPrefix() {
        return hex("f2f7fcfff2f7fcff");
    }

    static byte[] argusRsaKey() {
        return md5(slice(SIGN_KEY, 0, 16));
    }

    static byte[] argusRsaIv() {
        return md5(slice(SIGN_KEY, 16, 16));
    }
}
