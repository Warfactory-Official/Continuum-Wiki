---
title: Hooks
description: "The Hook model that every HBM and Golem Core callback uses, the Environment hooks HBM consults, HbmEvents, and the Golem Core hooks for vanilla behaviour."
sidebar:
  order: 8
---

Every callback HBM and Golem Core offer is a `dev.golem.core.hook.Hook<T>`: one listener type `T`, any number of
listeners, called in a defined order. Use a hook for a small change in behaviour; use
[substitution](../substitution/) to rewrite a block.

## Where listeners go

Shared code never subscribes to a loader's event bus: there is no `@SubscribeEvent` or `NeoForge.EVENT_BUS` in the one
source tree. You register on a hook instead, from `declare()` (or your client set-up for client hooks), and it fires on
every loader and version:

```java
@Override
public void declare() {
    BlockBreaks.onBreak((player, level, pos, state) -> MyAddon.LOG.info("{} broke {}", player.getName().getString(), state));
    Lifecycle.onServerStarted(server -> MyAddon.LOG.info("server up"));
    HbmEvents.MACHINE_RECIPE_COMPLETED.register(event -> { /* ... */ });
}
```

Look for the event in HBM's hooks and in [Golem Core's hooks](#golem-core-hooks) below first; a player logging in,
for example, is `Lifecycle.onPlayerJoin((player, firstTime) -> ...)`. For one that has no hook, listen on each loader
behind a [Stonecutter guard](../project-setup/#stonecutter-guards), as NTM: Space does for logging out:

```java title="com/ntmspace/client/CelestialTimeClient.java (shortened)"
//? if fabric {
/*ClientPlayConnectionEvents.DISCONNECT.register((connection, client) -> CelestialTimeSync.applyClient(1));
*///?} elif neoforge {
NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> CelestialTimeSync.applyClient(1));
//?} elif forge {
/*MinecraftForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> CelestialTimeSync.applyClient(1));
*///?}
```

A mod-bus event (registration, set-up) goes in your `platform/neoforge` or `platform/forge` class instead, on the bus the
`@Mod` constructor receives, as [Testing](../testing/#registering-per-loader) does for GameTests. If you need the same
guard in two places, the hook is missing: ask for it in Golem Core rather than repeating the guard.

## The Hook model

```java
public final class Hook<T> implements Iterable<T> {
    public static final String DEFAULT_PHASE = "default";

    public static <T> Hook<T> of(Function<List<T>, T> combiner);
    public static <T> Hook<T> withPhases(Function<List<T>, T> combiner, String... phases);
    public static <T> Hook<T> notifying();

    public void register(T listener);                              // default phase
    public synchronized void register(String phase, T listener);
    public synchronized void addPhaseOrdering(String first, String second);
    public T invoker();
    public List<T> listeners();
    public boolean isEmpty();
}
```

- **Order.** Listeners run phase by phase, and within a phase in registration order. A new phase you register into
  runs after the existing phases until you order it. `addPhaseOrdering(first, second)` makes every listener of `first`
  run before every listener of `second`. Phases are namespaced strings (`"ntmspace:atmosphere"`); a cycle is rejected.
- **Combining.** The hook's combiner decides what several answers mean: first non-`PASS` wins, first veto wins, or all
  are notified. A `notifying()` hook has no invoker; its owner loops over the listeners.
- **Between mods.** Registration order between two mods is defined only for listeners registered in `declare()`
  (dependencies first, on every loader). Fabric runs `client` entrypoints in no defined order, so a client listener that
  must follow another mod's goes in a phase ordered after the default one.

`Verdict` is the answer of "may this happen?" hooks:

```java
public enum Verdict {
    ALLOW, DENY, PASS;
    public static <T> Verdict first(List<T> listeners, Function<T, Verdict> ask);   // first non-PASS, or PASS
    public boolean orElse(boolean fallback);                                         // PASS -> fallback
}
```

Running before another mod's listeners:

```java title="ntmprobe: ProbeHooks.java (shortened)"
public static final String FIRST = "ntmprobe:first";

hook.addPhaseOrdering(FIRST, Hook.DEFAULT_PHASE);
hook.register(FIRST, listener);
```

Declaring your own hook:

```java
public static final Hook<CanBurn> CAN_BURN = Hook.of(listeners -> (level, pos) -> {
    for (CanBurn listener : listeners) if (!listener.canBurn(level, pos)) return false;
    return true;
});

if (!CAN_BURN.invoker().canBurn(level, pos)) return;
```

## Environment

`com.hbm.api.environment.Environment` is what HBM's machines, blocks, items and entities ask about their surroundings.
Every default is the 1.7 rule, so plain HBM behaves as 1.7 on Earth. NTM: Space answers for its planets, orbits and
sealed rooms.

```java title="com/ntmspace/atmosphere/AtmosphereHooks.java (shortened)"
Environment.BREATHING.register((level, pos, amount) -> breatheAir(level, pos, amount) ? Verdict.ALLOW : Verdict.DENY);
Environment.PRESSURE.register(AtmosphereHandler::pressure);
Environment.GRAVITY.register(AtmosphereHooks::gravity);
Environment.SURFACE.register(level -> CelestialBodies.of(level) != null ? Verdict.ALLOW : Verdict.PASS);
```

| Hook | Listener | Combining | Default | Query |
|---|---|---|---|---|
| `BREATHING` | `Verdict breathe(Level level, BlockPos pos, int amount)` | first non-`PASS` | a fire breathes | `breatheAir(level, pos, amount)`; `breatheAir(level, pos, amount, unanswered)` |
| `PRESSURE` | `double pressure(Level level, BlockPos pos)` (NaN passes) | first non-NaN | `EARTH_PRESSURE` = 1.0 atm | `pressure(level, pos)`; `isVacuum(level, pos)` (in orbit, or below `VACUUM_PRESSURE` = 0.01) |
| `SURFACE` | `Verdict surface(Level level)` | first non-`PASS` | only the overworld | `isSurface(level)` |
| `ORBIT` | `Verdict orbit(Level level)` | first non-`PASS` | not in orbit | `inOrbit(level)` |
| `SUNLIGHT` | `double sunlight(Level level, BlockPos pos)` (NaN passes) | first non-NaN | 1.0 | `sunlight(level, pos)` |
| `GROUNDWATER` | `@Nullable FluidType groundwater(Level level, BlockPos pos)` (null passes) | first non-null | `Fluids.WATER`; `Fluids.NONE` in orbit | `groundwater(level, pos)`; `declaredGroundwater(level, pos)` |
| `GRAVITY` | `double gravity(Entity entity)`, a multiple of Earth's (NaN passes) | first non-NaN | 1.0 | `gravity(entity)` |
| `GAS_RELEASE` | `void release(Level level, BlockPos pos, FluidType type, double mB)` | notifying | none | `releaseGas(level, pos, type, mB)` (gases only, server only) |
| `COMPRESSION` | `Verdict compress(Level level, BlockPos pos, int amount)` | first non-`PASS` | always air to compress | `compressAir(level, pos, amount)` |
| `GROWTH` | `Verdict grow(Level level, BlockPos pos)` | first non-`PASS` | the grass grows | `canGrow(level, pos)` |
| `LIVING_TICK` | `Consumer<LivingEntity>` | notifying | none | `livingTick(entity)`, once per living tick, server side, before HBM's item hazards and radiation effects |
| `LIVING_TICK_START` | `Consumer<LivingEntity>` | notifying | none | `livingTickStart(entity)`, at the start of every living tick, both sides |
| `AMBIENT_RADIATION` | `double floor(Level level, BlockPos pos, LivingEntity entity)` | highest answer | 0 | `ambientRadiationFloor(level, pos, entity)` |
| `IMPACT` | `void impact(ServerLevel level, BlockPos pos)` | notifying | none | `impact(level, pos)`, when Tom hits |
| `LIGHT_ON` | `void lightOn(ServerLevel level, BlockPos pos, BlockState state)` | notifying | none | `lightOn(level, pos, state)`, when a spotlight is lit |
| `NUCLEAR_BLAST` | `void blast(ServerLevel level, double x, double z, float radius)` | notifying | none | `nuclearBlast(level, x, z, radius)`: an MK5 blast's first tick, every mini nuke |
| `SATELLITES` | `@Nullable ServerLevel satellites(ServerLevel level, @Nullable BlockPos pos, ItemStack launched)` (null passes); optional `levels(level, pos)` | first non-null | the level itself | `satelliteLevel(level, pos, launched)`, `satelliteLevels(level, pos)` |
| `TERRAIN_FOG_RANGE` | `Predicate<Level>` | any `true` | none | an addon's terrain fog range wins over HBM's soot fog |
| `EMPTY_OILBURNER_COOLING` | `BooleanSupplier` | any `true` | the heater keeps its heat | `coolEmptyOilburner()`: an empty oil burner cools |
| `EVAPORATION` | `boolean evaporates(Level level, BlockPos pos, boolean vacuumProof)` | any `true` | none | `evaporates(level, pos, vacuumProof)` (condensers) |
| `DELIVERY_REFUSAL` | `@Nullable Component refuse(ServerLevel level)` (null passes) | first non-null | every level accepts | `deliveryRefusal(level)`, before a Bobmazon delivery |
| `CHEMICAL_IMPACT` | `void impact(ServerLevel level, BlockPos pos, FluidType type)` | notifying | none | `chemicalImpact(level, pos, type)`, when a chemical projectile hits a block |

Other constants: `EARTH_GRAVITY` = 1.6 (blocks per tick per second). An addon keeps its own per-entity state (oxygen,
corrosion) in a Golem Core `EntityData` attachment of its own, never in HBM's living props.

`com.hbm.api.environment.SkyOwnership.OWNERS` (`boolean ownsSky(Level level)`, any `true` wins) tells HBM that your mod
draws a dimension's sky, so HBM's own sky layers stay off it. Query: `SkyOwnership.claimed(level)`.

## HbmEvents

`com.hbm.api.event.HbmEvents` holds observe-only moments. Each is a notifying `Hook<Consumer<Payload>>`; the payload is
a small immutable record, the same one KubeJS scripts see.

| Hook | Payload record | When |
|---|---|---|
| `EXPLOSION` | `Explosion(Level level, double x, double y, double z, float size, @Nullable Entity exploder, String kind)` | after an `ExplosionVNT` (incl. `ExplosionNT`) or `ExplosionLarge` blast; `kind` is `vnt` or `large` |
| `BOMB_DETONATED` | `BombDetonated(Level level, BlockPos pos, String block, @Nullable Entity detonator, String result, boolean success)` | a detonator or a deferred detonation triggered a bomb block |
| `MISSILE_LAUNCHED` | `MissileLaunched(Level level, BlockPos launcher, Entity missile, String missileType, int targetX, int targetZ, @Nullable Entity launchedBy)` | a launch pad or custom-missile launcher fired |
| `MISSILE_IMPACT` | `MissileImpact(Level level, Entity missile, String missileType, double x, double y, double z, BlockPos hitPos, int targetX, int targetZ, @Nullable LivingEntity thrower)` | a ballistic missile hit a block, before its warhead goes off |
| `MACHINE_RECIPE_COMPLETED` | `MachineRecipeCompleted(Level level, BlockPos pos, String machine, String table, String recipe)` | a recipe-module machine finished an operation |
| `ENTITY_IRRADIATED` | `EntityIrradiated(LivingEntity entity, String hazard, String contamination, double amount, double dose)` | a radiation dose got through `contaminate` (often every tick: keep it cheap) |

```java
HbmEvents.EXPLOSION.register(event -> LOG.info("{} blast of {} at {} {} {}", event.kind(), event.size(), event.x(), event.y(), event.z()));
```

## Other HBM hooks

Classes are under `com.hbm`.

| Hook | Listener | Does |
|---|---|---|
| `tileentity.machine.oil.TileEntityMachineFrackingTower.BLIGHT` | `Verdict blight(ServerLevel level, BlockPos tower, BlockPos deposit, DepositDataMaps.Deposit kind)` | first non-`PASS`; `DENY` replaces 1.7's oil spot around the tower |
| `util.ContaminationUtil.RAD_IMMUNE` | `Verdict apply(Entity entity)` | first non-`PASS`; `ALLOW` makes the entity radiation-immune, `DENY` vulnerable. Asked after the mutation effect (always immune) and before the `hbm:radiation_immune` tag and the `IRadiationImmune` interface |
| `handler.BobmazonOfferFactory.OFFERS` | `void addOffers(List<Offer> standard, List<Offer> special)` | notifying; append Bobmazon offers. Register at mod construction on both sides |

HBM registers no listener on any of the hooks below; each exists for an addon (NTM: Space's use in brackets).

| Hook | Listener | Does |
|---|---|---|
| `handler.ArmorUtil.HAZMAT` | `Predicate<LivingEntity>` | any `true` counts the entity as wearing hazmat, asked after 1.7's suits (an effect). An effect uses `ArmorUtil.registerHazmatEffect(id, effect)` |
| `hazard.type.HazardTypeRadiation.STACK_RADIATION` | `ToDoubleFunction<ItemStack>` | radiation a stack carries on top of its hazard entries, summed; added once per stack and shown on the tooltip line (neutron activation) |
| `hazard.transformer.HazardTransformerRadiationNBT.COMPONENT_RADIATION` | `ToDoubleFunction<ItemStack>` | summed: per-item radiation added to a stack's component radiation (neutron activation) |
| `api.data.DepositDataMaps.RESERVES` | `@Nullable Reserve reserve(BlockState state, Deposit metadata)` | first non-null: a deposit's finite reserve (fluid ores) |
| `handler.ArmorModEvents.KILLED_BY_PLAYER` | `BiConsumer<LivingEntity, Player>` | a player killed a living thing |
| `handler.BobmazonSignHandler.OBTAINED` | `BiConsumer<Player, BlockPos>` | a player unlocked the hidden Bobmazon catalogue from a sign |
| `handler.ImpactSky.OWNERS` | `int ownedParts(Level level)` | bits of Tom's impact sky your mod draws itself, combined with OR |
| `handler.PlayerShield.AFTER_ABSORB` | `float absorb(Player player, float amount)` | chained: the damage left after HBM's shield |
| `handler.SpecialPlayers.TICK_START` / `TICK_END` | `Consumer<Player>` | start and end of every player tick, both sides |
| `items.armor.ArmorDNT.SILENT_ATTACK` | `Predicate<DamageSource>` | any `true`: the DNS suit cancels that damage without its sound |
| `items.food.ItemLemon.EMETIC_USED` | `Consumer<Player>` | after ipecac or PTSD medication is eaten, server side |
| `items.weapon.ItemCustomMissile.DESCRIBE` / `ItemCustomMissilePart.DESCRIBE` | `boolean describe(..., Consumer<Component> output)` | first `true` replaces the tooltip (rocket stages) |
| `tileentity.machine.storage.TileEntityBarrel.PRESSURE_BLAST` | `PressureBlast` (`accepts`, `explode`) | the first that accepts replaces a ruptured barrel's explosion |
| `world.gen.nbt.MultiblockAssemblyProcessor.TRANSFORMS` | `List<StructureBlockInfo> apply(List<StructureBlockInfo> source)` | chained: rewrites a structure's blocks before its multiblocks assemble |
| `util.ContaminationUtil.GEIGER_LINES` | `void lines(Player player, Consumer<Component> out)` | extra geiger counter lines after the player's contamination |
| `tileentity.machine.TileEntityStorageDrum.SLOT_TICK` | `void tick(TileEntityStorageDrum drum, int slot, ItemStack stack)` | each stored stack every server tick, after its decay step |
| `tileentity.machine.BlockEntityDecon.DECONTAMINATED` | `void decontaminated(ServerLevel level, BlockPos pos, List<LivingEntity> entities)` | after each tick's clean-up with someone inside |
| `tileentity.machine.TileEntityReactorResearch.RADIATING` | `void radiating(Level level, BlockPos pos, TileEntityReactorResearch reactor, float rad)` | each radiating tick, with the chunk dose |
| `blocks.machine.DemonLamp.TileEntityDemonLamp.IRRADIATED` | `void irradiated(ServerLevel level, BlockPos lamp, LivingEntity entity, float dose)` | each living thing the lamp irradiated |
| `items.special.ItemBedrockOreBase.SOURCE` | `@Nullable OreField field(ResourceKey<Level> dimension, long seed, int x, int z)` | first non-null: the bedrock ore types and densities under a column (per-body ores) |
| `items.special.ItemEnergy.EMPTY` | `Function<String, Item>` | first non-null: what a drink without a can or bottle leaves, by drink id (a mug) |
| `items.special.ItemRag.USE` | `ItemStack product(Player player)` | first non-empty: what a used rag becomes |
| `items.machine.ItemReactorSensor.USE` | `@Nullable InteractionResult useOn(UseOnContext context)` | first non-null: the sensor used on a block other than a research reactor |
| `items.ModCustomMissileItems.PART_PROPERTIES` | `Item.Properties apply(String id, Item.Properties properties)` | chained: a custom missile part's item properties, before registration (stack size) |
| `tileentity.machine.TileEntityMachineMiningLaser.PICKUP` | `Verdict pickUp(TileEntityMachineMiningLaser laser, ItemEntity item, boolean nullifier)` | first non-`PASS`; `ALLOW` consumed the item, `DENY` skips 1.7's nullifier and ore-oil rules |
| `tileentity.machine.TileEntityMachineShredder.INTERCEPT` | `boolean intercept(TileEntityMachineShredder shredder, int slot, ItemStack stack)` | `true` stops this tick's shredding (a bobblehead blows it up) |
| `tileentity.machine.storage.TileEntityBarrel.ANTIMATTER_BLAST` | `boolean explode(Level level, BlockPos pos, FluidType type)` | first `true` replaces 1.7's strength-5 explosion of a barrel that cannot hold antimatter |
| `tileentity.machine.storage.TileEntityFileCabinet.TICK` | `Consumer<TileEntityFileCabinet>` | every server tick of every filing cabinet |
| `tileentity.TileEntityDoorGeneric.MOVED` | `void moved(ServerLevel level, BlockPos core, TileEntityDoorGeneric door)` | a door finished opening or closing, after its cells' state is final (sealed rooms) |
| `explosion.ExplosionNukeCustom.ANTIMATTER` | `boolean detonate(Level level, double x, double y, double z, float amat)` | first `true` replaces 1.7's balefire stage of a custom nuke |
| `entity.logic.EntityBalefire.TICK` | `void tick(EntityBalefire balefire, boolean finished)` | each server tick of a balefire blast, before 1.7's damage |
| `entity.logic.EntityPlaneBase.CRASH` | `void crashed(EntityPlaneBase plane, double x, double y, double z)` | a shot-down plane hit the ground, after 1.7's blast |
| `interfaces.ILookOverlay.PROVIDERS` | `@Nullable Data getLookOverlay(Level level, BlockPos pos, Player player)` | client; first non-null: the look-at readout for a block that is no `ILookOverlay` or answered `null` (the refueling station's tank) ([Block-info overlays](../fluids-and-networks/#block-info-overlays-computers-and-storage-cells)) |
| `entity.logic.EntityBomber.LOOP_SOUND` | `@Nullable SoundEvent sound(EntityBomber bomber)` | client; first non-null: a bomber's engine loop |
| `saveddata.satellites.XSatelliteRegistry.ORBITED` | `void orbited(ServerLevel level, ItemStack stack, int freq, Satellite sat)` | a satellite was created, before it is stored; copy item data into `Satellite.extra` |
| `tileentity.machine.TileEntityMachineSatLinker.CHIP_COPY` | `boolean copy(ItemStack source, ItemStack copy)` | every listener runs each tick both chip slots hold a chip, after the frequency is copied |
| `entity.logic.EntityNukeExplosionMK5.RAY` | `@Nullable IExplosionRay create(Level level, int x, int y, int z, int strength, int radius)` | first non-null: another mod's crater rays for a nuclear blast, in place of HBM's `ExplosionNukeRayBatched` |
| `particle.helper.ExplosionCreator.INTERCEPT` | `boolean draw(Level level, double x, double y, double z, Size size)` | first `true`: your mod drew the small, standard or large explosion effect itself and HBM sends none |
| `tileentity.machine.TileEntityMachineTeleporter.SENT` | `void sent(Entity entity, ServerLevel destination, Vec3 exit)` | each entity a teleporter sent |
| `handler.DroppedItemHooks` before-tick | `Consumer<ItemEntity>` | each dropped item before vanilla's physics, both sides (check `level.isClientSide()`); register with `DroppedItemHooks.onBeforeTick` |

**Neutron activation.** `util.ContaminationUtil.registerNeutronSystem(system)` installs the one neutron-activation
policy (NTM: Space's). It is not a hook: a second call throws.

**Particle effects.** `com.hbm.particle.helper.HbmEffectNT.register("<ns>:<name>")` adds an effect to HBM's particle
payload. The name must be namespaced; register it on both sides. On the server, `effect.send(level, x, y, z, data)`
(also with a range, or at a `BlockPos`), `effect.sendAround(level, x, y, z, data, centreX, centreY, centreZ, range)` and
`effect.sendTo(player, x, y, z, data)`; on the client,
`effect.setHandler((level, x, y, z, data) -> ...)` (`EffectHandler.summonParticle`).

## Behaviour switches

Some behaviour is a `public static` field on the HBM class that owns it, with 1.7's value as the default. Set it from
`declare()`. NTM: Space sets its switches this way:

```java title="com/ntmspace/fork/ForkBaseChanges.java (shortened)"
BlockMultiblockCore.wallPlacement = true;          // multiblocks stand against the clicked wall or ceiling
MachineElectrolyser.sidePorts = true;              // two more ports beside the electrolyser's end ports
TileEntityCranePartitioner.inputCount = 96;        // queue slots (1.7: 45)
TileEntityCranePartitioner.outputCount = 8;        // declog slots (1.7: 45)
TileEntityGeiger.probabilisticClicks = true;       // below 1 RAD/s a click is only as likely as the dose
```

A switch is global, so the last addon to set it wins. Prefer a hook where one exists.

## Golem Core hooks

Golem Core's hooks for vanilla behaviour work on every loader. Many have an `on...` registration method beside the
hook field.

### Common

| Hook | Listener | Notes |
|---|---|---|
| `world.Furnaces.IGNITION` | `Verdict mayIgnite(Level level, BlockPos pos, ItemStack fuel)` | vanilla furnaces; `DENY` means no burn time |
| `world.Evaporation.WATER` | `Verdict evaporates(Level level, BlockPos pos)` | bucket and dispenser water; nothing deciding keeps vanilla's answer |
| `world.BlockPlaces.HANDLERS` | `void onPlace(@Nullable Entity placer, ServerLevel level, BlockPos pos, BlockState placed)` | register with `BlockPlaces.onPlace(handler)` |
| `world.BlockBreaks.HANDLERS` | `void onBreak(ServerPlayer player, ServerLevel level, BlockPos pos, BlockState state)` | register with `BlockBreaks.onBreak(handler)`; `onBeforeBreak` returning `false` cancels |
| `world.Spawns.CHECKS` | `boolean deny(Mob mob, ServerLevel level, Spawns.Reason reason)` | natural and chunk-generation spawns, and patrols, phantoms and traders; register with `Spawns.onSpawnCheck` |
| `world.Spawns.POTENTIAL` | `void onPotentialSpawns(ServerLevel level, MobCategory category, BlockPos pos)` | register with `Spawns.onPotentialSpawns` |
| `world.DamageEvents.ATTACK` / `HURT` | `Consumer<DamageEvent>` (`entity()`, `source()`, `amount()`, `setAmount`, `cancel()`) | register with `DamageEvents.onAttack` / `onHurt` |
| `world.Deaths.ALLOW` / `AFTER` | `BiPredicate<LivingEntity, DamageSource>` / `BiConsumer<LivingEntity, DamageSource>` | register with `Deaths.onAllowDeath` / `onDeath`; `false` cancels the death |
| `world.Attacks.HANDLERS` / `INTERCEPTORS` | `BiConsumer<Player, Entity>` / `BiPredicate<Player, Entity>` | register with `Attacks.onPlayerAttack` / `interceptPlayerAttack`; an interceptor's `true` cancels the attack |
| `world.ItemUses.FINISH` | `BiConsumer<LivingEntity, ItemStack>` | an item finished being used (food eaten); register with `ItemUses.onFinish` |
| `world.BlockChanges.HANDLERS` | `void onChange(ServerLevel level, BlockPos pos, BlockState oldState, BlockState newState)` | every block state change by any cause, not world generation; runs for every change, so keep it cheap; register with `BlockChanges.onChange` |
| `world.ItemClicks.HANDLERS` | `InteractionResult use(Player player, InteractionHand hand)` | a right-click with an item, before the item's own `use`; a consuming or failing result ends the click; both sides; register with `ItemClicks.register` |
| `world.ItemFirstUse.HANDLERS` | `InteractionResult use(ItemStack stack, UseOnContext context)` | 1.7 `onItemUseFirst`: before the block's and the item's own use on a block; both sides; register with `ItemFirstUse.register` |
| `world.ItemFirstUse.BLOCK_CLICKS` | `InteractionResult use(Player player, InteractionHand hand, BlockHitResult hit)` | a right-click on a block with any hand, empty included, asked before the item handlers; register with `ItemFirstUse.registerBlockClick` |
| `world.Sleeps.ATTEMPTS` | `BiConsumer<Player, BlockPos>` | register with `Sleeps.onSleepAttempt` |
| `world.Weathers.PROVIDERS` | `@Nullable State weather(ServerLevel level)` | register with `Weathers.register` |
| `world.ChestLoot.INJECTIONS` | `ChestLoot.Injection` | add a pool with `ChestLoot.inject(String table, String name, int rollsMin, int rollsMax, int emptyWeight, List<ChestLoot.Entry> entries)`; `Entry(Supplier<? extends Item> item, int min, int max, int weight)` |
| `world.Gliders.SOURCES` / `WINGS` | `boolean canGlide(LivingEntity)`, `void wear(LivingEntity)` / `ItemStack wings(ItemStack chest)` | register with `Gliders.register` / `registerWings` |
| `world.BlockUses.AFTER` | `void used(Level level, BlockPos pos, BlockState state, Player player)` | a player used a block and the block accepted it, server side |
| `world.Effects.REMOVED` | `void removed(LivingEntity entity, MobEffectInstance effect)` | an effect ran out or was removed (not refreshed); register with `Effects.onRemoved` |
| `world.EntityTicks.AFTER` | `Consumer<Entity>` | a server entity finished its tick |
| `world.EntityRemovals.AFTER` | `Consumer<Entity>` | a server entity was removed |
| `world.Tracking.onStart(handler)` | `BiConsumer<Entity, ServerPlayer>` | a player started tracking an entity |
| `world.FishingLoot.SELECTORS` | `@Nullable ItemStack select(ServerLevel level, @Nullable BlockPos origin, FishingLoot.Category category, RandomSource random)` | the first non-null replaces a fishing draw |
| `world.Physics.EFFECTIVE_GRAVITY` / `VERTICAL_AIR_DRAG` | `double gravity(LivingEntity entity, double gravity)` / `double drag(LivingEntity entity, double vertical, double horizontal)` | chained: each listener gets the previous answer |
| `world.Respawns.RULES` / `FALLBACKS` | `@Nullable Respawns.Destination destination(ServerPlayer player)` | the first non-null picks the respawn |
| `world.WorldAttributes.BED_SLEEP` / `BED_SPAWN` / `MONSTERS_BURN` | `boolean apply(Level level, BlockPos pos, boolean value)` | chained |
| `world.Weathers.SLEPT_THROUGH` / `COMMANDS` | `Consumer<ServerLevel>` / `@Nullable Integer set(CommandSourceStack source, Weathers.Mode mode, int duration)` | players slept through / the first non-null takes over `/weather` |
| `data.DataFiles.AFTER_REFRESH` / `AFTER_SYNC` | `Consumer<MinecraftServer>` / `BiConsumer<MinecraftServer, List<ServerPlayer>>` | after data files are re-read / sent to players |
| `platform.Lifecycle.PLAYER_JOIN` | `void joined(ServerPlayer player, boolean firstTime)` | register with `Lifecycle.onPlayerJoin` |
| `platform.Lifecycle.ENTITY_LOAD` | `BiConsumer<Entity, ServerLevel>` | register with `Lifecycle.onEntityLoad` |
| `world.Smelts.TAKE` | `BiConsumer<Player, ItemStack>` | a player took a smelting result, server side (1.7 `ItemSmeltedEvent`); register with `Smelts.onTake`. A furnace output slot of your own calls `Smelts.taken(player, stack)` |
| `world.Protection.PROVIDERS` | `Protection.Provider` (`coverage`, `mayAlter(level, pos, source, cause)`, `mayHarm(level, victim, source, hazard)`) | for a land-protection mod: any objection stops an explosion, fire, fluid, radiation, terraforming or placement (`Cause`) from changing a block, or a radiation, contamination, gas, fire or blast `Hazard` from hurting an entity. Register with `Protection.register`. Code that changes the world asks `Protection.mayAlter` / `mayHarm`, or one `Protection.gate(level, source, cause)` per operation |
| `world.ComponentIngredient.DISPLAY` | `Consumer<ItemStack>` | completes a recipe viewer's display stack for a component ingredient with data your mod derives from the components (a tint) |

`Lifecycle` also has `onServerStarting`, `onServerStarted`, `onServerStopping`, `onServerTick`, `onBeforeLevelTicks`,
`onLevelUnload`, `onChunkLoad`,
`onChunkUnload`, `onPlayerCopy`, `onDatapackSync` and `onDatapackReloaded`.

`world.CompatBlock` (Golem Core's block base class) has two overridable answers: `onSustainPlant(BlockGetter level,
BlockPos soilPos, BlockState soil, BlockState plant)` returns a `Verdict` (1.7 `canSustainPlant`), and
`isLightTransparent(BlockState state)` returns `true` for 1.7 light opacity 0. Both must depend on their arguments only.

### Rules for block entities

- **Moving structures (Sable / Create Aeronautics).** A block on a moving structure sits at one position in the block
  grid and is seen far away. A block entity that compares its `worldPosition` with players or entities, spawns an entity,
  scans or targets goes through `world.SubLevels.toWorld(level, pos)` first (also `toWorldBlock`, `distanceSq`,
  `velocity`). A removal hook that drops, explodes or rebuilds checks `SubLevels.isMoving(level)` and does nothing while
  a structure is being moved. Off a moving structure every call is a no-op.
- **Keeping chunks loaded.** Hold a chunk with `world.Chunks.claimTicking(level, chunkX, chunkZ)` and drop it with
  `releaseTicking`; count your own holders. Never use vanilla's shared forced-chunk ticket: releasing it also drops other
  holders' forced chunks.

### Client

| Hook | Listener | Notes |
|---|---|---|
| `client.CameraHooks.DISTANCE` | `float thirdPersonDistance(Player player, float distance)` | each listener receives the previous answer |
| `client.CameraHooks.LOWER_THIRD_PERSON` | `boolean lowerThirdPersonCamera(Player player)` | any `true` lowers the camera |
| `client.CameraHooks.PITCH` | `float pitchOffset(Entity entity)` | offsets add up |
| `client.PlayerRenderHooks.POSE` | `void apply(Player player, PoseStack pose, float partialTick)` | transforms the whole player model; HBM's listeners are in phase `hbm:player`, before the default |
| `client.PlayerRenderHooks.MODEL` | `Consumer<HumanoidPose>` | the humanoid model's parts after `setupAnim` |
| `client.Fogs.MODIFIERS` | `Fogs.Modifier` | fog changes; register with `Fogs.addModifier` |
| `client.Lightmaps.MODIFIERS` | `Lightmaps.Modifier` (`active(ClientLevel)`, `add(ClientLevel, int block, int sky, int[] rgb)`) | light map changes; register with `Lightmaps.register` |
| `client.Capes.PROVIDERS` | `@Nullable Identifier cape(UUID id, String name)` | player capes; register with `Capes.register` |
| `client.AttackInput.GUARDS` | `BooleanSupplier` | attack clicks only swing while any answers `true`; register with `AttackInput.consumeWhile` |
| `client.UseInput` captures | `BooleanSupplier` guard, `Runnable` click | while the guard holds, each use click runs the handler instead of using an item, block or entity; register with `UseInput.takeWhile(guard, click)` |
| `client.ScrollInput` captures | `BooleanSupplier` guard, `DoubleConsumer` scroll | while the guard holds and no screen is open, the mouse wheel runs the handler (notches, positive up) and the hotbar stays put; register with `ScrollInput.takeWhile(guard, scroll)` |
| `render.BodyAnimations.BENDS` | `@Nullable Matrix4fc bend(HumanoidPose pose, Limb limb)` | first non-null: bends a limb at its joint (elbow, knee, waist) for limb-animation mods; register during client set-up |
| `net.ClientSessions.START` / `END` | `Consumer<ClientSessions.Session>` | the client's connection to a server began or ended; reset per-server client state here |
| `net.Configurations.CLIENT_APPLIED` | `BiConsumer<GolemCodec<?>, ClientSessions.Session>` | the client applied a configuration-phase payload (declared with `Configurations.declareTask`, handled with `registerClient`) |
| `render.BlockOutlines.SUPPRESSORS` | `BooleanSupplier` | skips vanilla's block outline while any answers `true`; register with `BlockOutlines.suppressWhen` |
| `render.BlockOutlines.SHAPES` | `@Nullable VoxelShape outline(Level level, BlockPos pos, BlockState state)` | replaces the hovered block's outline (a whole multiblock), null keeps its own; register with `BlockOutlines.replaceShape` |
| `render.Skyboxes.SKYBOXES` | `Skyboxes.Skybox` | see [Dimensions](../dimensions/) |
| `world.Skies.MODIFIERS` | `Skies.Modifier` | see [Dimensions](../dimensions/) |

On 26.1, `world.WorldAttributes.LAYERS` (`BiConsumer<Level, EnvironmentAttributeSystem.Builder>`) adds layers to
vanilla's environment attributes; it exists only on the 26.1 nodes, so shared code cannot use it.

`client.Fov.current()` returns the current field of view on every node. `client.PlayerRenderHooks.flightPose(predicate)`
draws a player fall-flying while the predicate holds.
