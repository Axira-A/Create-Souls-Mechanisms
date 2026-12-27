package com.vitalink.createsoulsmechanisms.mechanism.config;

public enum ConfigResult {
    SUCCESS, INVALID, FORBIDDEN, STALE, LOCKED, BUSY, RESET_REQUIRED, NOT_RESETTABLE;

    public String translationKey() {
        return "create_souls_mechanisms.config.result." + name().toLowerCase(java.util.Locale.ROOT);
    }
}
