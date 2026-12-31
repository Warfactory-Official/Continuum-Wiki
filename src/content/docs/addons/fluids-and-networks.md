---
title: Fluids and networks
description: "Registering fluids for HBM's tanks and ducts, their properties, traits and textures, and the interfaces a machine implements to join HBM's fluid and power networks."
sidebar:
  order: 7
---

The vanilla fluid registry is the identity of every fluid. Water, lava and empty are `minecraft:water`,
`minecraft:lava` and `minecraft:empty`; HBM's fluids are `hbm:<name>`; yours are `<ns>:<name>`. Saves name fluids by id,
never by number.

**Any registered fluid works in HBM's tanks and ducts.** A fluid from another mod becomes a "foreign" `FluidType`
(`FluidType.isForeign()`). Register through HBM when you want HBM's properties, traits, icons and tank skins.

## Registering

```java
// com.hbm.inventory.fluid.Fluids
public static synchronized FluidType register(String namespace, String name, int color)
public static synchronized void declareVanilla(String namespace, List<FluidType> fluids)
public static synchronized void orderAfter(FluidType fluid, FluidType anchor)
public static synchronized void registerAlias(Supplier<? extends Fluid> resource, Supplier<FluidType> kind)
```

`register` creates `<namespace>:<lower-case name>`, after HBM's own fluids. Call it at mod construction. A second
registration of the same id throws. `declareVanilla` makes your fluids vanilla `Fluid`s too (Golem Core `TokenFluids`).
Without it, recipe JSON naming `<ns>:<name>` and other mods' fluid APIs cannot see them.

`orderAfter` places a fluid after another in the fluid selectors. `registerAlias` makes HBM's networks treat a placeable
world fluid (Golem Core `WorldFluids`) as one of its fluids, as NTM: Space does for its mercury sea.

```java title="com/ntmspace/fluid/SpaceFluids.java (shortened)"
public final class SpaceFluids {

    public static final FluidType NITROGEN = Fluids.register(NtmSpace.MOD_ID, "NITROGEN", 0xB3C6D2);
    public static final FluidType HCL = Fluids.register(NtmSpace.MOD_ID, "HCL", 0x00D452);

    private static boolean initialised;

    /** Mod construction: the trait format, the files, the vanilla fluids. */
    public static synchronized void init() {
        if (initialised) return;
        initialised = true;
        SpaceFluidTraits.register();
        List<FluidType> all = List.of(NITROGEN, HCL /* ... */);
        FluidProperties.applyBundled(SpaceFluids.class, all);
        FluidProperties.applyBundledPatches(SpaceFluids.class, NtmSpace.MOD_ID);
        Fluids.declareVanilla(NtmSpace.MOD_ID, all);
    }
}
```

Order matters: register your trait types before the first property file is read, then apply the bundled files, then
declare the fluids as vanilla fluids.

## Properties

A fluid's colour, tint, temperature, phases, flags, traits and hazard diamond come from
`data/<ns>/fluid_property/<name>.json`, in the same schema as HBM's files. Datapacks may replace them. `"shares"` names
fluid tags whose fluids count as this one.

```java
// com.hbm.inventory.fluid.FluidProperties
public static void applyBundled(Class<?> owner, Iterable<FluidType> fluids)
public static synchronized void applyBundledPatches(Class<?> owner, String namespace)
```

- `applyBundled` reads each fluid's file from your own jar (`owner` is any class of your mod) when you create the
  fluids, so menus, tooltips and registration see the values before any world. A fluid without a file keeps its code
  defaults. Every datapack load applies the files again.
- `applyBundledPatches` reads your patches of other mods' fluids,
  `data/<ns>/fluid_property_patch/<fluid ns>/<fluid path>.json`, from your jar.

### Changing another mod's fluid

Never ship a file at `data/hbm/fluid_property/<name>.json`: which mod's pack wins a path is not reliable across loaders.
Ship a patch under your own namespace:

```json title="data/ntmspace/fluid_property_patch/hbm/kerosene.json"
{
  "add": {
    "traits": {"ntmspace:rocket": {"isp": 308, "thrust": 981000}}
  }
}
```

