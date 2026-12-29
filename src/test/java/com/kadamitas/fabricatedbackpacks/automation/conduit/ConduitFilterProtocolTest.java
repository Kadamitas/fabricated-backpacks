package com.kadamitas.fabricatedbackpacks.automation.conduit;

import io.netty.handler.codec.DecoderException;
import net.minecraft.SharedConstants;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import static com.kadamitas.fabricatedbackpacks.network.PacketAssertions.*;
import static org.junit.jupiter.api.Assertions.*;

class ConduitFilterProtocolTest {
    private static final Identifier STONE = Identifier.withDefaultNamespace("stone");
    private static final Identifier WATER = Identifier.withDefaultNamespace("water");

    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    static Stream<ConduitFilterAction> actions() {
        return Stream.of(ConduitKind.ITEM, ConduitKind.FLUID).flatMap(kind -> Stream.of(
                new ConduitFilterAction(17, kind, ConduitFilterAction.Operation.SET_MODE, 2, Optional.empty()),
                new ConduitFilterAction(17, kind, ConduitFilterAction.Operation.SET_ENTRY, 8,
                        Optional.of(kind == ConduitKind.ITEM ? STONE : WATER)),
                new ConduitFilterAction(17, kind, ConduitFilterAction.Operation.CLEAR_ENTRY, 0, Optional.empty())));
    }

    @ParameterizedTest
    @MethodSource("actions")
    void everyMutationCrossesActualBytesWithoutRegistryNumericIds(ConduitFilterAction action) {
        assertRoundTrip(ConduitFilterAction.STREAM_CODEC, action);
    }

    @Test
    void aViewerSnapshotPreservesTheFixedFaceAndSparsePolicies() {
        var item = new ConduitFilter(ConduitFilterMode.ALLOW, Map.of(0, STONE, 8, Identifier.parse("removed_mod:part")));
        var fluid = new ConduitFilter(ConduitFilterMode.BLOCK, Map.of(4, WATER));
        var snapshot = new ConduitFilterState(17, Direction.SOUTH, item, fluid);
        assertRoundTrip(ConduitFilterState.STREAM_CODEC, snapshot);
        assertRoundTrip(ConduitFilter.STREAM_CODEC, ConduitFilter.EMPTY);
    }

    @Test
    void requestConstructionRejectsEnergyWrongRowsAndUnexpectedIdentifierFields() {
        assertThrows(IllegalArgumentException.class, () -> new ConduitFilterAction(17, ConduitKind.ENERGY,
                ConduitFilterAction.Operation.SET_MODE, 0, Optional.empty()));
        for (int row : new int[]{-1, 9, Integer.MAX_VALUE})
            assertThrows(IllegalArgumentException.class, () -> new ConduitFilterAction(17, ConduitKind.ITEM,
                    ConduitFilterAction.Operation.SET_ENTRY, row, Optional.of(STONE)));
        assertThrows(IllegalArgumentException.class, () -> new ConduitFilterAction(-1, ConduitKind.ITEM,
                ConduitFilterAction.Operation.SET_MODE, 0, Optional.empty()));
        assertThrows(IllegalArgumentException.class, () -> new ConduitFilterAction(17, ConduitKind.ITEM,
                ConduitFilterAction.Operation.SET_MODE, 3, Optional.empty()));
        assertThrows(IllegalArgumentException.class, () -> new ConduitFilterAction(17, ConduitKind.ITEM,
                ConduitFilterAction.Operation.SET_ENTRY, 0, Optional.empty()));
        assertThrows(IllegalArgumentException.class, () -> new ConduitFilterAction(17, ConduitKind.FLUID,
                ConduitFilterAction.Operation.CLEAR_ENTRY, 0, Optional.of(WATER)));
        assertThrows(IllegalArgumentException.class, () -> new ConduitFilterAction(17, ConduitKind.ITEM,
                ConduitFilterAction.Operation.SET_MODE, 0, Optional.of(STONE)));
    }

    @Test
    void invalidWireKindsOperationsAndFacesAreNotWrappedIntoValidEnums() {
        for (int kind : new int[]{-1, 2, Integer.MAX_VALUE}) {
            assertRejected(ConduitFilterAction.STREAM_CODEC, DecoderException.class,
                    buffer -> buffer.writeVarInt(17).writeVarInt(kind));
        }
        assertRejected(ConduitFilterAction.STREAM_CODEC, DecoderException.class,
                buffer -> buffer.writeVarInt(17).writeVarInt(0).writeVarInt(3));
        assertRejected(ConduitFilterState.STREAM_CODEC, DecoderException.class,
                buffer -> buffer.writeVarInt(17).writeVarInt(6));
    }

    @Test
    void wireBoundsRejectOversizedCountsRowsDuplicatesAndIdentifierLengths() {
        // No entries follow these invalid headers. Reading past either would throw a buffer underflow.
        assertRejected(ConduitFilter.STREAM_CODEC, DecoderException.class, buffer -> buffer.writeByte(0).writeByte(255));
        assertRejected(ConduitFilter.STREAM_CODEC, DecoderException.class, buffer -> buffer.writeByte(1).writeByte(1).writeByte(9));
        assertRejected(ConduitFilter.STREAM_CODEC, DecoderException.class, buffer -> {
            buffer.writeByte(1).writeByte(2).writeByte(0);
            buffer.writeUtf(STONE.toString());
            buffer.writeByte(8);
            buffer.writeUtf(STONE.toString());
        });
        assertRejected(ConduitFilterAction.STREAM_CODEC, DecoderException.class, buffer -> {
            buffer.writeVarInt(17).writeVarInt(0).writeVarInt(1).writeVarInt(0).writeBoolean(true);
            buffer.writeUtf("m:" + "x".repeat(255));
        });
    }

    @Test
    void aTruncatedViewerSnapshotCannotBecomeAnEmptyUnrestrictedPolicy() {
        var expected = new ConduitFilterState(17, Direction.EAST, ConduitFilter.DENY_ALL,
                ConduitFilter.EMPTY.withEntry(8, WATER));
        assertRejected(ConduitFilterState.STREAM_CODEC, RuntimeException.class, buffer -> {
            ConduitFilterState.STREAM_CODEC.encode(buffer, expected);
            buffer.writerIndex(buffer.writerIndex() - 1);
        });
    }
}
