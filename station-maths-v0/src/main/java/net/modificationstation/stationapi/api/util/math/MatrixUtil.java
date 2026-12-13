package net.modificationstation.stationapi.api.util.math;

import org.apache.commons.lang3.tuple.Triple;
import org.joml.*;

import org.joml.Math;

public class MatrixUtil {
    private static final float G = 3.0F + 2.0F * Math.sqrt(2.0F);
    private static final GivensPair PI_4 = GivensPair.fromPositiveAngle((float) (java.lang.Math.PI / 4));

    private MatrixUtil() {
    }

    public static Matrix4f mulComponentWise(final Matrix4f m, final float factor) {
        return m.set(
                m.m00() * factor,
                m.m01() * factor,
                m.m02() * factor,
                m.m03() * factor,
                m.m10() * factor,
                m.m11() * factor,
                m.m12() * factor,
                m.m13() * factor,
                m.m20() * factor,
                m.m21() * factor,
                m.m22() * factor,
                m.m23() * factor,
                m.m30() * factor,
                m.m31() * factor,
                m.m32() * factor,
                m.m33() * factor
        );
    }

    /// Computes the approximate Givens rotation factors {@code (c, s) = (cos(phi), sin(phi))} for a 2×2 matrix.
    /// See Algorithm 4 of <a href="https://pages.cs.wisc.edu/~sifakis/papers/SVD_TR1690.pdf">
    /// https://pages.cs.wisc.edu/~sifakis/papers/SVD_TR1690.pdf</a>.
    /// @param a11 the top-left element of the matrix
    /// @param a12 the average of the two elements on the minor diagonal
    /// @param a22 the bottom-right element of the matrix
    private static GivensPair approxGivensQuat(final float a11, final float a12, final float a22) {
        float ch = 2.0F * (a11 - a22);
        float sh = a12;
        return G * sh * sh < ch * ch ? GivensPair.fromUnnormalized(sh, ch) : PI_4;
    }

    /// Computes the Givens quaternion for a QR factorization.
    /// See Algorithm 4 of <a href="https://pages.cs.wisc.edu/~sifakis/papers/SVD_TR1690.pdf">
    /// https://pages.cs.wisc.edu/~sifakis/papers/SVD_TR1690.pdf</a>.
    private static GivensPair qrGivensQuat(final float a1, final float a2) {
        float p = (float)java.lang.Math.hypot(a1, a2);
        float sh = p > 1.0E-6F ? a2 : 0.0F;
        float ch = Math.abs(a1) + Math.max(p, 1.0E-6F);
        if (a1 < 0.0F) {
            float f = sh;
            sh = ch;
            ch = f;
        }

        return GivensPair.fromUnnormalized(sh, ch);
    }

    private static void similarityTransform(final Matrix3f a, final Matrix3f q) {
        a.mul(q);
        q.transpose();
        q.mul(a);
        a.set(q);
    }

    private static void stepJacobi(final Matrix3f m, final Matrix3f tmpMat, final Quaternionf tmpQ, final Quaternionf output) {
        if (m.m01 * m.m01 + m.m10 * m.m10 > 1.0E-6F) {
            GivensPair p = approxGivensQuat(m.m00, 0.5F * (m.m01 + m.m10), m.m11);
            Quaternionf qt = p.aroundZ(tmpQ);
            output.mul(qt);
            p.aroundZ(tmpMat);
            similarityTransform(m, tmpMat);
        }

        if (m.m02 * m.m02 + m.m20 * m.m20 > 1.0E-6F) {
            GivensPair p = approxGivensQuat(m.m00, 0.5F * (m.m02 + m.m20), m.m22).inverse();
            Quaternionf qt = p.aroundY(tmpQ);
            output.mul(qt);
            p.aroundY(tmpMat);
            similarityTransform(m, tmpMat);
        }

        if (m.m12 * m.m12 + m.m21 * m.m21 > 1.0E-6F) {
            GivensPair p = approxGivensQuat(m.m11, 0.5F * (m.m12 + m.m21), m.m22);
            Quaternionf qt = p.aroundX(tmpQ);
            output.mul(qt);
            p.aroundX(tmpMat);
            similarityTransform(m, tmpMat);
        }
    }