A patch may also hold `"remove": [names]` (traits, flags or phases) and the overrides `"color"`, `"tint"`,
`"temperature"`, `"hazard"` and `"shares"`. After every load each patched fluid starts again from its own file, then takes every
patch in patching-namespace order: removals, additions, then overrides. Two mods patching one fluid apply in namespace
order (`ntmprobe` before `ntmspace`), so a trait both add is the later namespace's. A patch naming an unregistered fluid
is ignored.

## New trait types

```java
// com.hbm.inventory.fluid.FluidProperties
public static void registerTrait(String name, Class<?> type, Function<JsonObject, Object> reader,
                                 Function<Object, JsonObject> writer)
public static synchronized void registerFlag(String name, Object trait)
```

`registerTrait` adds a parameterised trait, `"traits": {"<name>": {...}}`, to the file format. `registerFlag` adds a
parameterless one (a singleton instance) to `"flags"`. Name them `<ns>:<name>` and call at mod construction, before any
property file is read. A name registered twice throws.

```java title="com/ntmspace/fluid/trait/SpaceFluidTraits.java (shortened)"
public static synchronized void register() {
    FluidProperties.registerTrait(FT_Rocket.NAME, FT_Rocket.class, FT_Rocket::read, FT_Rocket::write);
    FluidProperties.registerTrait(FT_Terraformer.NAME, FT_Terraformer.class, FT_Terraformer::read, FT_Terraformer::write);
    FluidProperties.registerFlag("ntmspace:uk", ULTRAKILL);
    FluidProperties.registerFlag("ntmspace:explosive", EXPLOSIVE);
}
```

Read a trait in code with `fluid.hasTrait(FT_Rocket.class)`.

## Textures

- **Droplet icons**: ship a greyscale droplet as `assets/<ns>/textures/items/fluid_icon.png` (a copy of HBM's, or your
  own) and call `com.hbm.client.FluidSprites.install(ns)` from your client set-up, after registering your fluids and
  before the first resource load. It generates one tinted sprite per fluid, `<ns>:items/fluid_icon_<key>`.
- **Fluid tank skins**: `assets/<ns>/textures/models/tank/tank_<key>.png`. A fluid without one shows `tank_none`.

Container colours (canisters, gas tanks) are the data map `hbm:fluid_containers` on the fluid registry; add yours with
a patch (see [Data maps](../java-data-maps/)).

## Connecting to HBM's networks

A block entity joins HBM's fluid ducts and power cables by implementing the network interfaces and declaring its ports.
The interfaces are in `com.hbm.api.fluidmk2` and `com.hbm.api.energymk2`.

### Fluid interfaces

| Interface | Methods |
|---|---|
| `IFluidConnectorMK2` | `canConnect(FluidType type, ForgeDirection dir)`; default: any side but `UNKNOWN` |
| `IFluidUserMK2` | extends the connector; `FluidTankNTM[] getAllTanks()` |
| `IFluidReceiverMK2` | `long transferFluid(FluidType type, int pressure, long amount)` (returns the remainder), `long getDemand(FluidType type, int pressure)`; defaults for `getReceiverSpeed`, `getReceivingPressureRange`, `getFluidPriority` |
| `IFluidProviderMK2` | `void useUpFluid(FluidType type, int pressure, long amount)`, `long getFluidAvailable(FluidType type, int pressure)`; defaults for `getProviderSpeed`, `getProvidingPressureRange` |
| `IFluidStandardReceiverMK2` | implements the receiver from `FluidTankNTM[] getReceivingTanks()` |
| `IFluidStandardSenderMK2` | implements the provider from `FluidTankNTM[] getSendingTanks()` |
| `IFluidStandardTransceiverMK2` | both of the above |
| `IFluidConnectorBlockMK2` | for a block (a multiblock cell with no block entity): `canConnect(FluidType type, BlockGetter world, int x, int y, int z, ForgeDirection dir)` |
| `IFluidDirectionalMK2` | a role per face: `providesOn(side)`, `receivesOn(side)` |
| `IFluidMultiUserMK2` | several fluid users: `fluidUserAt(BlockPos pos, Direction face)` |

