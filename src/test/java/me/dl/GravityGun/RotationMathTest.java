package me.dl.GravityGun;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RotationMathTest {
    @Test
    void quaternionDotMatchesComponentProduct() {
        assertEquals(70.0f, RotationMath.quaternionDot(
                1.0f, 2.0f, 3.0f, 4.0f, 5.0f, 6.0f, 7.0f, 8.0f));
    }

    @Test
    void vectorDotMatchesComponentProduct() {
        assertEquals(32.0f, RotationMath.vectorDot(1.0f, 2.0f, 3.0f, 4.0f, 5.0f, 6.0f));
    }
}
