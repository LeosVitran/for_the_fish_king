package com.forthefishking.client.reeling;

import com.mojang.math.Quaternion;
import com.mojang.math.Vector3f;

/** Mutable view-space vector for rod joints and line ribbon vertices on Minecraft 1.19. */
public final class RodVector {
    public float x, y, z;

    public RodVector(float x, float y, float z) {
        set(x, y, z);
    }

    public RodVector(RodVector v) {
        this(v.x, v.y, v.z);
    }

    public Vector3f toMinecraft() {
        return new Vector3f(x, y, z);
    }

    public RodVector set(float x, float y, float z) {
        this.x = x;
        this.y = y;
        this.z = z;
        return this;
    }

    public RodVector set(RodVector v) {
        return set(v.x, v.y, v.z);
    }

    public float dot(RodVector v) {
        return x * v.x + y * v.y + z * v.z;
    }

    public RodVector negate() {
        return mul(-1);
    }

    public float lengthSquared() {
        return x * x + y * y + z * z;
    }

    public float length() {
        return (float) Math.sqrt(lengthSquared());
    }

    public RodVector normalize() {
        float len = length();
        return len < 1e-7f ? this : mul(1f / len);
    }

    public RodVector rotate(Quaternion rotation) {
        Vector3f v = toMinecraft();
        v.transform(rotation);
        return set(v.x(), v.y(), v.z());
    }

    public RodVector lerp(RodVector v, float t) {
        return set(x + (v.x - x) * t, y + (v.y - y) * t, z + (v.z - z) * t);
    }

    public RodVector cross(RodVector v) {
        return set(y * v.z - z * v.y, z * v.x - x * v.z, x * v.y - y * v.x);
    }

    public RodVector mul(float factor) {
        return set(x * factor, y * factor, z * factor);
    }

    public RodVector fma(float factor, RodVector v) {
        return set(x + factor * v.x, y + factor * v.y, z + factor * v.z);
    }

    public RodVector add(RodVector v) {
        return fma(1, v);
    }

    public RodVector sub(RodVector v) {
        return fma(-1, v);
    }
}
