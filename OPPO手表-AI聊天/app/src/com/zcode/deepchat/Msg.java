package com.zcode.deepchat;

/** 一条消息（角色：user / assistant）。 */
final class Msg {
    long id;
    long convId;
    String role;
    String content = "";
    String reasoning = "";
    int cacheHit;
    int cacheMiss;
    int promptTokens;
    int completionTokens;
    long createdAt;

    boolean isUser() {
        return "user".equals(role);
    }
}
