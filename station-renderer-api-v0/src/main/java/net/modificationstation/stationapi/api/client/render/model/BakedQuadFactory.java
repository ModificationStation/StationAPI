package net.modificationstation.stationapi.api.client.render.model;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.modificationstation.stationapi.api.client.render.model.json.ModelElementFace;
import net.modificationstation.stationapi.api.client.render.model.json.ModelElementTexture;
import net.modificationstation.stationapi.api.client.texture.Sprite;
import net.modificationstation.stationapi.api.util.Identifier;
import net.modificationstation.stationapi.api.util.math.*;
import org.jetbrains.annotations.Nullable;
import org.joml.*;

import java.lang.Math;
import java.util.Objects;

@Environment(EnvType.CLIENT)
public class BakedQuadFactory {
    private static final float MIN_SCALE = 1.0F / (float)Math.cos(0.39269909262657166D) - 1.0F;
    private static final float MAX_SCALE = 1.0F / (float)Math.cos(0.7853981852531433D) - 1.0F;

    public BakedQuad bake(Vector3f from, Vector3f to, ModelElementFace face, Sprite texture, Direction side, ModelBakeSettings settings, @Nullable ModelRotation rotation, boolean shade, Identifier modelId) {
        ModelElementTexture modelElementTexture = face.textureData;
        if (settings.isUvLocked()) {
            modelElementTexture = uvLock(face.textureData, side, settings.getRotation(), modelId);
        }

        float[] fs = new float[modelElementTexture.uvs.length];
        System.arraycopy(modelElementTexture.uvs, 0, fs, 0, fs.length);
        float f = texture.getAnimationFrameDelta();
        float g = (modelElementTexture.uvs[0] + modelElementTexture.uvs[0] + modelElementTexture.uvs[2] + modelElementTexture.uvs[2]) / 4.0F;
        float h = (modelElementTexture.uvs[1] + modelElementTexture.uvs[1] + modelElementTexture.uvs[3] + modelElementTexture.uvs[3]) / 4.0F;
        modelElementTexture.uvs[0] = MathHelper.lerp(f, modelElementTexture.uvs[0], g);
        modelElementTexture.uvs[2] = MathHelper.lerp(f, modelElementTexture.uvs[2], g);
        modelElementTexture.uvs[1] = MathHelper.lerp(f, modelElementTexture.uvs[1], h);
        modelElementTexture.uvs[3] = MathHelper.lerp(f, modelElementTexture.uvs[3], h);
        int[] is = this.packVertexData(modelElementTexture, texture, side, this.getPositionMatrix(from, to), settings.getRotation(), rotation, shade);
        Direction direction = decodeDirection(is);
        System.arraycopy(fs, 0, modelElementTexture.uvs, 0, fs.length);
        if (rotation == null) {
            this.encodeDirection(is, direction);
        }

        return new BakedQuad(is, face.tintIndex, direction, texture, shade, face.emission);
    }

    public static ModelElementTexture uvLock(ModelElementTexture texture, Direction orientation, AffineTransformation rotation, Identifier modelId) {
        Matrix4f matrix4f = AffineTransformations.uvLock(rotation, orientation, () -> "Unable to resolve UVLock for model: " + modelId).getMatrix();
        float f = texture.getU(texture.getDirectionIndex(0));
        float g = texture.getV(texture.getDirectionIndex(0));
        Vector4f vector4f = matrix4f.transform(new Vector4f(f / 16.0F, g / 16.0F, 0.0F, 1.0F));
        float h = 16.0F * vector4f.x();
        float i = 16.0F * vector4f.y();
        float j = texture.getU(texture.getDirectionIndex(2));
        float k = texture.getV(texture.getDirectionIndex(2));
        Vector4f vector4f2 = matrix4f.transform(new Vector4f(j / 16.0F, k / 16.0F, 0.0F, 1.0F));
        float l = 16.0F * vector4f2.x();
        float m = 16.0F * vector4f2.y();
        float p;
        float q;
        if (Math.signum(j - f) == Math.signum(l - h)) {
            p = h;
            q = l;
        } else {
            p = l;
            q = h;
        }

        float t;
        float u;
        if (Math.signum(k - g) == Math.signum(m - i)) {
            t = i;
            u = m;
        } else {
            t = m;
            u = i;
        }

        float v = (float)Math.toRadians(texture.rotation);
        Matrix3f matrix3f = new Matrix3f(matrix4f);
        Vector3f vector3f = matrix3f.transform(new Vector3f(MathHelper.cos(v), MathHelper.sin(v), 0.0F));
        int w = Math.floorMod(-((int)Math.round(Math.toDegrees(Math.atan2(vector3f.y(), vector3f.x())) / 90.0D)) * 90, 360);
        return new ModelElementTexture(new float[]{p, t, q, u}, w);
    }

