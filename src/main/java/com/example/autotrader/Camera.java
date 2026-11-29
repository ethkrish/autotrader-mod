package com.example.autotrader;

import net.minecraft.client.player.LocalPlayer;

/**
 * Eases the player's look direction toward a target yaw/pitch instead of
 * snapping it, so raycasts (villager/chest interact) line up reliably and
 * the walk doesn't feel like a teleport. Purely a usability/robustness
 * thing for the bot's own interactions - not trying to defeat anything.
 */
final class Camera {
    private float targetYaw, targetPitch;
    private boolean active;
    private final double turnSpeed; // degrees per tick

    Camera(double turnSpeedDegPerTick) {
        this.turnSpeed = turnSpeedDegPerTick;
    }

    void lookAt(float yaw, float pitch) {
        this.targetYaw = yaw;
        this.targetPitch = pitch;
        this.active = true;
    }

    boolean isSettled(LocalPlayer p) {
        return Math.abs(Mth_wrapDegrees(targetYaw - p.getYRot())) < 1.0f
                && Math.abs(targetPitch - p.getXRot()) < 1.0f;
    }

    /** Call once per tick while active; returns true once the view has reached the target. */
    boolean tick(LocalPlayer p) {
        if (!active) return true;
        float dy = Mth_wrapDegrees(targetYaw - p.getYRot());
        float dp = targetPitch - p.getXRot();
        float stepY = (float) Math.copySign(Math.min(Math.abs(dy), turnSpeed), dy);
        float stepP = (float) Math.copySign(Math.min(Math.abs(dp), turnSpeed), dp);
        p.setYRot(p.getYRot() + stepY);
        p.setXRot(p.getXRot() + stepP);
        if (Math.abs(dy) < 1.0f && Math.abs(dp) < 1.0f) {
            active = false;
            return true;
        }
        return false;
    }

    static float yawTo(double dx, double dz) {
        return (float) (Math.toDegrees(Math.atan2(-dx, dz)));
    }

    private static float Mth_wrapDegrees(float deg) {
        float d = deg % 360.0f;
        if (d >= 180.0f) d -= 360.0f;
        if (d < -180.0f) d += 360.0f;
        return d;
    }
}
