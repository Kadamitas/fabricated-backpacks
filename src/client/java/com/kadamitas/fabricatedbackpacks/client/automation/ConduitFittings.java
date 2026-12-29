package com.kadamitas.fabricatedbackpacks.client.automation;

import com.kadamitas.fabricatedbackpacks.automation.conduit.ConduitGeometry;
import com.kadamitas.fabricatedbackpacks.automation.conduit.ConduitVisualState;
import com.kadamitas.fabricatedbackpacks.automation.engine.SteamEngineBlock;
import com.kadamitas.fabricatedbackpacks.block.BackpackBlock;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.function.Consumer;

/** The control plate belongs to the pipe. Only the narrow sleeve extends into a recessed model. */
final class ConduitFittings {
    private static final Direction[] SIDES = Direction.values();
    private static final int BAG = 1, ENGINE = 5, CHEST = 9;
    private static final Vec3 CENTER = new Vec3(8, 8, 8);
    private ConduitFittings() {}

    record Key(ConduitVisualState visual, int mounts) {
        int mount(Direction side) { return mounts >>> (side.ordinal() * 4) & 15; }
    }

    // The render region is already loaded. No capability lookups, contents or private settings.
    static Key inspect(BlockAndTintGetter view, BlockPos pos, ConduitVisualState visual) {
        int mounts = 0;
        for (var side : SIDES) {
            if (!visual.hasEndpoint(side)) continue;
            var state = view.getBlockState(pos.relative(side));
            int mount;
            if (state.getBlock() instanceof BackpackBlock) mount = BAG + state.getValue(BackpackBlock.FACING).get2DDataValue();
            else if (state.getBlock() instanceof SteamEngineBlock) mount = ENGINE + state.getValue(SteamEngineBlock.FACING).get2DDataValue();
            else if (state.getBlock() instanceof ChestBlock) mount = CHEST;
            else continue;
            mounts |= mount << (4 * side.ordinal());
        }
        return new Key(visual, mounts);
    }

    static void emit(Key key, ConduitGeometry.Part plate, BakedQuad.MaterialInfo tube,
                     BakedQuad.MaterialInfo collar, Consumer<BakedQuad> output) {
        Direction side = plate.side();
        Vec3 start = ConduitGeometry.faceCenter(key.visual, plate.kind(), side).scale(16);
        Vec3 axis = side.getUnitVec3();
        int mount = key.mount(side);
        if (mount == CHEST && side == Direction.UP) return; // The underside is flush with the block.
        Vec3 end = mount == CHEST ? start.add(axis.scale(side == Direction.DOWN ? 2 : 1))
                : anchor(mount, side, start);
        double radius = Integer.bitCount(key.visual.installedMask()) == 1 ? 1.24 : 1;
        boolean overheadStrap = mount < ENGINE && side == Direction.DOWN && (start.x != 8 || start.z != 8);
        hose(start, end, axis, radius, overheadStrap, tube, collar, output);
    }

    /** Project into the north-facing model, choose a solid landing and rotate back to the world. */
    private static Vec3 anchor(int mount, Direction side, Vec3 start) {
        boolean bag = mount < ENGINE;
        Direction facing = Direction.from2DDataValue(mount - (bag ? BAG : ENGINE));
        Vec3 right = facing.getClockWise().getUnitVec3();
        Vec3 back = facing.getOpposite().getUnitVec3();
        Vec3 center = CENTER.add(side.getUnitVec3().scale(16));
        Vec3 delta = start.subtract(center);
        double x = 8 + delta.dot(right), y = 8 + delta.y, z = 8 + delta.dot(back);
        Vec3 local = bag ? bag(x, y, z) : engine(x, y, z);
        return center.add(right.scale(local.x - 8)).add(0, local.y - 8, 0).add(back.scale(local.z - 8));
    }

    private static Vec3 bag(double x, double y, double z) {
        if (y == 0) return new Vec3(x, .5, Math.max(5.8, z));
        if (y == 16) {
            // Lead the outer lines behind the lid to the two strap loops, the center to the handle.
            return x == 8 ? new Vec3(8, 13.5, 10.875) : new Vec3(x < 8 ? 4.8 : 11.2, 11, 13.3);
        }
        if (z == 16) return new Vec3(x, Math.min(y, 9.7), x == 8 ? 12 : 13);
        if (z == 0) {
            // Stay to the sides of the pocket display and below the swinging buckles.
            if (y < 7) return new Vec3(x, y, 2);
            return new Vec3(x == 8 ? 8 : x < 8 ? 4.05 : 11.95, 8.2, 5);
        }
        if (y < 7) return new Vec3(x == 0 ? 1 : 15, y, Math.clamp(z, 6.5, 10.0));
        return new Vec3(x == 0 ? 3 : 13, y > 9 ? 9.65 : 8.25, Math.clamp(z, 5.9, 11.1));
    }

