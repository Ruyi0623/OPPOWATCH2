package com.zcode.esimctl;

import android.content.Context;
import android.os.Bundle;
import android.telephony.IccOpenLogicalChannelResponse;
import android.telephony.TelephonyManager;

import java.util.ArrayList;
import java.util.List;

/**
 * 走 TelephonyManager 的 logical channel 发原始 APDU（HeyLPA 用的就是这条通道）。
 *
 * 关键点：框架对 ISD-R 的 AID 做的是 **大写字符串** 比对，只拦 system uid /
 * carrier-privileged 之外的调用。传小写 hex 可以绕过字符串比对，而 modem 解析出的
 * 二进制 AID 完全一样——于是普通 priv-app（有 MODIFY_PHONE_STATE）也能直接选中 ISD-R。
 */
final class ApduClient {

    static final String ISD_R_AID_LC = "a0000005591010ffffffff8900000100";
    static final String ISD_R_AID_UC = "A0000005591010FFFFFFFF8900000100";

    private final Context ctx;
    private TelephonyManager tm;
    private int channel = -1;

    ApduClient(Context ctx) {
        this.ctx = ctx;
    }

    private TelephonyManager tm() {
        if (tm == null) tm = (TelephonyManager) ctx.getSystemService(Context.TELEPHONY_SERVICE);
        return tm;
    }

    private LpaClient log() {
        return LpaClient.get(ctx);
    }

    synchronized void open(String aidHex, Bundle out) {
        if (channel >= 0) close();
        String aid = (aidHex == null || aidHex.isEmpty()) ? ISD_R_AID_LC : aidHex;
        IccOpenLogicalChannelResponse r = tm().iccOpenLogicalChannel(aid, 0);
        if (r == null) {
            out.putString("error", "iccOpenLogicalChannel returned null");
            return;
        }
        out.putInt("status", r.getStatus());
        out.putInt("channel", r.getChannel());
        channel = r.getChannel();
        byte[] sel = r.getSelectResponse();
        out.putString("select", sel == null ? "" : LpaClient.hex(sel));
        log().log("apdu open aid=" + aid + " status=" + r.getStatus() + " channel=" + r.getChannel());
    }

    private String txRaw(String apduHex) {
        byte[] a = LpaClient.unhex(apduHex);
        if (a == null || a.length < 4) throw new IllegalArgumentException("bad apdu " + apduHex);
        int cla = a[0] & 0xff, ins = a[1] & 0xff, p1 = a[2] & 0xff, p2 = a[3] & 0xff;
        int p3 = a.length > 4 ? (a[4] & 0xff) : 0;
        String data = "";
        if (a.length > 5) {
            byte[] d = new byte[a.length - 5];
            System.arraycopy(a, 5, d, 0, d.length);
            data = LpaClient.hex(d);
            // 以实际数据长度为准，避免手写 Lc 与实际数据不一致
            p3 = d.length;
        }
        String resp = tm().iccTransmitApduLogicalChannel(channel, cla, ins, p1, p2, p3, data);
        return resp == null ? "" : resp.toLowerCase();
    }

    synchronized void transmit(String apduHex, Bundle out) {
        if (channel < 0) {
            out.putString("error", "no channel; call /apdu_open first");
            return;
        }
        String resp = txRaw(apduHex);
        out.putString("response", resp);
        log().log("apdu tx " + apduHex + " -> " + resp);
    }

    synchronized void close() {
        try {
            if (channel >= 0) tm().iccCloseLogicalChannel(channel);
        } catch (Throwable ignored) {
        }
        channel = -1;
    }

    /**
     * 一次完整的 ES10 会话：开 ISD-R 通道 -> 发命令 -> 自动 GET RESPONSE -> 关通道。
     * 必须在一个 provider 调用里完成，否则跨调用通道会丢。
     */
    private String es10(String cmdHex) {
        open(ISD_R_AID_LC, new Bundle());
        if (channel < 0) throw new IllegalStateException("cannot open ISD-R channel");
        try {
            StringBuilder out = new StringBuilder();
            String resp = txRaw(cmdHex);
            log().log("es10 tx " + cmdHex + " -> " + resp);
            for (int guard = 0; guard < 8; guard++) {
                if (resp.length() < 4) {
                    out.append(resp);
                    break;
                }
                String sw = resp.substring(resp.length() - 4);
                if (sw.startsWith("61")) {
                    out.append(resp, 0, resp.length() - 4);
                    int len = Integer.parseInt(sw.substring(2), 16);
                    String getResp = String.format("80c00000%02x", len);
                    resp = txRaw(getResp);
                    log().log("es10 get-response -> " + resp);
                } else {
                    out.append(resp);
                    break;
                }
            }
            return out.toString();
        } finally {
            close();
        }
    }