    private int[] packVertexData(ModelElementTexture texture, Sprite sprite, Direction direction, float[] positionMatrix, AffineTransformation orientation, @Nullable ModelRotation rotation, boolean shaded) {
        int[] is = new int[32];

        for(int i = 0; i < 4; ++i) {
            this.packVertexData(is, i, direction, texture, positionMatrix, sprite, orientation, rotation, shaded);
        }

        return is;
    }

    private float[] getPositionMatrix(Vector3f from, Vector3f to) {
        float[] fs = new float[Direction.values().length];
        fs[CubeFace.DirectionIds.EAST] = from.z() / 16.0F;
        fs[CubeFace.DirectionIds.DOWN] = from.y() / 16.0F;
        fs[CubeFace.DirectionIds.NORTH] = from.x() / 16.0F;
        fs[CubeFace.DirectionIds.WEST] = to.z() / 16.0F;
        fs[CubeFace.DirectionIds.UP] = to.y() / 16.0F;
        fs[CubeFace.DirectionIds.SOUTH] = to.z() / 16.0F;
        return fs;
    }

    private void packVertexData(int[] vertices, int cornerIndex, Direction direction, ModelElementTexture texture, float[] positionMatrix, Sprite sprite, AffineTransformation orientation, @Nullable ModelRotation rotation, boolean shaded) {
        CubeFace.Corner corner = CubeFace.getFace(direction).getCorner(cornerIndex);
        Vector3f vector3f = new Vector3f(positionMatrix[corner.xSide], positionMatrix[corner.ySide], positionMatrix[corner.zSide]);
        this.rotateVertex(vector3f, rotation);
        this.transformVertex(vector3f, orientation);
        this.packVertexData(vertices, cornerIndex, vector3f, sprite, texture);
    }

    private void packVertexData(int[] vertices, int cornerIndex, Vector3f position, Sprite sprite, ModelElementTexture modelElementTexture) {
        int i = cornerIndex * 8;
        vertices[i] = Float.floatToRawIntBits(position.x());
        vertices[i + 1] = Float.floatToRawIntBits(position.y());
        vertices[i + 2] = Float.floatToRawIntBits(position.z());
//      vertices[i + 3] = -1;
        vertices[i + 3] = Float.floatToRawIntBits(sprite.getFrameU(modelElementTexture.getU(cornerIndex)));
        vertices[i + 3 + 1] = Float.floatToRawIntBits(sprite.getFrameV(modelElementTexture.getV(cornerIndex)));
    }

    private void rotateVertex(Vector3f vector, @Nullable ModelRotation rotation) {
        if (rotation != null) {
            Vector3f vector3f7;
            Vector3f vector3f8;
            switch (rotation.axis()) {
                case X -> {
                    vector3f7 = new Vector3f(1.0F, 0.0F, 0.0F);
                    vector3f8 = new Vector3f(0.0F, 1.0F, 1.0F);
                }
                case Y -> {
                    vector3f7 = new Vector3f(0.0F, 1.0F, 0.0F);
                    vector3f8 = new Vector3f(1.0F, 0.0F, 1.0F);
                }
                case Z -> {
                    vector3f7 = new Vector3f(0.0F, 0.0F, 1.0F);
                    vector3f8 = new Vector3f(1.0F, 1.0F, 0.0F);
                }
                default -> throw new IllegalArgumentException("There are only 3 axes");
            }

            Quaternionf quaternion = new Quaternionf().rotationAxis(rotation.angle() * MathHelper.DEGREES_TO_RADIANS, vector3f7);
            if (rotation.rescale()) {
                if (Math.abs(rotation.angle()) == 22.5F) {
                    vector3f8.mul(MIN_SCALE);
                } else {
                    vector3f8.mul(MAX_SCALE);
                }

                vector3f8.add(1.0F, 1.0F, 1.0F);
            } else {
                vector3f8.set(1.0F, 1.0F, 1.0F);
            }

            this.transformVertex(vector, new Vector3f(rotation.origin()), new Matrix4f().rotation(quaternion), vector3f8);
        }
    }

    public void transformVertex(Vector3f vertex, AffineTransformation transformation) {
        if (transformation != AffineTransformation.identity()) {
            this.transformVertex(vertex, new Vector3f(0.5F, 0.5F, 0.5F), transformation.getMatrix(), new Vector3f(1.0F, 1.0F, 1.0F));
        }
    }

    private void transformVertex(Vector3f vertex, Vector3f origin, Matrix4f transformationMatrix, Vector3f scale) {
        Vector4f vector4f = transformationMatrix.transform(new Vector4f(vertex.x() - origin.x(), vertex.y() - origin.y(), vertex.z() - origin.z(), 1.0F));
        vector4f.mul(new Vector4f(scale, 1));
        vertex.set(vector4f.x() + origin.x(), vector4f.y() + origin.y(), vector4f.z() + origin.z());
    }

