package com.kadamitas.fabricatedbackpacks.browser;

import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.kadamitas.fabricatedbackpacks.network.PacketAssertions.*;
import static org.junit.jupiter.api.Assertions.*;

class BrowserProtocolTest {
    @Test void requestCursorsAreBoundedAndRoundTripWithoutItemData() {
        assertThrows(IllegalArgumentException.class, () -> new BrowserCatalogRequest(-1, 0));
        assertThrows(IllegalArgumentException.class, () -> new BrowserCatalogRequest(0, -1));
        assertThrows(IllegalArgumentException.class, () -> new BrowserCatalogRequest(0, 100_001));
        assertRoundTrip(BrowserCatalogRequest.STREAM_CODEC, new BrowserCatalogRequest(42, 100_000));
    }

    @Test void catalogBoundsRejectMalformedPages() {
        assertThrows(IllegalArgumentException.class, () -> new BrowserCatalogPage(0, 0, 0, 0, false, 0, List.of()));
        assertThrows(IllegalArgumentException.class, () -> new BrowserCatalogPage(1, -1, 0, 0, false, 0, List.of()));
        assertThrows(IllegalArgumentException.class, () -> new BrowserCatalogPage(1, 4, 3, 0, false, 0, List.of()));
        assertThrows(IllegalArgumentException.class, () -> new BrowserCatalogPage(1, 0, 100_001, 0, false, 0, List.of()));
        assertThrows(IllegalArgumentException.class, () -> new BrowserCatalogPage(1, 0, 0, 0, false, -1, List.of()));
        assertThrows(IllegalArgumentException.class, () -> new BrowserCatalogPage(1, 0, 1, 0, false, 0, List.of()));
    }

    @Test void emptyCatalogRoundTripsAndRejectsOversizedEntryCountBeforeAllocation() {
        assertRoundTrip(BrowserCatalogPage.STREAM_CODEC, new BrowserCatalogPage(7, 0, 0, 3, false, 20, List.of()));
        assertRejected(BrowserCatalogPage.STREAM_CODEC, IllegalArgumentException.class, buffer -> {
            buffer.writeVarLong(1);
            buffer.writeVarInt(0);
            buffer.writeVarInt(65);
            buffer.writeVarInt(0);
            buffer.writeBoolean(false);
            buffer.writeVarLong(0);
            buffer.writeVarInt(65);
        });
    }

    @Test void transferRequestCarriesIdentitiesAndABoundedMaximumFlag() {
        Identifier recipe = Identifier.fromNamespaceAndPath("minecraft", "oak_planks");
        assertThrows(IllegalArgumentException.class, () -> new BrowserTransferRequest(0, 1, recipe, 1));
        assertThrows(IllegalArgumentException.class, () -> new BrowserTransferRequest(1, -1, recipe, 1));
        assertThrows(IllegalArgumentException.class, () -> new BrowserTransferRequest(1, 1, recipe, 0));
        assertThrows(NullPointerException.class, () -> new BrowserTransferRequest(1, 1, null, 1));
        for (boolean maximum : new boolean[] {false, true}) {
            assertRoundTrip(BrowserTransferRequest.STREAM_CODEC, new BrowserTransferRequest(2, 15, recipe, 32, maximum));
        }
    }

    @Test void transferResponsesCarryCorrelationAndBoundedFeedback() {
        assertThrows(IllegalArgumentException.class, () -> new BrowserTransferResult(0, false, "rejected"));
        assertThrows(IllegalArgumentException.class, () -> new BrowserTransferResult(1, false, "x".repeat(129)));
        assertThrows(IllegalArgumentException.class, () -> new BrowserTransferResult(1, false, null));
        assertRoundTrip(BrowserTransferResult.STREAM_CODEC,
                new BrowserTransferResult(43, false, "browser.fabricated_backpacks.invalid_menu"));
    }

    @Test void contextMessagesOnlyDescribeAnExistingServerMenu() {
        assertThrows(IllegalArgumentException.class, () -> new BrowserContextRequest(-1));
        assertThrows(IllegalArgumentException.class, () -> new BrowserContext(-1, true, false));
        assertRoundTrip(BrowserContextRequest.STREAM_CODEC, new BrowserContextRequest(38));
        for (BrowserWorkstation workstation : BrowserWorkstation.values()) {
            assertRoundTrip(BrowserContext.STREAM_CODEC, new BrowserContext(38, workstation, true));
        }
        assertRejected(BrowserContext.STREAM_CODEC, IllegalArgumentException.class, buffer -> {
            buffer.writeVarInt(38);
            buffer.writeVarInt(BrowserWorkstation.values().length);
            buffer.writeBoolean(false);
        });
    }

    @Test void contextRequiresAnExactSupportedRecipeType() {
        assertTrue(BrowserWorkstation.SMELTING.accepts(Identifier.withDefaultNamespace("smelting")));
        assertFalse(BrowserWorkstation.SMELTING.accepts(Identifier.withDefaultNamespace("blasting")));
        assertFalse(BrowserWorkstation.SMOKING.accepts(Identifier.fromNamespaceAndPath("custom", "smoking")));
        assertFalse(BrowserWorkstation.NONE.accepts(Identifier.withDefaultNamespace("crafting")));
        assertThrows(IllegalArgumentException.class, () -> BrowserWorkstation.fromId(-1));
    }
}
