package com.reg21meme.jojo.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.IOException;
import java.io.Reader;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Builds a vanilla model (a {@link ModelPart} tree) from a box-UV Bedrock geo.json, the format our model scripts
 * write (and tools/common/geo_preview.py draws), so a model made by a script can be a vanilla one: a
 * {@code HumanoidModel} that vanilla's armor layer dresses. Bones become parts with the same names; only bone
 * rotations (cubes can't turn on their own in a vanilla model).
 * <p>
 * Geo space is y up with the ground at 0; vanilla's is y down with the ground at 24, x and z the same. So a bone at
 * pivot P under a parent at Q sits at (P.x - Q.x, Q.y - P.y, P.z - Q.z) (a root bone's Q is (0, 24, 0)), a cube from
 * origin O, size S goes from (O.x - P.x, P.y - O.y - S.y, O.z - P.z) in its part, and a bone's rotation in degrees is
 * the part's in radians, unchanged (both flips together are a half turn round z, which keeps each turn's sense).
 */
public final class GeoBoxModel {
    private GeoBoxModel() {}

    public static ModelPart load(ResourceManager resources, ResourceLocation location) {
        try (Reader reader = resources.openAsReader(location)) {
            JsonObject geo = JsonParser.parseReader(reader).getAsJsonObject()
                    .getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();
            JsonObject description = geo.getAsJsonObject("description");
            Map<String, JsonObject> bones = new LinkedHashMap<>();
            for (JsonElement element : geo.getAsJsonArray("bones")) {
                JsonObject bone = element.getAsJsonObject();
                bones.put(bone.get("name").getAsString(), bone);
            }
            MeshDefinition mesh = new MeshDefinition();
            Map<String, PartDefinition> parts = new HashMap<>();
            for (String name : bones.keySet()) {
                add(name, bones, parts, mesh.getRoot());
            }
            return LayerDefinition.create(mesh, description.get("texture_width").getAsInt(),
                    description.get("texture_height").getAsInt()).bakeRoot();
        } catch (IOException | RuntimeException e) {
            throw new IllegalStateException("Couldn't build a model from " + location, e);
        }
    }

    private static PartDefinition add(String name, Map<String, JsonObject> bones, Map<String, PartDefinition> parts, PartDefinition root) {
        PartDefinition done = parts.get(name);
        if (done != null) {
            return done;
        }
        JsonObject bone = bones.get(name);
        float[] pivot = vec(bone, "pivot");
        String parentName = bone.has("parent") ? bone.get("parent").getAsString() : null;
        PartDefinition parent = parentName == null ? root : add(parentName, bones, parts, root);
        float[] parentPivot = parentName == null ? new float[] {0, 24, 0} : vec(bones.get(parentName), "pivot");
        float[] rotation = vec(bone, "rotation");
        PartPose pose = PartPose.offsetAndRotation(pivot[0] - parentPivot[0], parentPivot[1] - pivot[1], pivot[2] - parentPivot[2],
                (float) Math.toRadians(rotation[0]), (float) Math.toRadians(rotation[1]), (float) Math.toRadians(rotation[2]));
        CubeListBuilder cubes = CubeListBuilder.create();
        if (bone.has("cubes")) {
            for (JsonElement element : bone.getAsJsonArray("cubes")) {
                JsonObject cube = element.getAsJsonObject();
                if (cube.has("rotation")) {
                    throw new IllegalArgumentException("cube rotation in bone " + name + ": a vanilla model can't turn one cube");
                }
                JsonArray uv = cube.getAsJsonArray("uv");
                float[] origin = vec(cube, "origin");
                float[] size = vec(cube, "size");
                float inflate = cube.has("inflate") ? cube.get("inflate").getAsFloat() : 0;
                boolean mirror = cube.has("mirror") && cube.get("mirror").getAsBoolean();
                cubes.texOffs(uv.get(0).getAsInt(), uv.get(1).getAsInt()).mirror(mirror)
                        .addBox(origin[0] - pivot[0], pivot[1] - origin[1] - size[1], origin[2] - pivot[2],
                                size[0], size[1], size[2], new CubeDeformation(inflate));
            }
        }
        PartDefinition part = parent.addOrReplaceChild(name, cubes, pose);
        parts.put(name, part);
        return part;
    }

    private static float[] vec(JsonObject object, String key) {
        float[] out = new float[3];
        if (object.has(key)) {
            JsonArray array = object.getAsJsonArray(key);
            for (int i = 0; i < 3; i++) {
                out[i] = array.get(i).getAsFloat();
            }
        }
        return out;
    }
}
