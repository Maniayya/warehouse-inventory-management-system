package com.maniayya.wms.common;

/** Who is calling. Returns a fixed name until login exists; Phase 7 reads it from the JWT. */
public final class CurrentUser {

    private CurrentUser() {
    }

    public static String name() {
        return "system";
    }
}