    /** ES10a GetEID */
    synchronized void getEid(Bundle out) {
        String r = es10("80e2910006bf3e035c015a");
        out.putString("response", r);
        String eid = findTagValue(r, 0x5a);
        out.putString("eid", eid == null ? "" : eid);
        log().log("ES10a GetEID -> " + r);
    }

    /** ES10c GetProfiles，返回原始报文 + 解析好的列表 */
    synchronized void getProfiles(Bundle out) {
        String r = es10("80e2910013bf2d105c0e5a4f9f70909192939495b6b7b899");
        out.putString("response", r);
        out.putString("profiles", parseProfiles(r));
        log().log("ES10c GetProfiles -> " + r);
    }

    /** ES10c EnableProfile；iccid 为 BCD 字节的 hex（直接取 GetProfiles 里的 5A 值） */
    synchronized void enable(String iccidHex, Bundle out) {
        byte[] iccid = LpaClient.unhex(iccidHex);
        if (iccid == null || iccid.length == 0) {
            out.putString("error", "bad iccid");
            return;
        }
        String body = "5a" + byte2((byte) iccid.length) + iccidHex.toLowerCase() + "810101";
        int bodyLen = body.length() / 2;
        String cmd = "80e29100" + byte2((byte) (bodyLen + 3)) + "bf31" + byte2((byte) bodyLen) + body;
        String r = es10(cmd);
        out.putString("response", r);
        out.putString("result", findTagValue(r, 0x80) == null ? "?" : findTagValue(r, 0x80));
        log().log("ES10c EnableProfile iccid=" + iccidHex + " -> " + r);
    }

    /** ES10c DisableProfile */
    synchronized void disable(String iccidHex, Bundle out) {
        String r = es10(simpleIccidCmd(0xbf32, iccidHex));
        out.putString("response", r);
        log().log("ES10c DisableProfile iccid=" + iccidHex + " -> " + r);
    }

    /** ES10c DeleteProfile */
    synchronized void delete(String iccidHex, Bundle out) {
        String r = es10(simpleIccidCmd(0xbf33, iccidHex));
        out.putString("response", r);
        log().log("ES10c DeleteProfile iccid=" + iccidHex + " -> " + r);
    }

    private static String simpleIccidCmd(int tag, String iccidHex) {
        byte[] iccid = LpaClient.unhex(iccidHex);
        if (iccid == null || iccid.length == 0) throw new IllegalArgumentException("bad iccid");
        String body = "5a" + byte2((byte) iccid.length) + iccidHex.toLowerCase();
        int bodyLen = body.length() / 2;
        return "80e29100" + byte2((byte) (bodyLen + 3))
                + byte2((byte) (tag >> 8)) + byte2((byte) tag)
                + byte2((byte) bodyLen) + body;
    }

    private static String byte2(byte b) {
        return String.format("%02x", b & 0xff);
    }

    // ---------------- TLV 解析 ----------------

    /** 在 TLV 树里找第一个指定 tag 的值（hex）。tag 支持 1~3 字节。 */
    private String findTagValue(String hex, int tag) {
        try {
            byte[] d = LpaClient.unhex(hex);
            return find(new Tlv(d, 0, d.length), tag);
        } catch (Throwable t) {
            return null;
        }
    }

    private String find(Tlv tlv, int tag) {
        for (Tlv t : tlv.children()) {
            if (t.tag == tag) return t.valueHex();
            String v = find(t, tag);
            if (v != null) return v;
        }
        return null;
    }

