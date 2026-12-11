package me.dl.GravityGun;

final class RotationMath {
    private RotationMath() {
    }

    static float quaternionDot(float ax, float ay, float az, float aw,
                                float bx, float by, float bz, float bw) {
        return ax * bx + ay * by + az * bz + aw * bw;
    }

    static float vectorDot(float ax, float ay, float az, float bx, float by, float bz) {
        return ax * bx + ay * by + az * bz;
    }
}
