package dev.js.mtrheadlight.compat;

import com.mojang.math.Quaternion;
import com.mojang.math.Vector3f;

public final class RotationAxis {
   public static final RotationAxis.Axis POSITIVE_X = new RotationAxis.Axis(Vector3f.XP);
   public static final RotationAxis.Axis NEGATIVE_X = new RotationAxis.Axis(Vector3f.XN);
   public static final RotationAxis.Axis POSITIVE_Y = new RotationAxis.Axis(Vector3f.YP);
   public static final RotationAxis.Axis NEGATIVE_Y = new RotationAxis.Axis(Vector3f.YN);
   public static final RotationAxis.Axis POSITIVE_Z = new RotationAxis.Axis(Vector3f.ZP);
   public static final RotationAxis.Axis NEGATIVE_Z = new RotationAxis.Axis(Vector3f.ZN);

   private RotationAxis() {
   }

   public static final class Axis {
      private final Vector3f axis;

      private Axis(Vector3f axis) {
         this.axis = axis;
      }

      public Quaternion rotationDegrees(float degrees) {
         return new Quaternion(this.axis, degrees, true);
      }

      public Quaternion rotation(float radians) {
         return new Quaternion(this.axis, radians, false);
      }
   }
}
