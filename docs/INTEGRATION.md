# Item, fluid and energy integration

This guide covers **Minecraft Java Edition 26.4.1**. See [verification](VERIFICATION.md) for the checks that ran in each environment.

## Shared interfaces

The mod uses the same inventory, upgrade, sided-access and routing rules on all four loaders. Use the resource API of the loader your integration targets.

### Fabric and Quilt

| Resource | Placed backpack | Backpack in an item context |
| --- | --- | --- |
| Items | Fabric `ItemStorage.SIDED` | Fabric `ItemStorage.ITEM` |
| Fluids | Fabric `FluidStorage.SIDED` | Fabric `FluidStorage.ITEM` |
| Energy | Team Reborn `EnergyStorage.SIDED` | Team Reborn `EnergyStorage.ITEM` |

Fabric requires the matching Fabric API and includes Energy 5.0.0. The [Quilt build](../ports/quilt/README.md) bundles the API modules it uses and Energy. See the upstream [Fabric Transfer API](https://wiki.fabricmc.net/tutorial:transfer-api) and [Team Reborn Energy contract](https://github.com/TechReborn/Energy/blob/master/src/main/java/team/reborn/energy/api/EnergyStorage.java).

### NeoForge and Forge

| Loader | Items and fluids | Power | How a move finishes |
| --- | --- | --- | --- |
| NeoForge | `ResourceHandler<ItemResource>`, `ResourceHandler<FluidResource>` | `EnergyHandler` | Uses the caller's native transaction, including nested transfers |
| Forge | `IItemHandler`, `IFluidHandler`, `IFluidHandlerItem` | `IEnergyStorage` | Simulates, checks the live capability again, then executes the agreed amount |

Both native fluid APIs operate in whole mB. A tank with 1,864 droplets can supply 23 mB and retain the last droplet. A simulation or a transfer too small for one mB leaves the whole amount available. Forge 68 cannot represent every component patch in a fluid stack. The bridge refuses unsupported values to preserve data. Third-party Forge handlers must honor their own simulations. Forge offers no general way to undo an external handler that changes its answer after executing.

### Shared behavior

Item access exposes permitted backpack contents, not its upgrade inventory or
the backpack item itself. Filters, remembered slots, enhanced stack capacity,
Infinity permissions and enabled Inception traversal still apply. Vanilla
hoppers can also use the placed backpack's container interface.

Stored fluid requires an installed tank. An enabled fluid-void policy can
intentionally accept and discard matching fluid without storing it. Variants retain their components;
fluids with different components are not silently combined. Fabric measures
fluid in droplets: one bucket is 81,000 droplets, equivalent to 1,000 mB in the
backpack display. `storage.itemFluidAccess` controls item-context fluid access.
Fluid containers are discovered through the shared API rather than a list of
specific third-party item IDs.

Energy access requires an installed battery. It stores energy supplied by a
compatible source; it does not generate energy. Its item slots support charging
and discharging compatible energy items.

## Placed connections

All six faces use sided lookups. A machine should query the backpack face
touching that machine. A backpack pushing to a neighboring receiver queries
the receiver's opposite face. Unsided access uses a null direction.

`storage.disableConnections` disables placed external connections.
`storage.blockedConnections` blocks configured neighboring block IDs or tags.
No transfer loads a neighboring chunk. Cached adapters recheck their owner,
installed resources and connection policy, so removing or replacing a backpack
does not leave a usable handle into its former contents.

Client energy lookups expose connection capabilities for cable rendering, but
not private stored quantities. Their amount/capacity are zero; insertion and
extraction return zero. Query the server for actual amounts and mutations.

Placed batteries push to compatible adjacent receivers, following Team Reborn
Energy's source-push convention. **Power nearby machines** defaults to On in
the battery panel. Switch it Off to make that battery an input-only external
port. Stored power and the charging slots remain available.

The output budget is shared across the six faces for each installed battery
per server tick. Enabled Inception resource traversal visits nested batteries
once. To move power between two batteries, set the source conduit to **Pull out** and the other to **Put in**. Make the receiving battery input-only so power flows one way.
Carried and worn backpacks do not automatically drain into nearby machines.

Tank and battery capacity/rates follow the row count, stack multiplier and
server configuration. The [native conduits and steam engine](AUTOMATION.md)
use these public APIs too. Their own routing and throughput limits are configured
under `automation`; external pipes and machines retain their own rules.

## Conduit filters and ingredient browsers

Each plate has nine example slots for items and another nine for liquids. **Off** (`OFF`) is the default. **Only these** (`ALLOW`) passes the listed types and stops everything when empty. **Skip these** (`BLOCK`) rejects the listed types and allows everything when empty. Both ends must permit a transfer. Conduits match registry IDs and keep the transferred stack or liquid's components. Power has no type filter.

The built-in picker searches registered types by name, ID, `@namespace`,
`#tooltip`, quoted phrase and `-exclusion`. It also lists fluids without
buckets. Click a blue square to search. Right-click or press Delete to clear it.
See [the player guide](AUTOMATION.md#item-and-fluid-filters) for examples.

The optional **JEI 32.5.0.18** adapter for Fabric and NeoForge uses `IGuiContainerHandler` and `IGhostIngredientHandler`. It reserves space around the mod's panels. Conduit targets call `ConduitScreen.acceptItem` or `acceptFluid`, using the same validation as the built-in picker. The server checks the open menu, face, installed type, slot and registered identity.

In the backpack, drag an item to an item filter or a liquid to an Advanced Pump example. A water bucket can select water without emptying the bucket. For a direct liquid example, the selected variant retains its liquid details. An ambiguous container with several fluids cannot select a single liquid. The Advanced Pump also accepts a registered liquid without a bucket through its own picker. The built-in browser and pickers are available on all four loaders.

See [optional JEI checks](BUILDING.md#optional-jei-development-and-tests) and [verification](VERIFICATION.md) for the difference between starting JEI alongside the mod and exercising drag and drop.

## Carried and equipped backpacks

The following example uses the Fabric API on Fabric or Quilt. For the native loaders use the item capabilities above.

For a held, inventory or cursor item, construct the appropriate Fabric
`ContainerItemContext` and query `context.find(ItemStorage.ITEM)`,
`context.find(FluidStorage.ITEM)` or `context.find(EnergyStorage.ITEM)`.
Use the actual mutable context. Fabric's constant context can report accepted
virtual exchanges while leaving its fixed item unchanged; it is a probe, not
a persistent transfer endpoint. A context that prohibits replacement rejects
the backpack mutation and preserves its resources.

The native equipment slot has an explicit server-side bridge:

```java
ContainerItemContext context = ResourceRuntime.equippedContext(serverPlayer);
Storage<ItemVariant> items = context.find(ItemStorage.ITEM);
Storage<FluidVariant> fluids = context.find(FluidStorage.ITEM);
EnergyStorage energy = context.find(EnergyStorage.ITEM);
```

`ResourceRuntime` is in
`com.kadamitas.fabricatedbackpacks.resource`. The context addresses that
player's current equipped backpack, while its physical equipment slot remains
non-extractable. Resource changes use the same inventory as an open backpack
menu and synchronize committed changes. A handle to removed/replaced equipment,
a dead player or a spectator becomes inert. The caller is responsible for
checking player authorization and range before selecting a context.

This is an explicit integration point, not a global player-fluid or player-energy
lookup. It does not implement Accessories or Trinkets' equipment APIs.

## Transactions and scope

On Fabric and Quilt, use Fabric transactions for transfers. On NeoForge use native transactions. On Forge check the simulation and execution constraints above. A successful simulated insert/extract
does not persist unless the enclosing transaction commits. When moving between
two storages, perform both operations in the same transaction; failed capacity
or item replacement must leave both sides unchanged. Components and resource
totals must survive an aborted nested transaction as well as a top-level abort.

The regression suite exercises shared API contracts, including rejected
transfers, rollback, side rules, stale handles and resource conservation.
Passing those tests is not a claim that every mod's cable, custom machine,
container, protection system or network topology has been tested. An external
mod should be listed as verified only with its exact version and an executed
integration scenario.
