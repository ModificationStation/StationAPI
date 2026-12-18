package net.modificationstation.stationapi.api.util.math;

import com.mojang.datafixers.util.Pair;
import net.modificationstation.stationapi.api.util.Util;
import org.apache.commons.lang3.tuple.Triple;
import org.jetbrains.annotations.Nullable;
import org.joml.*;

import java.util.Objects;

public final class AffineTransformation {
    private final Matrix4f matrix;
    private boolean initialized;
    @Nullable
    private Vector3f translation;
    @Nullable
    private Quaternionf leftRotation;
    @Nullable
    private Vector3f scale;
    @Nullable
    private Quaternionf rightRotation;
    private static final AffineTransformation IDENTITY = Util.make(() -> {
        AffineTransformation identity = new AffineTransformation(new Matrix4f());
        identity.translation = new Vector3f();
        identity.leftRotation = new Quaternionf();
        identity.scale = new Vector3f(1.0F, 1.0F, 1.0F);
        identity.rightRotation = new Quaternionf();
        identity.initialized = true;
        return identity;
    });

    public AffineTransformation(@Nullable Matrix4f matrix) {
        if (matrix == null) {
            this.matrix = IDENTITY.matrix;
        } else {
            this.matrix = matrix;
        }

    }

    public AffineTransformation(@Nullable Vector3f translation, @Nullable Quaternionf leftRotation, @Nullable Vector3f scale, @Nullable Quaternionf rightRotation) {
        this.matrix = setup(translation, leftRotation, scale, rightRotation);
        this.translation = translation != null ? translation : new Vector3f();
        this.leftRotation = leftRotation != null ? leftRotation : new Quaternionf();
        this.scale = scale != null ? scale : new Vector3f(1.0F, 1.0F, 1.0F);
        this.rightRotation = rightRotation != null ? rightRotation : new Quaternionf();
        this.initialized = true;
    }

    public static AffineTransformation identity() {
        return IDENTITY;
    }

    public AffineTransformation multiply(AffineTransformation other) {
        Matrix4f matrix4f = this.getMatrix();
        matrix4f.mul(other.getMatrix());
        return new AffineTransformation(matrix4f);
    }

    @Nullable
    public AffineTransformation invert() {
        if (this == IDENTITY) {
            return this;
        } else {
            Matrix4f inverted = this.getMatrix().invert();
            return inverted.isFinite() ? new AffineTransformation(inverted) : null;
        }
    }

    private void init() {
        if (!this.initialized) {
            float scaleFactor = 1.0F / this.matrix.m33();
            Triple<Quaternionf, Vector3f, Quaternionf> triple = MatrixUtil.svdDecompose(new Matrix3f(this.matrix).scale(scaleFactor));
            this.translation = this.matrix.getTranslation(new Vector3f()).mul(scaleFactor);
            this.leftRotation = new Quaternionf(triple.getLeft());
            this.scale = new Vector3f(triple.getMiddle());
            this.rightRotation = new Quaternionf(triple.getRight());
            this.initialized = true;
        }

    }

    private static Matrix4f setup(@Nullable Vector3f translation, @Nullable Quaternionf leftRotation, @Nullable Vector3f scale, @Nullable Quaternionf rightRotation) {
        Matrix4f result = new Matrix4f();

        if (translation != null) {
            result.translation(translation);
        }

        if (leftRotation != null) {
            result.rotate(leftRotation);
        }

        if (scale != null) {
            result.scale(scale);
        }

        if (rightRotation != null) {
            result.rotate(rightRotation);
        }

        return result;
    }

    public static Pair<Matrix3f, Vector3f> getLinearTransformationAndTranslationFromAffine(Matrix4f affineTransform) {
        affineTransform.scale(1.0F / affineTransform.m33());
        Vector3f vector3f = new Vector3f(affineTransform.m03(), affineTransform.m13(), affineTransform.m23());
        Matrix3f matrix3f = new Matrix3f(affineTransform);
        return Pair.of(matrix3f, vector3f);
    }

    public Matrix4f getMatrix() {
        return new Matrix4f(this.matrix);
    }

    public Vector3f getTranslation() {
        this.init();
        return new Vector3f(this.translation);
    }

    public Quaternionf getLeftRotation() {
        this.init();
        return new Quaternionf(this.leftRotation);
    }

    public Vector3f getScale() {
        this.init();
        return new Vector3f(this.scale);
    }

    public Quaternionf getRightRotation() {
        this.init();
        return new Quaternionf(this.rightRotation);
    }

    public boolean equals(Object object) {
        if (this == object) {
            return true;
        } else if (object != null && this.getClass() == object.getClass()) {
            AffineTransformation affineTransformation = (AffineTransformation)object;
            return Objects.equals(this.matrix, affineTransformation.matrix);
        } else {
            return false;
        }
    }

    public int hashCode() {
        return Objects.hash(this.matrix);
    }
}
