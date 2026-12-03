// 1.19.2 兼容层：1.19.4 的 net.minecraft.util.math.RotationAxis 在 1.19.2 不存在
// （1.19.3 才引入 RotationAxis / 迁到 JOML 矩阵），这里按同形状补一份。
//
// 用法与 1.19.4 逐字一致：
//   matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-yaw));
//   matrices.multiply(RotationAxis.POSITIVE_Y.rotation(angleRadians));
// 内部落到 1.19.2 的 Quaternion(Vec3f axis, float angle, boolean degrees)。
package dev.js.mtrheadlight.compat;

import net.minecraft.util.math.Quaternion;
import net.minecraft.util.math.Vec3f;

public final class RotationAxis {

    public static final Axis POSITIVE_X = new Axis(Vec3f.POSITIVE_X);
    public static final Axis NEGATIVE_X = new Axis(Vec3f.NEGATIVE_X);
    public static final Axis POSITIVE_Y = new Axis(Vec3f.POSITIVE_Y);
    public static final Axis NEGATIVE_Y = new Axis(Vec3f.NEGATIVE_Y);
    public static final Axis POSITIVE_Z = new Axis(Vec3f.POSITIVE_Z);
    public static final Axis NEGATIVE_Z = new Axis(Vec3f.NEGATIVE_Z);

    private RotationAxis() {
    }

    /** 一根坐标轴：{@code rotationDegrees(deg)} / {@code rotation(rad)} 都返回四元数。 */
    public static final class Axis {

        private final Vec3f axis;

        private Axis(final Vec3f axis) {
            this.axis = axis;
        }

        /** 按角度（度）旋转。 */
        public Quaternion rotationDegrees(final float degrees) {
            return new Quaternion(this.axis, degrees, true);
        }

        /** 按弧度旋转。 */
        public Quaternion rotation(final float radians) {
            return new Quaternion(this.axis, radians, false);
        }
    }
}
