package com.kadamitas.fabricatedbackpacks.network;

import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

/** Exercise the wire format without a registry of numeric item, fluid or song IDs. */
public final class PacketAssertions {
    private PacketAssertions() {}

    public static <T> T assertRoundTrip(StreamCodec<RegistryFriendlyByteBuf, T> codec, T expected) {
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            codec.encode(buffer, expected);
            assertTrue(buffer.isReadable());
            T decoded = codec.decode(buffer);
            assertEquals(expected, decoded);
            assertEquals(0, buffer.readableBytes(), "Trailing bytes after decoding " + expected);
            return decoded;
        } finally {
            buffer.release();
        }
    }

    public static void assertRejected(StreamCodec<RegistryFriendlyByteBuf, ?> codec, Class<? extends RuntimeException> error,
                                      Consumer<RegistryFriendlyByteBuf> write) {
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            write.accept(buffer);
            assertThrows(error, () -> codec.decode(buffer));
        } finally {
            buffer.release();
        }
    }
}
