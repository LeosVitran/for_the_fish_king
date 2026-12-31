package com.forthefishking.client.reeling;

import com.mojang.math.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RodVectorTest {
    @Test
    void bendingAndExtendingPreserveSegmentLength() {
        RodVector up = new RodVector(0, 1, 0);
        RodVector direction = new RodVector(up).rotate(Vector3f.XP.rotationDegrees(90)).normalize();
        assertEquals(1f, direction.z, 0.0001f);
        RodVector joint = new RodVector(up).fma(0.25f, direction);
        assertEquals(0.25f, joint.sub(up).length(), 0.0001f);
        assertEquals(1f, up.y);
    }

    @Test
    void ribbonWidthIsPerpendicularToTangentAndView() {
        RodVector tangent = new RodVector(3, 4, 5);
        RodVector view = new RodVector(1, -3, 5);
        RodVector side = new RodVector(tangent).cross(view).normalize();
        assertEquals(0f, side.dot(view), 0.0001f);
        assertEquals(0f, side.dot(tangent), 0.0001f);
        assertEquals(1f, side.length(), 0.0001f);
    }
}