    public static Quaternionf eigenvalueJacobi(final Matrix3f inOut, final int steps) {
        Quaternionf v = new Quaternionf();
        Matrix3f scratchMat = new Matrix3f();
        Quaternionf scratchQ = new Quaternionf();

        for (int i = 0; i < steps; i++) {
            stepJacobi(inOut, scratchMat, scratchQ, v);
        }

        v.normalize();
        return v;
    }

    /// Performs an approximate singular value decomposition on a 3×3 matrix.
    /// See Algorithm 4 of <a href="https://pages.cs.wisc.edu/~sifakis/papers/SVD_TR1690.pdf">
    /// https://pages.cs.wisc.edu/~sifakis/papers/SVD_TR1690.pdf</a>.
    public static Triple<Quaternionf, Vector3f, Quaternionf> svdDecompose(final Matrix3f matrix) {
        Matrix3f b = new Matrix3f(matrix);
        b.transpose();
        b.mul(matrix);
        Quaternionf v = eigenvalueJacobi(b, 5);
        float columnScaleSquare0 = b.m00;
        float columnScaleSquare1 = b.m11;
        boolean zeroColumn0 = columnScaleSquare0 < 1.0E-6;
        boolean zeroColumn1 = columnScaleSquare1 < 1.0E-6;
        Matrix3f scratch = b;
        Matrix3f u012s = matrix.rotate(v);
        Quaternionf u = new Quaternionf();
        Quaternionf tmpQ = new Quaternionf();
        GivensPair p;
        if (zeroColumn0) {
            p = qrGivensQuat(u012s.m11, -u012s.m10);
        } else {
            p = qrGivensQuat(u012s.m00, u012s.m01);
        }

        Quaternionf qt0 = p.aroundZ(tmpQ);
        Matrix3f u12s = p.aroundZ(scratch);
        u.mul(qt0);
        u12s.transpose().mul(u012s);
        scratch = u012s;
        if (zeroColumn0) {
            p = qrGivensQuat(u12s.m22, -u12s.m20);
        } else {
            p = qrGivensQuat(u12s.m00, u12s.m02);
        }

        p = p.inverse();
        Quaternionf qt1 = p.aroundY(tmpQ);
        Matrix3f u2s = p.aroundY(scratch);
        u.mul(qt1);
        u2s.transpose().mul(u12s);
        scratch = u12s;
        if (zeroColumn1) {
            p = qrGivensQuat(u2s.m22, -u2s.m21);
        } else {
            p = qrGivensQuat(u2s.m11, u2s.m12);
        }

        Quaternionf qt2 = p.aroundX(tmpQ);
        Matrix3f s = p.aroundX(scratch);
        u.mul(qt2);
        s.transpose().mul(u2s);
        Vector3f scale = new Vector3f(s.m00, s.m11, s.m22);
        return Triple.of(u, scale, v.conjugate());
    }

    private static boolean checkPropertyRaw(final Matrix4fc matrix, final int property) {
        return (matrix.properties() & property) != 0;
    }

    public static boolean checkProperty(final Matrix4fc matrix, final int property) {
        if (checkPropertyRaw(matrix, property)) {
            return true;
        } else if (matrix instanceof Matrix4f mutableMatrix) {
            mutableMatrix.determineProperties();
            return checkPropertyRaw(matrix, property);
        } else {
            return false;
        }
    }

    public static boolean isIdentity(final Matrix4fc matrix) {
        return checkProperty(matrix, 4);
    }

    public static boolean isPureTranslation(final Matrix4fc matrix) {
        return checkProperty(matrix, 8);
    }

    public static boolean isOrthonormal(final Matrix4fc matrix) {
        return checkProperty(matrix, 16);
    }

    public static Matrix4f translateTmp(float x, float y, float z, Matrix4f dest) {
        dest.identity();
        dest.m03(x);
        dest.m13(y);
        dest.m23(z);
        return dest;
    }
}