Pressure ranges from 0 to `IFluidUserMK2.HIGHEST_VALID_PRESSURE` (5).

A network serves each pressure on its own: a provider whose tank is at 2 PU feeds only receivers at 2 PU, as in 1.7. An
addon machine that should also feed lower pressures (a 2 PU tank filling a 0 PU barrel) overrides
`providesToLowerPressure(type)` on `IFluidProviderMK2` to return `true`. With `IFluidStandardSenderMK2` that is the only
override needed: its tanks are then offered at their own pressure and every lower one, and drawing at a lower pressure
drains them. The network serves receivers at the provider's own pressure first, then what is left steps down, and
re-reads the provider before each pressure so no fluid is delivered twice. A provider that writes its own
`getFluidAvailable(type, pressure)` must offer its stock at every pressure up to its own for this to work. HBM's own
machines never step down.

### Power interfaces

| Interface | Methods |
|---|---|
| `IEnergyConnectorMK2` | `canConnect(ForgeDirection dir)`; default: any side but `UNKNOWN` |
| `IEnergyHandlerMK2` | `long getPower()`, `void setPower(long power)`, `long getMaxPower()`; defaults for `usePower`, `transferPower`, `getProviderSpeed`, `getReceiverSpeed`, `getPriority`, `allowDirectProvision` |
| `IEnergyReceiverMK2` | a handler that takes power; `getReceiverSpeed()` defaults to `getMaxPower()` |
| `IEnergyProviderMK2` | a handler that sends power; `getProviderSpeed()` defaults to `getMaxPower()` |
| `IEnergyConnectorBlock` | for a block: `canConnect(BlockGetter world, BlockPos pos, ForgeDirection dir)` (visual connection only); `isPort(connections, cell, dir)` helpers |

Priority is `IEnergyHandlerMK2.ConnectionPriority`: `LOWEST`, `LOW`, `NORMAL`, `HIGH`, `HIGHEST`.

### Ports

A machine's connection points are its ports. HBM's `com.hbm.tileentity.TileEntityLoadedBase` (the root of HBM's block
entities, and of `TileEntityMachineBase`) holds them. Connections are made when the machine is placed or a port's fluid
type changes; there are no per-tick subscriptions.

```java title="com/ntmspace/tileentity/atmosphere/TileEntityAirScrubber.java (shortened)"
public class TileEntityAirScrubber extends TileEntityMachineBase implements IFluidStandardSenderMK2, IEnergyReceiverMK2 {

    public final FluidTankNTM tank = new FluidTankNTM(Fluids.CARBONDIOXIDE, 16_000);
    private long power;
    private PortDef[] cachedPorts;

    public static void serverTick(Level level, BlockPos pos, BlockState state, TileEntityAirScrubber te) {
        te.setupAllPorts(te.getPorts());
        te.updatePortPIFIFO();
        // ... the machine's work
    }

    /** Power in and CO2 out on all six sides. */
    public PortDef[] getPorts() {
        if (cachedPorts == null) cachedPorts = TilePortShapes.around(worldPosition.getX(), worldPosition.getY(), worldPosition.getZ());
        return cachedPorts;
    }

    @Override public FluidTankNTM[] getAllTanks() { return new FluidTankNTM[] {tank}; }
    @Override public FluidTankNTM[] getSendingTanks() { return new FluidTankNTM[] {tank}; }
    @Override public long getPower() { return power; }
    @Override public void setPower(long power) { this.power = power; }
    @Override public long getMaxPower() { return 10_000; }
}
```

| `TileEntityLoadedBase` method | Does |
|---|---|
| `setupAllPorts(PortDef[] ports)` | power ports, plus fluid in and out ports where the tile is a standard receiver or sender; does nothing once set up |
| `setupPowerPorts(ports)` / `setupFluidPorts(ports)` | one kind only |
| `updatePortFIFO()` | updates ports, then receives into the receiving tanks and provides from the sending tanks |
| `updatePortPIFIFO()` | the same, plus power in |
| `updatePortPOFIFO()` | the same, plus power out |
| `destroyAllPorts()` | disables and drops every port (a machine that stops being a machine) |

