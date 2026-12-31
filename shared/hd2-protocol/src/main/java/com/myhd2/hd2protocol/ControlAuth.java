package com.myhd2.hd2protocol;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/** Constant-time X-HD2-Secret comparison shared by Game and Proxy control planes. */
public final class ControlAuth {

    private ControlAuth() {
    }

    public static boolean secretMatches(String provided, String expected) {
        if (provided == null || expected == null) {
            return false;
        }
        return MessageDigest.isEqual(
                provided.getBytes(StandardCharsets.UTF_8),
                expected.getBytes(StandardCharsets.UTF_8));
    }
}