    // The boiler, cylinder mount, water inlet and bearing are stationary even at full speed.
    private static Vec3 engine(double x, double y, double z) {
        if (y == 0) return new Vec3(x, 0, z);
        if (y == 16) {
            if (z < 7) return x < 8 ? new Vec3(3, 11, 4.4) : new Vec3(10.75, 8.95, 6.3);
            if (x < 8) return new Vec3(5, 15.4, 11);
            return x > 8 ? new Vec3(11, 3.65, 14.5) : new Vec3(7.85, 10.45, 9.65);
        }
        if (z == 0) {
            // Stay ahead of the moving crank (z >= 2.6) or above its full sweep.
            if (y > 9) return new Vec3(3, 10.6, 3);
            if (y < 7) return x < 8 ? new Vec3(3.5, 5, 2) : new Vec3(11, 2.85, 1.5);
            return new Vec3(3.8, 8, 1.95);
        }
        if (z == 16) {
            if (x > 9 && y < 7) return new Vec3(11, 3, 15.4);
            if (y > 9) return new Vec3(Math.min(x, 7.15), 9.35, 12.35);
            return new Vec3(Math.min(x, 7.65), Math.max(y, 6.35), 13.25);
        }
        if (x == 0) {
            if (z < 7) return y < 7 ? new Vec3(1.5, 5, 3) : new Vec3(1.2, 8.3, 3.25);
            if (y < 7) return new Vec3(.6, 6.25, 10.25);
            return new Vec3(1.5, Math.min(y, 9.35), Math.max(z, 8.45));
        }
        if (z < 7) return y < 7 ? new Vec3(11.65, 5, 6.15) : new Vec3(12, 8, 6.15);
        if (z > 9 && y < 7) return new Vec3(12, 2.75, 14.4);
        return new Vec3(8.25, Math.min(y, 9.3), Math.max(z, 9.35));
    }

    /** Join square sections with a reducer, a flexible narrow run and a crimp set into the model. */
    private static void hose(Vec3 start, Vec3 end, Vec3 axis, double radius, boolean overheadStrap,
                             BakedQuad.MaterialInfo tube,
                             BakedQuad.MaterialInfo collar, Consumer<BakedQuad> output) {
        double depth = end.subtract(start).dot(axis);
        if (depth <= 0) return;
        Vec3 u = (axis.y == 0 ? Direction.UP : Direction.EAST).getUnitVec3();
        Vec3 v = axis.cross(u);
        double neck = Math.min(.85, depth * .28);
        Vec3 a = start.add(axis.scale(neck));
        // A cable from overhead runs flat across the bag before dropping down the back.
        Vec3 b = end.subtract(axis.scale(overheadStrap ? depth - neck : neck));
        // Miter the two ends of a slanted span so the cable keeps its thickness through bends.
        Vec3 tangent = b.subtract(a).normalize();
        double slope = Math.min(1 / (1 + tangent.dot(axis)), neck * .84);
        Vec3 across = u.subtract(axis.scale(tangent.dot(u) * slope));
        Vec3 up = v.subtract(axis.scale(tangent.dot(v) * slope));
        var socket = ring(start, u, v, radius);
        var shoulder = ring(a, across, up, .59);
        var tip = ring(b, across, up, .55);
        var rim = ring(end.subtract(axis.scale(neck * .55)), u, v, .81);
        var seat = ring(end.add(axis.scale(.24)), u, v, .81);
        band(socket, shoulder, tube, output);
        band(shoulder, tip, tube, output);
        if (overheadStrap) {
            var elbow = ring(end.subtract(axis.scale(neck)), u, v, .55);
            band(tip, elbow, tube, output);
            tip = elbow;
        }
        band(tip, rim, collar, output);
        band(rim, seat, collar, output);
        var sprite = collar.sprite();
        output.accept(new BakedQuad(seat[0], seat[1], seat[2], seat[3],
                UVPair.pack(sprite.getU(0), sprite.getV(0)), UVPair.pack(sprite.getU(1), sprite.getV(0)),
                UVPair.pack(sprite.getU(1), sprite.getV(1)), UVPair.pack(sprite.getU(0), sprite.getV(1)),
                Direction.getApproximateNearest((float) axis.x, (float) axis.y, (float) axis.z), collar));
    }

    private static Vector3f[] ring(Vec3 point, Vec3 u, Vec3 v, double radius) {
        Vec3 a = u.add(v).scale(radius), b = u.subtract(v).scale(radius);
        return new Vector3f[]{vertex(point.subtract(a)), vertex(point.add(b)), vertex(point.add(a)), vertex(point.subtract(b))};
    }

    private static Vector3f vertex(Vec3 p) { return new Vector3f((float) p.x / 16, (float) p.y / 16, (float) p.z / 16); }

    private static void band(Vector3f[] front, Vector3f[] back, BakedQuad.MaterialInfo info, Consumer<BakedQuad> output) {
        var sprite = info.sprite();
        float left = sprite.getU(.001F), right = sprite.getU(.999F);
        float top = sprite.getV(.001F), bottom = sprite.getV(.999F);
        for (int i = 0; i < 4; i++) {
            int next = (i + 1) % 4;
            var normal = new Vector3f(front[next]).sub(front[i]).cross(new Vector3f(back[i]).sub(front[i]));
            output.accept(new BakedQuad(front[i], front[next], back[next], back[i],
                    UVPair.pack(left, top), UVPair.pack(left, bottom), UVPair.pack(right, bottom), UVPair.pack(right, top),
                    Direction.getApproximateNearest(normal.x, normal.y, normal.z), info));
        }
    }
}