    public static Direction decodeDirection(int[] rotationMatrix) {
        Vector3f a = new Vector3f(Float.intBitsToFloat(rotationMatrix[0]), Float.intBitsToFloat(rotationMatrix[1]), Float.intBitsToFloat(rotationMatrix[2]));
        Vector3f b = new Vector3f(Float.intBitsToFloat(rotationMatrix[8]), Float.intBitsToFloat(rotationMatrix[9]), Float.intBitsToFloat(rotationMatrix[10]));
        Vector3f c = new Vector3f(Float.intBitsToFloat(rotationMatrix[16]), Float.intBitsToFloat(rotationMatrix[17]), Float.intBitsToFloat(rotationMatrix[18]));
        Vector3f ba = new Vector3f(a).sub(b);
        Vector3f bc = new Vector3f(c).sub(b);
        Vector3f normal = new Vector3f(bc).cross(ba).normalize();
        Direction direction = null;
        float closestProduct = 0.0F;

        for (Direction dir : Direction.values()) {
            float dot = dir.getUnitVector().dot(normal);
            if (dot >= 0.0F && dot > closestProduct) {
                closestProduct = dot;
                direction = dir;
            }
        }

        return Objects.requireNonNullElse(direction, Direction.UP);
    }

    private void encodeDirection(int[] vertices, Direction direction) {
        int[] oldVertices = new int[vertices.length];
        System.arraycopy(vertices, 0, oldVertices, 0, vertices.length);
        float[] shape = new float[Direction.values().length];
        shape[CubeFace.DirectionIds.NORTH] = 999.0F;
        shape[CubeFace.DirectionIds.DOWN] = 999.0F;
        shape[CubeFace.DirectionIds.EAST] = 999.0F;
        shape[CubeFace.DirectionIds.SOUTH] = -999.0F;
        shape[CubeFace.DirectionIds.UP] = -999.0F;
        shape[CubeFace.DirectionIds.WEST] = -999.0F;

        for(int i = 0; i < 4; ++i) {
            int vertIndex = 8 * i;
            float x = Float.intBitsToFloat(oldVertices[vertIndex]);
            float y = Float.intBitsToFloat(oldVertices[vertIndex + 1]);
            float z = Float.intBitsToFloat(oldVertices[vertIndex + 2]);
            if (x < shape[CubeFace.DirectionIds.NORTH]) {
                shape[CubeFace.DirectionIds.NORTH] = x;
            }

            if (y < shape[CubeFace.DirectionIds.DOWN]) {
                shape[CubeFace.DirectionIds.DOWN] = y;
            }

            if (z < shape[CubeFace.DirectionIds.EAST]) {
                shape[CubeFace.DirectionIds.EAST] = z;
            }

            if (x > shape[CubeFace.DirectionIds.SOUTH]) {
                shape[CubeFace.DirectionIds.SOUTH] = x;
            }

            if (y > shape[CubeFace.DirectionIds.UP]) {
                shape[CubeFace.DirectionIds.UP] = y;
            }

            if (z > shape[CubeFace.DirectionIds.WEST]) {
                shape[CubeFace.DirectionIds.WEST] = z;
            }
        }

        CubeFace cubeFace = CubeFace.getFace(direction);

        for(int i = 0; i < 4; ++i) {
            int vertIndex = 8 * i;
            CubeFace.Corner corner = cubeFace.getCorner(i);
            float x = shape[corner.xSide];
            float y = shape[corner.ySide];
            float z = shape[corner.zSide];
            vertices[vertIndex] = Float.floatToRawIntBits(x);
            vertices[vertIndex + 1] = Float.floatToRawIntBits(y);
            vertices[vertIndex + 2] = Float.floatToRawIntBits(z);

            for(int oldIndex = 0; oldIndex < 4; ++oldIndex) {
                int oldVertIndex = 8 * oldIndex;
                float oldX = Float.intBitsToFloat(oldVertices[oldVertIndex]);
                float oldY = Float.intBitsToFloat(oldVertices[oldVertIndex + 1]);
                float oldZ = Float.intBitsToFloat(oldVertices[oldVertIndex + 2]);
                if (MathHelper.approximatelyEquals(x, oldX) && MathHelper.approximatelyEquals(y, oldY) && MathHelper.approximatelyEquals(z, oldZ)) {
                    vertices[vertIndex + 3] = oldVertices[oldVertIndex + 3];
                    vertices[vertIndex + 3 + 1] = oldVertices[oldVertIndex + 3 + 1];
                }
            }
        }

    }
}
