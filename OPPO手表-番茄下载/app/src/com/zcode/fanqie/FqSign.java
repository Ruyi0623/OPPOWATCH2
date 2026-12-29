package com.zcode.fanqie;

import java.io.ByteArrayOutputStream;
import java.security.SecureRandom;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 四神签名（X-Argus / X-Ladon / X-Khronos / X-Ss-Req-Ticket）的 Java 实现。
 * 算法来自公开的 TikTok-Encryption 协议研究，按番茄 App（aid=1967）参数适配。
 */
final class FqSign {
    private static final SecureRandom RANDOM = new SecureRandom();

    private FqSign() {}

    static Map<String, String> headers(String url, String body, long nowMs,
                                       String deviceId, String versionName) {
        String query = queryOf(url);
        long seconds = nowMs / 1000L;
        byte[] nonce = new byte[4];
        RANDOM.nextBytes(nonce);
        int randomValue = RANDOM.nextInt(0x7fffffff);

        Map<String, String> out = new LinkedHashMap<>();
        out.put("x-argus", argus(query, body == null ? "" : body, seconds, randomValue,
                deviceId, versionName));
        out.put("x-ladon", ladon(seconds, nonce));
        out.put("x-khronos", String.valueOf(seconds));
        out.put("x-ss-req-ticket", String.valueOf(nowMs));
        if (body != null && !body.isEmpty()) {
            out.put("X-SS-STUB", FqCrypto.hex(FqCrypto.md5(FqCrypto.utf8(body))));
        }
        return out;
    }

    private static String queryOf(String url) {
        int q = url.indexOf('?');
        return q < 0 ? "" : url.substring(q + 1);
    }

    // ---------------------------------------------------------------- X-Argus

    private static String argus(String query, String body, long seconds, int randomValue,
                                String deviceId, String versionName) {
        byte[] bodyHashInput = body.isEmpty() ? new byte[16] : FqCrypto.md5(FqCrypto.utf8(body));
        byte[] queryHashInput = query.isEmpty() ? new byte[16] : FqCrypto.utf8(query);
        byte[] f13 = first6(FqCrypto.sm3(bodyHashInput));
        byte[] f14 = first6(FqCrypto.sm3(queryHashInput));

        ByteArrayOutputStream pb = new ByteArrayOutputStream();
        varintField(pb, 1, 0x20200929L * 2);
        varintField(pb, 2, 2);
        varintField(pb, 3, randomValue & 0xffffffffL);
        bytesField(pb, 4, FqCrypto.utf8("1967"));
        bytesField(pb, 5, FqCrypto.utf8(deviceId == null ? "" : deviceId));
        bytesField(pb, 6, FqCrypto.utf8("1611921764"));
        bytesField(pb, 7, FqCrypto.utf8(versionName == null ? "" : versionName));
        bytesField(pb, 8, FqCrypto.utf8("v04.04.05-ov-android"));
        varintField(pb, 9, 134744640);
        bytesField(pb, 10, new byte[8]);
        varintField(pb, 11, 0);
        varintField(pb, 12, seconds * 2);
        bytesField(pb, 13, f13);
        bytesField(pb, 14, f14);

        // 2026-12 网关升级后的 Argus 载荷：字段 20 直接是 738，
        // 字段 23 为 {设备型号, 系统版本, googleplay, 0x48000000}。
        // 旧载荷（15/16/20="none"/21/23=NX551J/25）会被 batch_full 返回
        // {"code":110,"data":{},"message":"ERROR"}。
        varintField(pb, 20, 738);

        ByteArrayOutputStream n23 = new ByteArrayOutputStream();
        bytesField(n23, 1, FqCrypto.utf8("P30"));
        bytesField(n23, 2, FqCrypto.utf8("12"));
        bytesField(n23, 3, FqCrypto.utf8("googleplay"));
        varintField(n23, 4, 0x48000000L);
        bytesField(pb, 23, n23.toByteArray());

        byte[] key = FqCrypto.signKey();
        byte[] scrambled = concat(FqCrypto.magicPrefix(),
                FqCrypto.simon(FqCrypto.pkcs7(pb.toByteArray()), key));
        for (int i = 8; i < scrambled.length; i++) {
            scrambled[i] ^= scrambled[i % 8];
        }
        reverse(scrambled);

        byte[] input = concat(FqCrypto.hex("a66ead9f7701d00c18"), scrambled, FqCrypto.utf8("ao"));
        byte[] cipher = FqCrypto.aes(FqCrypto.argusRsaKey(), FqCrypto.argusRsaIv(), input, true);
        return FqCrypto.b64(concat(FqCrypto.hex("f281"), cipher));
    }

    // ---------------------------------------------------------------- X-Ladon

    private static String ladon(long seconds, byte[] nonce) {
        byte[] digest = FqCrypto.md5(concat(nonce, FqCrypto.utf8("1967")));
        long[] w = FqCrypto.words(FqCrypto.utf8(FqCrypto.hex(digest)));

        long[] tail = new long[3 + 33];
        tail[0] = w[1];
        tail[1] = w[2];
        tail[2] = w[3];
        long[] rounds = new long[34];
        rounds[0] = w[0];
        for (int i = 0; i < 33; i++) {
            long next = (FqCrypto.right(tail[i], 8) + rounds[i]) ^ (long) i;
            tail[i + 3] = next;
            rounds[i + 1] = next ^ FqCrypto.left(rounds[i], 3);
        }

        byte[] input = FqCrypto.pkcs7(FqCrypto.utf8(seconds + "-1611921764-1967"));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(nonce, 0, nonce.length);
        for (int off = 0; off < input.length; off += 16) {
            long[] block = FqCrypto.words(FqCrypto.slice(input, off, 16));
            long a = block[0], b = block[1];
            for (long k : rounds) {
                b = (FqCrypto.right(b, 8) + a) ^ k;
                a = FqCrypto.left(a, 3) ^ b;
            }
            byte[] packed = FqCrypto.packWords(new long[]{a, b});
            out.write(packed, 0, packed.length);
        }
        return FqCrypto.b64(out.toByteArray());
    }

    // ---------------------------------------------------------------- protobuf

    private static void varint(ByteArrayOutputStream out, long value) {
        long n = value & 0xffffffffL;
        while (true) {
            int b = (int) (n & 0x7f);
            n >>>= 7;
            if (n != 0) b |= 0x80;
            out.write(b);
            if (n == 0) break;
        }
    }

    private static void varintField(ByteArrayOutputStream out, int tag, long value) {
        varint(out, tag * 8L);
        varint(out, value);
    }

    private static void bytesField(ByteArrayOutputStream out, int tag, byte[] value) {
        varint(out, tag * 8L + 2);
        varint(out, value.length);
        out.write(value, 0, value.length);
    }

    // ---------------------------------------------------------------- 工具

    private static byte[] first6(byte[] data) {
        return FqCrypto.slice(data, 0, 6);
    }

    private static byte[] concat(byte[]... parts) {
        int len = 0;
        for (byte[] p : parts) len += p.length;
        byte[] out = new byte[len];
        int off = 0;
        for (byte[] p : parts) {
            System.arraycopy(p, 0, out, off, p.length);
            off += p.length;
        }
        return out;
    }

    private static void reverse(byte[] data) {
        for (int i = 0, j = data.length - 1; i < j; i++, j--) {
            byte t = data[i];
            data[i] = data[j];
            data[j] = t;
        }
    }
}
