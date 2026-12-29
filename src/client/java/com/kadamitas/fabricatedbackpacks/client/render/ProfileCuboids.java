package com.kadamitas.fabricatedbackpacks.client.render;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Unit;

import java.io.IOException;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;

/** Named model pixels shared by placed, wearable and moving machine geometry. Runs on resource reload. */
public final class ProfileCuboids {
    private static final Set<Float> ROTATIONS = Set.of(-45F, -22.5F, 0F, 22.5F, 45F);
    private ProfileCuboids() {}

    public static JsonObject read(ResourceManager resources, Identifier file, int maxSchema) {
        try (var reader = resources.openAsReader(file)) {
            var document = JsonParser.parseReader(reader).getAsJsonObject();
            int schema = document.get("schema").getAsInt();
            if (schema < 1 || schema > maxSchema) throw new IllegalArgumentException("Unsupported profile version " + schema);
            var atlas = document.getAsJsonArray("atlas_size");
            if (atlas.size() != 2 || atlas.get(0).getAsInt() != 64 || atlas.get(1).getAsInt() != 64)
                throw new IllegalArgumentException("Model atlases must be 64 by 64");
            return document;
        } catch (IOException | RuntimeException failure) {
            throw new IllegalStateException("Cannot read model profile " + file, failure);
        }
    }

    /** Group by material and moving joint. Only the worn bag mirrors its coordinates into torso space. */
    public static <K> Map<K, Model<Unit>> bake(JsonArray parts, Set<String> include, float[] torsoOffset,
                                               BiFunction<String, String, K> group) {
        if (parts.isEmpty() || parts.size() > 96) throw new IllegalArgumentException("Invalid model part count");
        var meshes = new LinkedHashMap<K, MeshDefinition>();
        var names = new HashSet<String>();
        for (var value : parts) {
            var part = value.getAsJsonObject();
            String name = part.get("name").getAsString();
            if (!name.matches("[a-z0-9_]+") || !names.add(name))
                throw new IllegalArgumentException("Invalid or repeated part " + name);
            if (!include.isEmpty() && !include.contains(name)) continue;
            var key = group.apply(name, part.get("texture").getAsString());
            var mesh = meshes.computeIfAbsent(key, ignored -> new MeshDefinition());
            add(mesh, name, part, torsoOffset);
        }
        if (!names.containsAll(include)) throw new IllegalArgumentException("Joint refers to missing parts");
        var result = new LinkedHashMap<K, Model<Unit>>();
        meshes.forEach((key, mesh) -> result.put(key, BlockModelParts.bake(mesh)));
        return result;
    }

    private static void add(MeshDefinition mesh, String name, JsonObject part, float[] torsoOffset) {
        float[] from = vector(part.getAsJsonArray("from"));
        float[] to = vector(part.getAsJsonArray("to"));
        float[] size = new float[3];
        for (int axis = 0; axis < 3; axis++) {
            size[axis] = to[axis] - from[axis];
            if (from[axis] < -16 || to[axis] > 32 || size[axis] <= 0)
                throw new IllegalArgumentException("Invalid bounds for " + name);
            if (torsoOffset != null) from[axis] = torsoOffset[axis] - to[axis];
        }
        if (2 * (size[0] + size[2]) > 64 || size[1] + size[2] > 64)
            throw new IllegalArgumentException("Atlas overflow for " + name);
        var pose = PartPose.ZERO;
        if (part.has("rotation")) {
            var rotation = part.getAsJsonObject("rotation");
            float[] pivot = vector(rotation.getAsJsonArray("origin"));
            float degrees = finite(rotation, "angle");
            if (!ROTATIONS.contains(degrees)) throw new IllegalArgumentException("Unsupported rotation for " + name);
            int axis = switch (rotation.get("axis").getAsString()) {
                case "x" -> 0;
                case "y" -> 1;
                case "z" -> 2;
                default -> throw new IllegalArgumentException("Unknown axis for " + name);
            };
            float[] angles = new float[3];
            angles[axis] = (float) Math.toRadians(degrees);
            for (int i = 0; i < 3; i++) {
                if (torsoOffset != null) pivot[i] = torsoOffset[i] - pivot[i];
                from[i] -= pivot[i];
            }
            pose = PartPose.offsetAndRotation(pivot[0], pivot[1], pivot[2], angles[0], angles[1], angles[2]);
        }
        mesh.getRoot().addOrReplaceChild(name, CubeListBuilder.create().texOffs(0, 0)
                .addBox(from[0], from[1], from[2], size[0], size[1], size[2]), pose);
    }

    public static Identifier texture(String material) {
        var id = Identifier.parse(material);
        return Identifier.fromNamespaceAndPath(id.getNamespace(), "textures/" + id.getPath() + ".png");
    }

    public static float finite(JsonObject object, String key) {
        float value = object.get(key).getAsFloat();
        if (!Float.isFinite(value)) throw new IllegalArgumentException("Non-finite " + key);
        return value;
    }

    public static float[] vector(JsonArray array) {
        if (array == null || array.size() != 3) throw new IllegalArgumentException("Expected three coordinates");
        float[] result = new float[3];
        for (int i = 0; i < 3; i++) {
            result[i] = array.get(i).getAsFloat();
            if (!Float.isFinite(result[i])) throw new IllegalArgumentException("Non-finite model coordinate");
        }
        return result;
    }
}
