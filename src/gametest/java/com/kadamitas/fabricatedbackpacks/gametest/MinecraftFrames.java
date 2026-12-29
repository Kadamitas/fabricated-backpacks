package com.kadamitas.fabricatedbackpacks.gametest;

import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Screenshot;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;

/** Opt-in footage of real client ticks. Only the render interpolation varies within a tick. */
final class MinecraftFrames {
    private static final Path FOLDER = Path.of("screenshots");
    private final ClientGameTestContext context;
    private final AtomicInteger saved = new AtomicInteger();
    private int next;

    MinecraftFrames(ClientGameTestContext context) {
        this.context = context;
        try { Files.createDirectories(FOLDER); }
        catch (IOException failure) { throw new UncheckedIOException(failure); }
    }

    void film(int ticks) {
        for (int tick = 0; tick < ticks; tick++) {
            context.waitTick();
            context.runOnClient(client -> {
                var renderer = client.gameRenderer;
                for (int step = 1; step <= 3; step++) {
                    var frame = new Moment(step / 3F);
                    renderer.update(frame);
                    renderer.extract(frame, true);
                    renderer.render();
                    RenderSystem.getDevice().createCommandEncoder().submit();
                    var file = FOLDER.resolve(String.format(Locale.ROOT, "frame-%04d.png", next++));
                    Screenshot.takeScreenshot(renderer.mainRenderTarget(), image -> {
                        try (image) { image.writeToFile(file); saved.incrementAndGet(); }
                        catch (IOException failure) { throw new UncheckedIOException(failure); }
                    });
                }
            });
        }
    }

    void finish() {
        context.waitFor(client -> saved.get() == next);
        System.out.println("Saved " + next + " Minecraft frames at 60 fps");
    }

    private record Moment(float fraction) implements DeltaTracker {
        public float getGameTimeDeltaTicks() { return 1 / 3F; }
        public float getGameTimeDeltaPartialTick(boolean ignoreFreeze) { return fraction; }
        public float getRealtimeDeltaTicks() { return 1 / 3F; }
    }
}
