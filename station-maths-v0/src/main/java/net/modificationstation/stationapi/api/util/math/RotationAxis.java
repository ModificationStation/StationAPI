package net.modificationstation.stationapi.api.util.math;

import it.unimi.dsi.fastutil.floats.Float2ObjectFunction;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3fc;

public interface RotationAxis {
    RotationAxis NEGATIVE_X = of(angle -> new Quaternionf().rotationX(-angle), (input, angle) -> input.rotateX(-angle), (input, angle) -> input.rotateX(-angle));
    RotationAxis POSITIVE_X = of(angle -> new Quaternionf().rotationX(angle), Matrix3f::rotateX, Matrix4f::rotateX);
    RotationAxis NEGATIVE_Y = of(angle -> new Quaternionf().rotationY(-angle), (input, angle) -> input.rotateY(-angle), (input, angle) -> input.rotateY(-angle));
    RotationAxis POSITIVE_Y = of(angle -> new Quaternionf().rotationY(angle), Matrix3f::rotateY, Matrix4f::rotateY);
    RotationAxis NEGATIVE_Z = of(angle -> new Quaternionf().rotationZ(-angle), (input, angle) -> input.rotateZ(-angle), (input, angle) -> input.rotateZ(-angle));
    RotationAxis POSITIVE_Z = of(angle -> new Quaternionf().rotationZ(angle), Matrix3f::rotateZ, Matrix4f::rotateZ);

    static RotationAxis of(Vector3fc axis) {
        return of(angle -> new Quaternionf().rotationAxis(angle, axis), (input, angle) -> input.rotate(angle, axis), (input, angle) -> input.rotate(angle, axis));
    }

    static RotationAxis of(Float2ObjectFunction<Quaternionf> quatRot, Rotation<Matrix3f> mat3Rot, Rotation<Matrix4f> mat4Rot) {
        return new RotationAxis() {
            @Override
            public Quaternionf rotation(float angle) {
                return quatRot.get(angle);
            }

            @Override
            public Matrix3f rotate(Matrix3f matrix, float angle) {
                return mat3Rot.rotate(matrix, angle);
            }

            @Override
            public Matrix4f rotate(Matrix4f matrix, float angle) {
                return mat4Rot.rotate(matrix, angle);
            }
        };
    }

    /// Returns a quaternion representing a rotation by the given angle around this axis.
    ///
    /// @param angle angle in radians
    /// @return the quaternion
    Quaternionf rotation(float angle);

    /// Returns a quaternion representing a rotation by the given angle around this axis.
    ///
    /// @param angle angle in degrees
    /// @return the quaternion
    default Quaternionf rotationDegrees(float angle) {
        return rotation(angle * MathHelper.DEGREES_TO_RADIANS);
    }

    /// Rotates the matrix by the given angle around this axis.
    /// Note this method modifies the given matrix and does not create a new one.
    ///
    /// @param matrix
    /// @param angle  angle in radians
    /// @return the rotated matrix
    Matrix3f rotate(Matrix3f matrix, float angle);

    /// Rotates the matrix by the given angle around this axis.
    /// Note this method modifies the given matrix and does not create a new one.
    ///
    /// @param matrix
    /// @param angle  angle in degrees
    /// @return the rotated matrix
    default Matrix3f rotateDegrees(Matrix3f matrix, float angle) {
        return rotate(matrix, angle * MathHelper.DEGREES_TO_RADIANS);
    }

    /// Rotates the matrix by the given angle around this axis.
    /// Note this method modifies the given matrix and does not create a new one.
    ///
    /// @param matrix
    /// @param angle  angle in radians
    /// @return the rotated matrix
    Matrix4f rotate(Matrix4f matrix, float angle);

    /// Rotates the matrix by the given angle around this axis.
    /// Note this method modifies the given matrix and does not create a new one.
    ///
    /// @param matrix
    /// @param angle  angle in degrees
    /// @return the rotated matrix
    default Matrix4f rotateDegrees(Matrix4f matrix, float angle) {
        return rotate(matrix, angle * MathHelper.DEGREES_TO_RADIANS);
    }

    // Helper interface so we don't have inner class spam
    interface Rotation<T> {
        T rotate(T input, float angle);
    }
}