`TilePort.PortDef` describes ports: `PortDef.make(x, y, z, dirs...)`, `atPos(...)`, `withCon(DirPos...)`, and
`PortDef.combine(...)`. `TilePortShapes` has HBM's common shapes, such as `around(x, y, z)` (all six sides),
`horizontal(x, y, z)` and `fromConnections(DirPos...)`.

### Other mods

HBM's ducts fill and draw from other mods' tanks themselves (`com.hbm.capability.ForeignFluidReceiver`), at pressure 0. A
handler that both takes and gives acts like an HBM tank in buffer mode: it feeds machines that need more than the network
supplies, and otherwise evens out with the buffer tanks on it. One that only takes is filled, one that only gives is
drawn from. Cables likewise serve other mods' energy machines.

For other mods' cables to reach your machine's power, its block implements `com.hbm.capability.ICapabilityBlock` and
returns `MachineCaps.of(MY_BE).powerIn().fe()` (or `.powerOut()`) from `caps()`.

The other direction, other mods' pipes, storage networks and autocrafters reaching **your** blocks, goes through Golem
Core's exposure facades. HBM registers them only for blocks in the `hbm` namespace, so an addon makes the same calls for
its own blocks. Call each once from `declare()`; the block predicate is evaluated when the loader asks, so it may name
blocks your registration has not filled yet.

| Call | Exposes |
|---|---|
| `FluidExposure.exposeBlocks(ports, blocks)` (`dev.golem.core.fluid`) | a block's tanks on each loader's fluid capability (NeoForge `Capabilities`, Forge `ForgeCapabilities`, Fabric `FluidStorage`) |
| `FluidExposure.exposeItems(contract, items)` | fluid container items (HBM already exposes any `IFillableItem`) |
| `ItemExposure.exposeAutomation(blocks, contentsAt)` (`dev.golem.core.world`) | a block's container on a face, by a hopper's rules: pipes and storage networks such as Refined Storage |
| `ItemExposure.exposeContents(blocks, contentsAt)` | a side-less, read-only view for viewers such as hologram mods |
| `CraftingMachines.exposeBlocks(ports, blocks)` (`dev.golem.core.autocraft`) | a machine AE2 pattern providers push whole jobs into (`CraftingMachine`: `acceptsPlans()`, `push(CraftingPlan)`, `icon()`) |
| `ItemStores.exposeBlocks(ports, blocks)` (`dev.golem.core.storage`) | a block an AE2 storage bus reads as storage (`ItemStore`: `insert`, `extract`, `list`, `name`) |

HBM's own answers are public and work for any block on HBM's interfaces, so an addon can reuse them:

```java
ForeignFluids.registerMachines(MyAddon.MOD_ID);   // as a duct sees them, pressure 0
ForeignItems.registerContents(MyAddon.MOD_ID);    // the side-less read-only view
ItemExposure.exposeAutomation(block -> MyAddon.MOD_ID.equals(BuiltInRegistries.BLOCK.getKey(block).getNamespace()),
        ForeignItems::hopperContainerAt);
```

`ForeignFluids.PORTS` offers a face only where one of the machine's ports reaches it, with the same roles as for a duct.
For a recipe-module machine, `com.hbm.handler.ae2.NTMCraftingMachine(blockEntity, module, blueprintSlot)` is HBM's
`CraftingMachine`. AE2 exists on the NeoForge nodes and both 1.20.1 nodes (`CraftingMachines.available()`); on 1.20.1
Forge the fluid, item and AE2 facades reach only blocks with a block entity. Fabric's transfer API already reads `Container`
block entities without any call.

### Block-info overlays, computers and storage cells

