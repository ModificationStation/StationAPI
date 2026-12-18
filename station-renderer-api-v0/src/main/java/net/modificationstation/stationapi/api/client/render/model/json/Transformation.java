package net.modificationstation.stationapi.api.client.render.model.json;

import com.google.gson.*;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.modificationstation.stationapi.api.util.JsonHelper;
import net.modificationstation.stationapi.api.util.math.MathHelper;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.lwjgl.opengl.GL11;

import java.lang.reflect.Type;

@Environment(EnvType.CLIENT)
public class Transformation {
    public static final Transformation IDENTITY = new Transformation(new Vector3f(), new Vector3f(), new Vector3f(1.0F, 1.0F, 1.0F));
    public final Vector3fc rotation;
    public final Vector3fc translation;
    public final Vector3fc scale;

    public Transformation(Vector3fc rotation, Vector3fc translation, Vector3fc scale) {
        this.rotation = new Vector3f(rotation);
        this.translation = new Vector3f(translation);
        this.scale = new Vector3f(scale);
    }

    public void apply() {
        if (this != IDENTITY) {
            float angleX = this.rotation.x();
            float angleY = this.rotation.y();
            float angleZ = this.rotation.z();

            GL11.glTranslatef(this.translation.x(), this.translation.y(), this.translation.z());
            GL11.glRotatef(angleX, 1, 0, 0);
            GL11.glRotatef(angleY, 0, 1, 0);
            GL11.glRotatef(angleZ, 0, 0, 1);
            GL11.glScalef(this.scale.x(), this.scale.y(), this.scale.z());
        }
    }

    public boolean equals(Object o) {
        if (this == o) {
            return true;
        } else if (this.getClass() != o.getClass()) {
            return false;
        } else {
            Transformation transformation = (Transformation)o;
            return this.rotation.equals(transformation.rotation) && this.scale.equals(transformation.scale) && this.translation.equals(transformation.translation);
        }
    }

    public int hashCode() {
        int hash = this.rotation.hashCode();
        hash = 31 * hash + this.translation.hashCode();
        hash = 31 * hash + this.scale.hashCode();
        return hash;
    }

    @Environment(EnvType.CLIENT)
    public static class Deserializer implements JsonDeserializer<Transformation> {
        private static final Vector3f DEFAULT_ROTATION = new Vector3f(0.0F, 0.0F, 0.0F);
        private static final Vector3f DEFAULT_TRANSLATION = new Vector3f(0.0F, 0.0F, 0.0F);
        private static final Vector3f DEFAULT_SCALE = new Vector3f(1.0F, 1.0F, 1.0F);

        protected Deserializer() {
        }

        public Transformation deserialize(JsonElement jsonElement, Type type, JsonDeserializationContext jsonDeserializationContext) throws JsonParseException {
            JsonObject object = jsonElement.getAsJsonObject();
            Vector3f rotation = this.parseVector3f(object, "rotation", DEFAULT_ROTATION);
            Vector3f translation = this.parseVector3f(object, "translation", DEFAULT_TRANSLATION);
            translation.mul(0.0625F);
            translation.set(MathHelper.clamp(translation.x, -5.0F, 5.0F), MathHelper.clamp(translation.y, -5.0F, 5.0F), MathHelper.clamp(translation.z, -5.0F, 5.0F));
            Vector3f scale = this.parseVector3f(object, "scale", DEFAULT_SCALE);
            scale.set(MathHelper.clamp(scale.x, -4.0F, 4.0F), MathHelper.clamp(scale.y, -4.0F, 4.0F), MathHelper.clamp(scale.z, -4.0F, 4.0F));
            return new Transformation(rotation, translation, scale);
        }

        private Vector3f parseVector3f(JsonObject json, String key, Vector3f fallback) {
            if (!json.has(key)) {
                return fallback;
            } else {
                JsonArray jsonArray = JsonHelper.getArray(json, key);
                if (jsonArray.size() != 3) {
                    throw new JsonParseException("Expected 3 " + key + " values, found: " + jsonArray.size());
                } else {
                    float[] positions = new float[3];

                    for(int i = 0; i < positions.length; ++i) {
                        positions[i] = JsonHelper.asFloat(jsonArray.get(i), key + "[" + i + "]");
                    }

                    return new Vector3f(positions[0], positions[1], positions[2]);
                }
            }
        }
    }
}
