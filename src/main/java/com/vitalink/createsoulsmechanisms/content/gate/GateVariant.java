package com.vitalink.createsoulsmechanisms.content.gate;
public enum GateVariant {
    CHURCH_WOOD("church_wood"), PARK_IRON("park_iron");
    private final String id;
    GateVariant(String id) { this.id = id; }
    public String id() { return id; }
}