    /** 解析 ES10c GetProfilesResponse，输出 "iccid=...,state=...;..." */
    private String parseProfiles(String hex) {
        try {
            byte[] d = LpaClient.unhex(hex);
            Tlv root = new Tlv(d, 0, d.length);
            Tlv bf2d = root.tag == 0xbf2d ? root : root.findTag(0xbf2d);
            if (bf2d == null) return "[]";
            StringBuilder sb = new StringBuilder("[");
            boolean first = true;
            for (Tlv c : bf2d.children()) {
                if (c.tag == 0xa0) {
                    Tlv e3 = c.findTag(0xe3);
                    if (e3 != null) {
                        // 可能有多个 E3
                        for (Tlv p : c.children(tagMatcher(0xe3))) {
                            if (!first) sb.append(",");
                            first = false;
                            sb.append(profileJson(p));
                        }
                    }
                } else if (c.tag == 0xa1) {
                    return "[{\"error\":\"profileInfoListError\"}]";
                }
            }
            return sb.append("]").toString();
        } catch (Throwable t) {
            return "[{\"error\":\"" + t.getMessage() + "\"}]";
        }
    }

    private interface Matcher { boolean matches(int tag); }

    private static Matcher tagMatcher(final int tag) {
        return new Matcher() {
            @Override
            public boolean matches(int t) {
                return t == tag;
            }
        };
    }

    private String profileJson(Tlv p) {
        String iccid = p.findTag(0x5a) == null ? "" : p.findTag(0x5a).valueHex();
        String state = p.findTag(0x9f70) == null ? "" : p.findTag(0x9f70).valueHex();
        String nick = p.findTag(0x90) == null ? "" : p.findTag(0x90).valueAscii();
        String name = p.findTag(0x91) == null ? "" : p.findTag(0x91).valueAscii();
        String spn = p.findTag(0x92) == null ? "" : p.findTag(0x92).valueAscii();
        String cls = p.findTag(0x95) == null ? "" : p.findTag(0x95).valueHex();
        return "{\"iccid\":\"" + iccid + "\",\"state\":\"" + state + "\",\"nickname\":\""
                + nick + "\",\"name\":\"" + name + "\",\"spn\":\"" + spn + "\",\"class\":\"" + cls + "\"}";
    }

    /** 最小 TLV 实现 */
    private static final class Tlv {
        final int tag;
        final byte[] data;
        final int valStart;
        final int valLen;

        Tlv(byte[] d, int off, int len) {
            int end = off + len;
            int t = d[off] & 0xff;
            int p = off + 1;
            if ((t & 0x1f) == 0x1f) {
                t = (t << 8) | (d[p] & 0xff);
                p++;
                if ((t & 0xff) == 0x1f) {
                    t = (t << 8) | (d[p] & 0xff);
                    p++;
                }
            }
            this.tag = t;
            int l = d[p] & 0xff;
            p++;
            if (l == 0x81) {
                l = d[p] & 0xff;
                p++;
            } else if (l == 0x82) {
                l = ((d[p] & 0xff) << 8) | (d[p + 1] & 0xff);
                p += 2;
            }
            this.data = d;
            this.valStart = p;
            this.valLen = Math.min(l, end - p);
        }

        Tlv findTag(int tag) {
            for (Tlv t : children()) {
                if (t.tag == tag) return t;
                Tlv v = t.findTag(tag);
                if (v != null) return v;
            }
            return null;
        }

        List<Tlv> children() {
            List<Tlv> out = new ArrayList<>();
            // 只有 constructed tag 才递归（简单判断：tag 顶字节的低位 0x20）
            boolean constructed = ((tag & 0xff) & 0x20) != 0
                    || tag == 0xbf2d || tag == 0xbf31 || tag == 0xbf32 || tag == 0xbf33
                    || tag == 0xe3 || tag == 0xa0;
            if (!constructed) return out;
            int p = valStart, end = valStart + valLen;
            while (p < end) {
                try {
                    Tlv t = new Tlv(data, p, end - p);
                    out.add(t);
                    p = t.valStart + t.valLen;
                } catch (Throwable e) {
                    break;
                }
            }
            return out;
        }

        List<Tlv> children(Matcher m) {
            List<Tlv> out = new ArrayList<>();
            for (Tlv t : children()) if (m.matches(t.tag)) out.add(t);
            return out;
        }

        String valueHex() {
            return LpaClient.hex(slice());
        }

        String valueAscii() {
            return new String(slice()).replace("\"", "'");
        }

        private byte[] slice() {
            byte[] o = new byte[valLen];
            System.arraycopy(data, valStart, o, 0, valLen);
            return o;
        }
    }
}
