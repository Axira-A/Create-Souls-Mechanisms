package com.vitalink.createsoulsmechanisms.content.elevator;

public enum SoulElevatorState {
    IDLE_ORIGIN, IDLE_LOWER, IDLE_UPPER, PRESSING, PRE_MOVE_DELAY, MOVING_UP, MOVING_DOWN,
    ARRIVAL_HOLD, RELEASING, WAIT_FOR_CLEAR, STALLED, BRAKING;

    public boolean idle() { return this == IDLE_ORIGIN || this == IDLE_LOWER || this == IDLE_UPPER; }
    public boolean moving() { return this == MOVING_UP || this == MOVING_DOWN || this == BRAKING; }
}