- **HBM's look-at readout.** The text box beside the crosshair that HBM machines show comes from
  `com.hbm.interfaces.ILookOverlay` on the block. `getLookOverlay(level, pos, player)` returns
  `new ILookOverlay.Data(title, titleColor, backgroundColor, lines)` (colours RGB, lines may hold `ChatFormatting` codes),
  or `null` for no box. It runs on the client while the player looks at the block, so read only what the block
  entity already syncs (`serialize`/`deserialize`). For a block you do not own, register a provider on the client with
  `ILookOverlay.PROVIDERS.register((level, pos, player) -> ...)`; the first non-null answer wins.

  ```java title="com/ntmspace/block/atmosphere/AtmoTower.java (shortened)"
  @Override
  public ILookOverlay.Data getLookOverlay(Level level, BlockPos pos, Player player) {
      if (!(MultiblockSurface.coreEntity(level, pos) instanceof TileEntityAtmoTower tower)) return null;
      List<String> text = new ArrayList<>();
      text.add(ChatFormatting.GREEN + "Power: " + BobMathUtil.getShortNumber(tower.power) + "HE");
      return new ILookOverlay.Data(getName().getString(), 0xffff00, 0x404000, text);
  }
  ```

- **Jade.** Golem Core's `dev.golem.core.info.BlockInfo` declares overlay lines without naming Jade:
  `BlockInfo.gauges(Class<T> type, (be, out) -> out.accept(Gauge.of(label, value, max, unit, fromColor, toColor)))`,
  `BlockInfo.tanks(type, (be, out) -> out.accept(new Tank(fluid, mB, capacity)))` and `BlockInfo.redirect((level, pos) ->
  corePos)` (a multiblock part shows its core). Call from `declare()`. HBM declares power for every
  `IEnergyHandlerMK2` and tanks for every `IFluidUserMK2`, so a machine on HBM's interfaces gets them with no call.
- **CC: Tweaked and OpenComputers.** Register a block entity's methods with `ComputerComponents.register` (see
  [Registries](../registries/#other-extension-points)). The same registration is a CC: Tweaked peripheral on every node
  and an OpenComputers: Rebooted component on 1.21.1 NeoForge, and does nothing without either mod. On a multiblock,
  computers reach it at the core and at the cells that take power or fluid. To decide the positions and sides yourself,
  `dev.golem.core.computer.Computers.expose(ports, blocks)` takes a `ComputerPorts` that returns a `ComputerComponent`
  per position and side.
- **AE2 cells.** `dev.golem.core.storage.CellContents.items(cell)` lists what an AE2 storage or portable cell holds
  (`Stored(type, count)`), empty without AE2 (HBM uses it to make cells radioactive).

## Your own network type

HBM's conductor networks (power, fluid, pneumatic tubes) share one graph engine, `com.hbm.uninos.graph.LevelNodeGraph`.
It is saved with the level and stores a straight run of conductors as one segment, so a network type does not subclass
it: it plugs in through `IGraphProvider<D>`, and its per-tick distribution is a class of its own.

`com.hbm.uninos.PneumaticGraph` with `PneumaticGraphProvider` is the smallest example to copy:

1. A record `D` for what one conductor carries, with a `Codec<D>` (an empty singleton is fine).
2. An `IGraphProvider<D>`: `createData(state)`, `dataCompatible(a, b)` (whether two blocks join) and `dataCodec()`;
   optionally `rateOf`/`hasTieredRates` for throughput caps and `onNetsMerged` for per-net state.
3. Get the graph with `LevelNodeGraph.getOrCreate(level, MyProvider.INSTANCE, "mymod:thing_graph")`. The id is the
   graph's saved-data id, so use your own namespace (a bare name is saved under `hbm`). This also hooks it into HBM's
   chunk load and unload handling.
4. Blocks call `graph.addNode(pos.asLong(), data, 0x3F)` (the six open faces) when placed or loaded, and in
   `setRemoved` call `removeNode` only if `LevelNodeGraph.blockWentWithIt(this)`, or a chunk unload splits the net.
   A receiving block marks itself with `setSelfEndpoint(pos.asLong(), true)`.
5. Your own server tick listener does the distribution: call `graph.applyCompiledSwaps()`, then loop over
   `graph.networks()`.

A network that does nothing per tick and only answers "what am I connected to?" needs none of this: a cached flood
fill does it, as `com.hbm.uninos.networkproviders.RebarNetwork` shows.
