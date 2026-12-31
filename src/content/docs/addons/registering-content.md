---
title: Registering content
description: "Registering blocks, items, block entities, menus, sounds and entities through Golem Core's Registrar chain, with build-time Dejson declarations."
sidebar:
  order: 4
---

Golem Core's `dev.golem.core.registry.Registrar` registers an entry and states its boilerplate (model, blockstate, item
model, loot table, tags, creative tab) in one chain. HBM's own `com.hbm.registration.Reg` extends it. At build time,
**Dejson** writes the declared JSON files on all six nodes.

## A registration class

One class per family of content. It owns its `DeferredRegister`s and a `Registrar` over them.

```java title="com/ntmspace/registry/SpaceBlocks.java"
public final class SpaceBlocks {

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(NtmSpace.MOD_ID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(NtmSpace.MOD_ID);
    private static final Registrar REG = Registrar.of(BLOCKS, ITEMS);

    public static final RegistryObject<Block> MOON_ROCK = REG.simpleBlock("moon_rock",
                    p -> p.strength(1.5F, 10.0F).sound(SoundType.STONE).requiresCorrectToolForDrops())
            .transform(Presets.cubeAll()).loot(Loot.self()).tag(BlockTag.PICKAXE);
    public static final RegistryObject<BlockItem> MOON_ROCK_ITEM = REG.blockItem(MOON_ROCK).tab(HbmTab.BLOCKS);

    private SpaceBlocks() {}

    public static void init() {}
}
```

Call `SpaceBlocks.init()` from your `declare()`. Registers flush in the order they were created and entries in the order
they were added, so registry order follows your code. Each register is filled once: an entry added later (from
`registered()`, say) or a name added twice throws.

## Typed register factories

| Factory | Register | Registry |
|---|---|---|
| `DeferredRegister.createBlocks(ns)` | `DeferredRegister.Blocks` | blocks |
| `DeferredRegister.createItems(ns)` | `DeferredRegister.Items` | items |
| `DeferredRegister.createBlockEntityTypes(ns)` | `DeferredRegister.BlockEntityTypes` | block entity types |
| `DeferredRegister.createMenuTypes(ns)` | `DeferredRegister.MenuTypes` | menu types |
| `DeferredRegister.createSounds(ns)` | `DeferredRegister.Sounds` | sound events |
| `DeferredRegister.createEntityTypes(ns)` | `DeferredRegister.EntityTypes` | entity types |
| `DeferredRegister.create(() -> Registries.X, ns)` | `DeferredRegister<T>` | any other registry |

Prefer the typed factories. On 1.20.1 a `ResourceKey` cannot be created outside a bootstrapped game, so a class whose
static initialiser names `Registries.X` directly fails at build time (see the plain-JVM rule below). All registers of
one `Registrar` must share one namespace.

## Registrar methods

| Method | Registers |
|---|---|
| `block(name, factory, properties)` | a block of your class; `factory` takes `BlockBehaviour.Properties` |
| `block(name, factory)` | the same with default properties |
| `simpleBlock(name, properties)` | a plain `Block` |
| `item(name, factory, properties)` | an item of your class |
| `item(name, factory)` | the same with default properties |
| `simpleItem(name, properties)` | a plain item |
| `item(name)` | a plain item with default properties |
| `blockItem(block)` | the block's plain `BlockItem`, under the block's name |
| `blockItem(block, properties)` | the same with item properties |
| `blockItem(block, (b, p) -> new MyItem(b, p), properties)` | a block item of your class |
| `blockEntity(name, () -> type)` | a block entity type |
| `menu(name, () -> type)` | a menu type |
| `sound(name)` | a variable-range sound event `<ns>:<name>` |
| `entity(name, () -> type)` / `entity(name, key -> type)` | an entity type (returns an `EntityHandle`) |
| `register(registryKey, name, () -> value)` | anything else, on a register of that registry |

`simpleBlock` and `simpleItem` exist because an implicitly typed lambda (`REG.block("x", p -> ...)`) would be ambiguous.
A factory that returns a subclass may need a type witness: `REG.<MyBlock, BlockItem>blockItem(...)`. `register` names
`Registries.X`, so a class Dejson initialises calls `register` on the `DeferredRegister` instead (see the plain-JVM rule).

## Handle chain methods

Every method above except `entity` returns a `Registrar.Handle<T>`, which **is** the `RegistryObject<T>` your field
holds (`get()`, `getId()`, `getKey()` work as usual). Each declaring method states one surface for the id; stating a
surface twice fails at build time ("declared twice").

| Method | On | States |
|---|---|---|
| `.model(d -> ...)` | block | model, blockstate and optionally the block item's model, as one `Dejson.Declaration` |
| `.icon(d -> ...)` | item or block | the item model and item definition, as one `Dejson.ItemDeclaration` |
| `.loot(Loot)` | block | the block loot table `data/<ns>/loot_table/blocks/<path>.json` |
| `.tag(BlockTag)` | block | block tag membership |
| `.tag(ItemTag)` | item or block | item tag membership (on a block, for its same-id item) |
| `.tab(TabTarget)` | item | creative tab listing, in call order |
| `.transform(Preset)` | any | a reusable bundle of declarations |
| `.andThen(handle -> ...)` | any | runs an action on the handle now |
| `.addTo(collection)` | any | adds the handle to a list |

`path()`, `namespace()`, `id()` and `isBlock()` read the handle.

On 1.20.5 and newer, `REG.modifyDefaultComponents(item, builder -> ...)` patches an item's default components. To
change another mod's entry, see [Substitution](../substitution/).

`Registrar.EntityHandle<E>` has `.tag(EntityTag)`, `.addTo(collection)`, `path()` and `id()`.

## Presets

HBM's `com.hbm.registration.Presets` holds the shared declaration shapes. Texture defaults are under the registering
mod's namespace, so an addon finds its own textures (`<ns>:blocks/<path>`, `<ns>:items/<path>`).

| Preset | Writes |
|---|---|
| `cubeAll()` | `cube_all` over `<ns>:blocks/<path>` |
| `cubeAll(texture)` | `cube_all` over the given texture |
| `cubeAllCutout()` | `cubeAll()` on the cutout layer |
| `cubeBottomTop(bottom, side, top)` | `cube_bottom_top` |
| `column(end, side)` | `cube_column` |
| `orientable(front, side, top)` | `orientable` |
| `cross(texture)` | `cross` |
| `shape(shape)` | any other Dejson `Shape` |
| `rendered(sharedModel, states)` | a blockstate pointing every state at a shared model; the block is drawn by a renderer |
| `rendered(states)` | the same with `hbm:block/machine_dummy_empty` |
| `statesOnly(states)` | only the blockstate; the model `<ns>:block/<path>` is an authored file |
| `statesOnly(modelId, states)` | only the blockstate, pointing at another authored model |
| `sprite()` | `item/generated` over `<ns>:items/<path>` |
| `sprite(layers...)` | `item/generated` over the given layers |
| `handheld()` / `handheld(texture)` | HBM's held full-3D item model |
| `shares(modelId)` | an item definition naming an existing model |

Model presets default to a single-variant blockstate and a block item whose definition names the block model;
`rendered(...)` and `statesOnly(...)` declare no item model (add `.icon(...)`). Change that
with `.states(Variants.facing())` (or `axis()`, `uniformRange(property, from, to)`, ...), `.viaItemModel()`,
`.directItem()` or `.noItem()`. Item presets take `.tints(Tint...)`. Two presets combine with `preset.and(other)`.

```java title="com/ntmspace/fork/ForkContent.java (shortened)"
public static final RegistryObject<NukeAntimatter> NUKE_ANTIMATTER = REG.block("nuke_antimatter",
                NukeAntimatter::new,
                p -> p.strength(5.0F, 6000.0F).sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion())
        .transform(Presets.rendered(Variants.uniformRange("facing", 2, 5)))
        .loot(Loot.self()).tag(BlockTag.PICKAXE);
```

## Loot

`dev.golem.core.registry.Loot`:

| Loot | Drops |
|---|---|
| `self()` | the block (survives explosion) |
| `selfAlways()` | the block, explosion or not |
| `nothing()` | an empty loot table |
| `only(drop)` | one other item |
| `slab()` | slab drops |
| `container(components...)` | the block, copying the named data components onto the item |
| `silkTouchOnly()` | the block with silk touch only |
| `oreNoFortune(drop, min, max)` | silk touch: the block; else `min..max` of `drop`, no fortune |
| `oreMultiplied(drop, min, max)` | the 1.7 ore shape: silk touch gives the block, else `min..max` multiplied by fortune |
| `dropsMultiplied(drop, min, max)` | `oreMultiplied` without the silk touch branch |
| `oreOrRare(drop, min, max, rare, chance)` | silk touch: the block; else `rare` with `chance`; else `min..max` of `drop` |
| `selfWhen(property, value)` | the block when a state property has a value |
| `chance(drop, chance)` | `drop` with a chance |
| `either(literal, whenSet, otherwise)` | `whenSet` while a [recipe flag](../recipes-and-data/#recipe-flags) literal holds, else `otherwise`; read at each drop |
| `stacks(id, count, id, count, ...)` | fixed stacks |

`Loot.replace("hbm", "ore_australium", Loot.self())` replaces another mod's block loot table. Call it from a class
listed in `dejson-classes.txt`.

## Tags and tabs

`BlockTag` constants: `PICKAXE`, `AXE`, `SHOVEL`, `HOE` (the `minecraft:mineable/*` tags), `NEEDS_IRON_TOOL`,
`CLIMBABLE`. Any other: `BlockTag.of("ns:path")`, `ItemTag.of("ns:path")`, `EntityTag.of("ns:path")`. Tag memberships
from every mod accumulate.

`.tab(...)` takes a `TabTarget` (`dev.golem.core.registry.TabTarget`): "a creative tab this item goes in". It has one
method, `list(item)`, which the chain calls with the item's handle; the tab keeps the handle and shows the item when
the tab is built. You do not implement it for HBM's tabs: each constant of `com.hbm.creativetabs.HbmTab` already is one,
so `.tab(HbmTab.BLOCKS)` is all it takes. The constants are `MATERIALS`, `CONTROL`, `TEMPLATES`, `RESOURCES`, `BLOCKS`,
`MACHINES`, `BOMBS`, `MISSILES`, `WEAPONS` and `CONSUMABLES`.
`ModTabs.displayStacks(tab, handle, () -> stacks)` lists an item's component variants instead of its default stack. For
vanilla's tabs use Golem Core's `dev.golem.core.registry.Tabs` (`modifyEntries`, `insertBefore`).

An item worn in an armour slot without being armour implements Golem Core's `dev.golem.core.world.Wearable` and also
gets `Armors.equippable(properties, slot, asset)` for 26.1.

### Your own creative tab

An addon's tab is a vanilla `CreativeModeTab` on your own `DeferredRegister`, the way HBM registers its ten. Vanilla's
builder works on every node, but the output its `displayItems` hands you is a protected type, so fill the tab with
`Tabs.modifyEntries` instead. Your tab's `TabTarget` is a lambda that adds each listed item to a list, and
`modifyEntries` shows that list; your chains then write `.tab(MyTabs.MAIN)` exactly as they would `.tab(HbmTab.BLOCKS)`.

```java title="com/example/myaddon/registry/MyTabs.java"
package com.example.myaddon.registry;

import com.example.myaddon.MyAddon;
import dev.golem.core.registry.DeferredRegister;
import dev.golem.core.registry.RegistryObject;
import dev.golem.core.registry.TabTarget;
import dev.golem.core.registry.Tabs;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public final class MyTabs {

    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(() -> Registries.CREATIVE_MODE_TAB, MyAddon.MOD_ID);

    private static final List<RegistryObject<? extends Item>> MAIN_ITEMS = new ArrayList<>();
    public static final TabTarget MAIN = item -> MAIN_ITEMS.add(item);

    public static final RegistryObject<CreativeModeTab> MAIN_TAB = TABS.register("main", () ->
            CreativeModeTab.builder(CreativeModeTab.Row.TOP, 0)
                    .title(Component.translatable("itemGroup.myaddon.main"))
                    .icon(() -> new ItemStack(MyBlocks.EXAMPLE_BLOCK_ITEM.get()))
                    .build());

    private MyTabs() {}

    public static void init() {
        Tabs.modifyEntries(MAIN_TAB.getKey(), entries -> {
            for (var item : MAIN_ITEMS) entries.accept(new ItemStack(item.get()));
        });
    }
}
```

Call `MyTabs.init()` from `declare()`, list items with `.tab(MyTabs.MAIN)` (or `MyTabs.MAIN.list(handle)`), and name
the tab in your lang file (`"itemGroup.myaddon.main": "My Addon"`). Golem Core fills `TABS` with your other registers.
An addon from the [template generator](../../getting-started/template-generator/) has this class already.

- Ask for `MAIN_TAB.getKey()` in `init()`, never in a static initialiser. A listed class that writes
  `.tab(MyTabs.MAIN)` loads `MyTabs` in Dejson's [plain JVM](#the-plain-jvm-rule), where 1.20.1 cannot create a key.
- The icon is a supplier: no item exists yet when the tab is registered.
- Accept each stack once. NeoForge crashes the creative inventory on a duplicate entry.
- For an item with variants (a stack per fluid, per charge level), accept each `ItemStack` yourself inside
  `modifyEntries`.
- HBM builds all ten of its tabs with `Row.TOP, 0`; every loader places modded tabs on its own pages.

## Items

An item with behaviour of its own extends Golem Core's `dev.golem.core.world.CompatItem` and registers with
`REG.item(name, MyItem::new, p -> p.stacksTo(1))`. Vanilla's item methods change shape between 1.20.1 and 26.1 (`use`
returns a holder before 1.21.2, `inventoryTick` lost its slot index, the tooltip context changed), so override the
`compat*` method instead; `CompatItem` calls it from whichever vanilla method the node has.

| Override | Replaces | Notes |
|---|---|---|
| `compatUse(level, player, hand)` | `use` | returns an `InteractionResult` on every node |
| `compatInventoryTick(stack, level, owner, slot, held)` | `inventoryTick` | server only. Below 26.1 `slot` is always null and `held` means the main hand; on 26.1 an offhand item is `held` with `slot` `OFFHAND`. Test the main hand as `held && slot != EquipmentSlot.OFFHAND` |
| `appendCompatHoverText(stack, context, tooltip, flag)` | `appendHoverText` | tooltip lines after vanilla's |
| `compatHurtEnemy(stack, target, attacker)` | `hurtEnemy` | after a successful melee hit |
| `compatUseDuration(stack, entity)`, `compatUseAnimation(stack)`, `compatReleaseUsing(stack, level, entity, timeLeft)` | `getUseDuration`, `getUseAnimation`, `releaseUsing` | held-use items (drinks, bows); `UseAnimation` is `NONE`, `BOW`, `DRINK` or `EAT` |
| `compatCanDestroyBlock(stack, state, level, pos, user)` | `canDestroyBlock` / `canAttackBlock` | `false` keeps the item from breaking blocks (a gun on the attack button) |

```java title="com/ntmspace/breathing/ItemLoxTank.java (shortened)"
public class ItemLoxTank extends CompatItem {

    public ItemLoxTank(Properties properties) {
        super(properties);
    }

    @Override
    protected InteractionResult compatUse(Level level, Player player, InteractionHand hand) {
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        // ... fill the worn helmet's oxygen tank, shrink the stack
        return InteractionResult.SUCCESS;
    }

    @Override
    protected void appendCompatHoverText(ItemStack stack, CompatTooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.literal("Fills a worn PLSS with 1000mB of oxygen"));
    }
}
```

A block item of your own class extends `dev.golem.core.world.CompatBlockItem`, which has the same overrides. Tools,
swords and armour have `CompatToolItem`, `CompatSwordItem` and `CompatArmorItem`; a tool tier is
`ToolTier.of(..., () -> repairTag)`.

### Item components

Data an item stack carries (a charge, a mode, a stored stack) is a Golem Core `dev.golem.core.data.GolemComponent`: a
real data component on 1.21.1 and newer, namespaced item NBT on 1.20.1, with the same calls on every node. Declare it as
a static field in a class your `declare()` loads; Golem Core registers it with your other registers.

```java title="com/ntmspace/registry/AtmosphereContent.java (shortened)"
public static final GolemComponent<Integer> PLSS_FUEL = GolemComponent.integer(NtmSpace.MOD_ID, "plss_fuel");
```

| Factory | Value |
|---|---|
| `integer(ns, name)`, `longValue`, `floatValue`, `string` | one number or string |
| `compound(ns, name)` | a `CompoundTag` |
| `itemStack(ns, name)` | one stack with all its data |
| `of(ns, name, codec)` | any value with a `Codec`; give records `equals` (records do) |
| `of(ns, name, () -> codec)` | the same, for a codec built on registry codecs such as `ItemStack.CODEC`, which 1.20.1 cannot build in Dejson's plain JVM |

Read and write it on a stack with `get(stack)` (an `Optional`), `getOr(stack, fallback)`, `has`, `set(stack, value)`,
`update(stack, fallback, value -> ...)` and `remove`. `appliedTo(properties, value)` gives an item a default value
(on 1.20.1 it does nothing). The id `<ns>:<name>` is the save format: never rename it after a release, and never store a
registry's numeric id in it, only names.

### Tooltips

HBM hides long descriptions behind Shift. `com.hbm.blocks.StandardInfo.add(tooltip, key)` adds the yellow lines `key.0`,
`key.1`, ... from the lang file while Shift is held, and "Hold <LSHIFT> to display more info" otherwise; `addLines`
adds them without the Shift gate. Call it from `appendCompatHoverText`.

A block gets this with no item class: implement `com.hbm.blocks.ITooltipProvider` on the block, and its item shows
`block.<ns>.<path>.desc.0`, `.desc.1`, ... The item from `REG.blockItem(block)` is a `CompatBlockItem`, which asks the
block first. Any other block-side lines come from Golem Core's `dev.golem.core.world.BlockTooltip`
(`appendBlockTooltip(stack, tooltip, flag)`), written ahead of the item's own.

```json title="assets/myaddon/lang/en_us.json"
{
  "block.myaddon.scrubber.desc.0": "Removes smoke from the air around it",
  "block.myaddon.scrubber.desc.1": "Needs 100 HE/t"
}
```

### Item models that change with the stack

An item shows a different model per component value through a `select` in its item definition, written on 26.1 and
converted for older nodes. `Presets.shares(...)` cannot do this: it states one fixed model, and Dejson refuses it next
to a `definition`. Three parts:

1. In your client set-up, register a property that reads the stack and returns a case name:

   ```java
   ItemModelProperties.registerSelect(MyAddon.MOD_ID, "mode",
           stack -> MyComponents.MODE.getOr(stack, 0) == 1 ? "on" : "off");
   ```

2. On the item's chain, give the item a model of its own and the definition that picks between the cases:

   ```java
   public static final RegistryObject<Item> SCANNER = REG.simpleItem("scanner", p -> p.stacksTo(1))
           .icon(d -> d.models(Models.parented("myaddon:block/scanner", Slots.EMPTY))
                   .definition(ItemModels.select("myaddon:mode")
                           .when("on", ItemModels.model("myaddon:block/scanner_on"))
                           .fallback(ItemModels.model("myaddon:item/scanner"))));
   ```

3. List the property in `gradle.properties`, comma-separated after HBM's:

   ```properties
   golem.build.legacyAssets.selectProperties=hbm:model_state,myaddon:mode
   ```

- Below 1.21.4 there are no item definitions: `legacy-assets` writes the item's own model, `models/item/<path>.json`
  (parented on the fallback when you declare none), and turns the select into overrides on it. It skips a select whose
  property is not listed in step 3 or that has no `fallback`, and the item then always shows its fallback there.
- `models(...)` is optional: `Models.parented(model, Slots.EMPTY)` names the item's own model explicitly. For sprite
  items, declare every case instead with `Models.group().and("", Models.generated(...)).and("_on", ...)`; the `""`
  entry is the item's own model.
- `ItemModels.select` names the property as `<ns>:<name>`, the id you registered. `fallback` covers a stack without the
  component and any value with no case; point it at the item's own model.
- A numeric property is `ItemModelProperties.register(ns, name, stack -> int)`, its cases `when("1", ...)`.
- A component that changes while the item is held needs `HeldItems.ignoreComponent(MyComponents.MODE)`
  (`dev.golem.core.world.HeldItems`), or the hand re-equips on every change.

HBM itself uses one property for all such items, `hbm:model_state`, which your items can share instead of step 1: the
item (or the block of a plain block item) implements `com.hbm.items.ModelState`, whose `modelState(stack)` returns the
case number, and the definition selects on `hbm:model_state` with cases `"1"`, `"2"`, ... Below 26.1 the property
reaches your items only after `ItemModelProperties.includeItems("hbm", "model_state", MyAddon.MOD_ID)` in your client
set-up; the template's `gradle.properties` already lists it.

## Block entities, menus, sounds and entities

```java
public static final RegistryObject<BlockEntityType<TileEntityAntimatter>> NUKE_ANTIMATTER_BE =
        REG.blockEntity("nuke_antimatter", () -> BlockEntities.serverTicking(
                TileEntityAntimatter::new, TileEntityAntimatter::serverTick, NUKE_ANTIMATTER.get()));

public static final RegistryObject<MenuType<ContainerNukeAntimatter>> NUKE_ANTIMATTER_MENU =
        REG.menu("nuke_antimatter", () -> Menus.typeWithPos(ContainerNukeAntimatter::new));
```

`dev.golem.core.registry.BlockEntities` builds the type on every loader and records its ticker:

| Method | Type |
|---|---|
| `type(factory, blocks...)` | no ticker |
| `serverTicking(factory, serverTick, blocks...)` | server ticker only (most machines) |
| `clientTicking(factory, clientTick, blocks...)` | client ticker only |
| `ticking(factory, clientTick, serverTick, blocks...)` | either side; null for none |

A block implementing Golem Core's `TickingBlock` gets its ticker from the type. `dev.golem.core.gui.Menus` builds menu
types whose client side receives a position (`typeWithPos`), a hand (`typeWithHand`), an entity (`typeWithEntity`) or an
int (`typeWithInt`), and opens them on the server (`openWithPos`, `openWithHand`, `openWithEntity`, `openWithInt`).

### A machine menu

A `typeWithPos` menu has two constructors. The client one takes the position `Menus.openWithPos` sent; the server one
takes the block entity, which implements vanilla's `MenuProvider` (an HBM-style machine's `TileEntityMachineBase`
is already a `Container` and names the screen from `getDefaultName()`).

```java title="com/example/myaddon/inventory/ContainerScrubber.java"
public class ContainerScrubber extends AbstractContainerMenu {

    private static final int MACHINE_SLOTS = 2;
    private final Container machine;
    private final BlockPos pos;

    public ContainerScrubber(int id, Inventory inventory, BlockPos pos) {
        this(id, inventory, inventory.player.level().getBlockEntity(pos) instanceof TileEntityScrubber te
                ? te : new SimpleContainer(MACHINE_SLOTS), pos);
    }

    public ContainerScrubber(int id, Inventory inventory, TileEntityScrubber machine) {
        this(id, inventory, machine, machine.getBlockPos());
    }

    private ContainerScrubber(int id, Inventory inventory, Container machine, BlockPos pos) {
        super(MyMachines.SCRUBBER_MENU.get(), id);
        this.machine = machine;
        this.pos = pos;
        addSlot(new Slot(machine, 0, 44, 36) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return machine.canPlaceItem(0, stack);
            }
        });
        addSlot(new Slot(machine, 1, 116, 36) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return false;
            }
        });
        for (int row = 0; row < 3; row++)
            for (int col = 0; col < 9; col++) addSlot(new Slot(inventory, col + row * 9 + 9, 8 + col * 18, 84 + row * 18));
        for (int col = 0; col < 9; col++) addSlot(new Slot(inventory, col, 8 + col * 18, 142));
    }

    public Container machine() {
        return machine;
    }

    public BlockPos pos() {
        return pos;
    }

    @Override
    public boolean stillValid(Player player) {
        return machine.stillValid(player);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem();
        ItemStack result = stack.copy();
        boolean moved = index < MACHINE_SLOTS
                ? InventoryUtil.mergeItemStack(slots, stack, MACHINE_SLOTS, slots.size(), true)
                : InventoryUtil.mergeItemStack(slots, stack, 0, MACHINE_SLOTS, false);
        if (!moved) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player, stack);
        return result;
    }
}
```

The block entity returns `new ContainerScrubber(id, inventory, this)` from `createMenu`, and the block opens it:

```java
@Override
protected InteractionResult onUseWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
    if (level.isClientSide()) return InteractionResult.SUCCESS;
    if (player instanceof ServerPlayer serverPlayer && level.getBlockEntity(pos) instanceof TileEntityScrubber te) {
        Menus.openWithPos(serverPlayer, te, pos);
    }
    return InteractionResult.SUCCESS;
}
```

- Override `onUseWithoutItem` from `CompatBlock`, which calls it on every node. Return `SUCCESS` on both sides: a block
  that returns `PASS` never opens.
- Shift-click goes through `com.hbm.util.InventoryUtil.mergeItemStack`, which asks each slot's `mayPlace` before topping
  up a stack. Vanilla's `moveItemStackTo` does not, so one input can fill every slot.
- A plain `Slot` takes anything. Gate an input slot on the machine's `canPlaceItem` (HBM machines answer from
  `isItemValidForSlot`) and make an output slot refuse everything.
- Register the screen with `ClientRegistrations.screens` ([Screens and renderers](#screens-and-renderers)).

### Buttons and controls

A screen button or slider that changes the machine sends a control event. The block entity implements
`com.hbm.interfaces.IControlReceiver`, and the screen sends a `CompoundTag` to its position:

```java
// The block entity
@Override
public void receiveControl(CompoundTag data) {
    if (data.contains("mode")) mode = Tags.getIntOr(data, "mode", 0);   // dev.golem.core.data.Tags
}

@Override
public boolean hasPermission(Player player) {
    return player.containerMenu instanceof ContainerScrubber menu && menu.machine() == this;
}

// The screen
CompoundTag data = new CompoundTag();
data.putInt("mode", 2);
GolemNetwork.sendToServer(ControlEventPayload.CODEC, new ControlEventPayload(menu.pos(), data));
```

- `hasPermission` is `false` unless you override it, and then every event is dropped without an error. Check that the
  player's open menu belongs to this block entity.
- `receiveControl` runs on the server thread; HBM calls `setChanged()` afterwards. Override
  `receiveControl(Player, CompoundTag)` instead when the reaction needs the player.
- HBM drops an event from more than 24 blocks away, larger than 16 KiB, holding a nested compound or list, or refused by
  a protected area. Keep the tag flat.
- `ControlEventPayload` is `com.hbm.packet.ControlEventPayload`; HBM has already declared it. Use it rather than a menu
  button id: 1.20.1 sends a button id as one byte.

Sounds: `REG.sound("alarm.ducc")` registers `<ns>:alarm.ducc`. `assets/<ns>/sounds.json` stays an authored file.

Entities use `dev.golem.core.registry.Entities` to build the type on every node:

```java title="com/ntmspace/entity/rocket/RocketEntities.java (shortened)"
public static final DeferredRegister.EntityTypes ENTITY_TYPES = DeferredRegister.createEntityTypes(NtmSpace.MOD_ID);
private static final Registrar REG = Registrar.of(ENTITY_TYPES);

public static final Registrar.EntityHandle<EntityRideableRocket> RIDEABLE_ROCKET = REG.entity("entity_rideable_rocket",
        key -> Entities.build(Entities.noLoot(EntityType.Builder.<EntityRideableRocket>of(EntityRideableRocket::new,
                MobCategory.MISC)).fireImmune().sized(2.0F, 8.0F).clientTrackingRange(63).updateInterval(1), key));
```

The entity class extends a Golem Core base in `dev.golem.core.data` rather than vanilla's: `CompatEntity`, `CompatMob`,
`CompatPathfinderMob`, `CompatMonster`, `CompatAnimal`, `CompatWaterAnimal`, `CompatSquid`, `CompatProjectile`,
`CompatThrowableProjectile` and others. They keep one set of method shapes on every node.

A living entity needs default attributes, or it crashes when it spawns. Declare them in `declare()`:

```java title="com/ntmspace/registry/SpaceMobs.java (shortened)"
LivingAttributes.register(MOON_COW, Cow::createAttributes);
LivingAttributes.register(SCUTTLECRAB, EntityScuttlecrab::createAttributes);
```

`dev.golem.core.registry.LivingAttributes.register(type, () -> builder)` hands the set to each loader's own mechanism.
A spawn egg is an item whose factory calls `dev.golem.core.world.SpawnEggs.create(type, primaryColor, secondaryColor,
properties)`; HBM's two-layer egg sprite takes the colours as tints:

```java
public static final RegistryObject<Item> MOON_COW_EGG = REG.<Item>item("entity_moon_cow_spawn_egg",
                p -> SpawnEggs.create(() -> MOON_COW.get(), 0xB0B0B0, 0x404040, p))
        .transform(Presets.sprite("hbm:items/spawn_egg", "hbm:items/spawn_egg_overlay")
                .tints(Tints.constant(0xFFB0B0B0), Tints.constant(0xFF404040)));
```

To list it in vanilla's spawn egg tab, use `Tabs.modifyEntries` on `minecraft:spawn_eggs` ([Tags and
tabs](#tags-and-tabs)).

## Saving and syncing block entities

A block entity extends Golem Core's `dev.golem.core.data.CompatBlockEntity` and saves in `saveData(DataOut)` /
`loadData(DataIn)`, calling `super` first in both. Never save a number for a registry entry: use `Fluids.write/read`,
`SavedIds.putState/getState` and `SavedIds.putEnum/getEnum`.

An HBM-style machine extends `com.hbm.tileentity.TileEntityMachineBase`, which carries the inventory, ports and sync. It
implements `getDefaultName()` (the GUI title's translation key), writes what the client needs in `serialize(buf)`, reads
it in `deserialize(buf)`, and calls `networkPackNT()` at the end of each server tick.

```java title="com/ntmspace/tileentity/atmosphere/TileEntityAirScrubber.java (shortened)"
public TileEntityAirScrubber(BlockPos pos, BlockState state) {
    super(AtmosphereMachines.AIR_SCRUBBER_BE.get(), pos, state, 0);
}

@Override
public String getDefaultName() {
    return "container.airScrubber";
}

@Override
public void serialize(RegistryFriendlyByteBuf buf) {
    super.serialize(buf);
    buf.writeLong(power);
}

@Override
protected void saveData(DataOut output) {
    super.saveData(output);
    output.putLong("power", power);
}
```

Entities do the same through `dev.golem.core.data.CompatEntity`, and world-wide state is a
`dev.golem.core.world.CompatSavedData<T>`.

Data the client needs about an entity every tick (a colour, a state) is vanilla synched entity data, defined in
`defineData`. Golem Core's `SynchedData` stands in for vanilla's builder, whose shape changed in 1.20.5:

```java title="com/ntmspace/entity/missile/EntityCombatDropPod.java (shortened)"
private static final EntityDataAccessor<Integer> COLOR =
        SynchedEntityData.defineId(EntityCombatDropPod.class, EntityDataSerializers.INT);

@Override
protected void defineData(SynchedData builder) {
    builder.define(COLOR, 0);
}

public void setColor(int color) {
    entityData.set(COLOR, color);
}
```

Every Golem entity base has `defineData`. Synched data is not saved: write it in `saveData` too if it must survive a
reload.

## Radiation shielding and immunity

A block that stops radiation implements `com.hbm.interfaces.IRadResistantBlock`. Its `isRadResistant(level, pos)` decides
per position (HBM's doors return `true` only while closed), and `isRadShielding()` adds the `[Radiation Shielding]`
tooltip line. Whenever the answer at a position changes (the block is placed, removed, opened or closed), call
`RadiationSystemNT.markSectionForRebuild(serverLevel, pos)` so radiation pockets are rebuilt; without it radiation keeps
flowing through the old gap. A block that always seals needs no code: add it to the block tag `hbm:radiation_resistant`
(see [Radiation in the world](../data-maps/radiation/#radiation-proof-blocks)), and HBM rebuilds the pockets
itself.

An entity class that implements `com.hbm.interfaces.IRadiationImmune` never takes radiation. For entity types decided by
data, use the `hbm:radiation_immune` tag; for a rule decided at run time, the `ContaminationUtil.RAD_IMMUNE`
[hook](../hooks/#other-hbm-hooks).

## Client registrations

Screens, renderers and other client-only bindings go through Golem Core's `dev.golem.core.client` facades, called from
your client set-up ([Mod entry](../mod-entry/#client-set-up)). Each runs at the right moment on every loader.

```java title="com/ntmspace/client/DriveProcessorClient.java (shortened)"
ClientRegistrations.screens(screens -> screens.register(DriveProcessorBlocks.DRIVE_PROCESSOR_MENU.get(), GUIMachineDriveProcessor::new));
ClientRegistrations.renderers(r -> r.blockEntity(DriveProcessorBlocks.DRIVE_PROCESSOR_BE.get(), context -> new RenderDriveProcessor()));
```

| Call | Registers |
|---|---|
| `ClientRegistrations.screens(screens -> screens.register(menuType, ScreenClass::new))` | a menu's screen |
| `ClientRegistrations.renderers(r -> r.blockEntity(type, provider))` | a block entity renderer (`CompatBER`) |
| `ClientRegistrations.renderers(r -> r.entity(type, provider))` | an entity renderer |
| `ClientRegistrations.particles(p -> p.register(type, provider))` | a particle provider |
| `Hud.addLast(ns, path, graphics -> ...)` | a HUD overlay drawn after vanilla's HUD |
| `Hud.addBeforeChat(ns, path, graphics -> ...)` | a HUD overlay drawn below chat |
| `Hud.addCameraOverlay(ns, path, graphics -> ...)` | a fullscreen overlay drawn under the crosshair and hotbar, like the pumpkin blur |
| `ConnectedTextures.register(block, state -> new String[]{base, sheet}, (level, pos, self, neighbour) -> ...)` | connected textures from a base texture and its `_ct` sheet (4x4 quarters, twice the base's size); cubes, stairs, slabs and other box-shaped models. The model must use the base texture; faces on other textures and slanted faces stay as they are |
| `KeyMappings.register(ns, translationKey, glfwKey, categoryPath)` | a key binding; returns a `KeyMapping` to poll with `isDown()` / `consumeClick()` |
| `ItemModelProperties.register(ns, name, stack -> int)` | an item model property `<ns>:<name>` for item definitions to select on |
| `ItemModelProperties.registerSelect(ns, name, stack -> string)` | a string-valued item model property |
| `ItemModelProperties.includeItems(propertyNs, name, itemNamespaces...)` | applies another mod's property (such as `hbm:model_state`) to your items below 26.1 |
| `ClientTicks.onEndTick(() -> ...)` / `onStartTick` | code run once per client tick (input polling, client-side timers); client only |

`HbmEntityRenderers.addExtension(sink -> sink.register(type, provider))` binds an entity renderer inside HBM's own
renderer registration, so HBM's renderer coverage check sees it. Call it on the client before the loader registers
renderers. For HBM's own registries of client objects (custom item renderers, tracers, bomber skins), see
[Registries](../registries/).

### Screens and renderers

A menu screen extends `dev.golem.core.gui.CompatContainerScreen<M>` and overrides 26.1's `extractBackground`,
`extractLabels` and `extractOwnTooltip`; it draws with `dev.golem.core.gui.GuiDraw`. Before 26.1 slot items are drawn
raised in Z, so call `GuiDraw.aboveSlots(graphics)` before drawing over a slot, and `GuiDraw.tooltipStratum(graphics)`
before a hand-drawn tooltip panel.

A block entity renderer implements `dev.golem.core.render.CompatBER<T, S>` (`extract` into a render state, then
`submit`). A machine model extends `dev.golem.core.render.gem.GemBER<T, S>` and declares its model once in `setup`, so
GemRender can instance it.

### Connected textures

Golem Core's `dev.golem.core.render.ConnectedTextures` joins the textures of neighbouring full-cube blocks, the way 1.7's
glass and deco blocks did, on every node and under Sodium/Embeddium. Register the block from your client set-up:

```java
ConnectedTextures.register(MyBlocks.FRAME_GLASS::get,
        state -> new String[]{"myaddon:blocks/frame_glass", "myaddon:blocks/frame_glass_ct"},
        (level, pos, self, neighbour) -> neighbour.getBlock() == self.getBlock());
```

- The block keeps its ordinary model (`Presets.cubeAll()` over the base texture). Items stay unconnected, as in 1.7.
- The second texture is the `_ct` sheet: twice the base size, four full faces in a 2x2 grid. Top left: joined on all
  sides. Top right: joined above and below only. Bottom left: joined left and right only. Bottom right: joined on all
  four edges but not at a corner (the inner corner). The base texture is the unjoined face. HBM's `deco_lead.png` and
  `deco_lead_ct.png` are a working pair to copy.
- The last argument decides what joins: here, the same block. Return `true` for any neighbour it should merge with
  (two blocks that join each other each name the other).
- A face that differs per side takes `(ConnectedTextures.FaceSheets) (state, face) -> new String[]{base, ct}`.
- Ship no `"ctm"` or `"fusion"` metadata and no OptiFine `.properties` for the block: other connected-texture mods would
  wrap it a second time.
- On 1.20.1 Fabric it needs Indium beside Sodium, like every chunk-model feature.

### Looks that depend on the world

A block whose look depends on where it stands (a paint, connections, nozzles) belongs in the chunk mesh, never in a block
entity renderer, which draws a block lit from inside itself (dark). Golem Core's `dev.golem.core.render.Disguises.register(block,
look)` takes a `Disguises.Look`: `disguise(...)` (another block's state drawn in its place), `overlays(...)` (faces just
outside the cube) and `meshKey(...)` (positions with equal keys share one built mesh). A tint that reads the block entity
overrides `BlockTint.colorInWorld(state, level, pos)`. When the data a look reads changes, call `remesh()` (a protected
method of `CompatBlockEntity`) on the client.

From any cell of an HBM multiblock, `com.hbm.blocks.multiblock.MultiblockSurface.coreOfAny(level, pos)` finds the core.

Two client calls depend on GemRender or another mod: `client.DynamicLights.register(provider)` adds point and spot lights,
but only while `DynamicLights.shading()` is true (GemRender present, no shader pack), so keep a fallback;
`render.BodyAnimations.animates(entity)` is true when a mod such as Mo' Bends poses the player itself, so armour drops its
own crouch offsets.

## Network payloads

A payload is declared once, in `declare()`, and Golem Core registers it with every loader's networking.

```java title="ntmprobe: ProbeNet.java (shortened)"
public record Ping(int value) implements GolemPayload {
    @Override
    public Identifier id() {
        return CODEC.id();
    }
}

public static final GolemCodec<Ping> CODEC = GolemCodec.of(Ping.class, Ids.of(ProbeEntry.MOD_ID, "ping"),
        (payload, buf) -> buf.writeVarInt(payload.value()), buf -> new Ping(buf.readVarInt()));

public static void init() {               // from declare()
    GolemNetwork.declarePlayToClient(CODEC);
}

public static void initClient() {         // from client set-up
    GolemNetwork.registerPlayToClient(CODEC, (payload, context) -> lastPing = payload.value());
}

public static boolean send(ServerPlayer player, int value) {
    if (!GolemNetwork.canSendToPlayer(player, CODEC)) return false;
    GolemNetwork.sendToPlayer(player, CODEC, new Ping(value));
    return true;
}
```

| `dev.golem.core.net.GolemNetwork` | Does |
|---|---|
| `declarePlayToClient(codec)` | declares a server-to-client payload (common code, `declare()`) |
| `registerPlayToClient(codec, (payload, context) -> ...)` | its client handler, on the client thread; `context` has `level()` and `player()` |
| `registerPlayToServer(codec, (payload, player) -> ...)` | a client-to-server payload and its server handler, on the server thread (common code, `declare()`) |
| `sendToPlayer(player, codec, payload)` | sends to one player; never throws when the player's client lacks the channel |
| `sendToTracking(level, pos, codec, payload)` | sends to every player tracking the chunk at `pos` |
| `sendToServer(codec, payload)` | sends from the client |
| `canSendToPlayer(player, codec)` | whether the player's client has the channel |

`GolemCodec.of(type, id, encoder, decoder)` uses a plain `FriendlyByteBuf`; `GolemCodec.ofRegistry(...)` the
registry-aware buffer (plain below 1.20.5), for payloads that write item stacks or components. Off-thread variants
(`declarePlayToClientOffThread`, `registerPlayToClientOffThread`, `registerPlayToServerOffThread`) run the handler on
the network thread and give it the payload only (on the server, also the sender's UUID). Declare and register a payload
with the same variant. Keep a payload's id stable once released.

## Commands

Register server commands with `dev.golem.core.command.CompatCommands.server(dispatcher -> ...)` from `declare()`, and
gate them with `dev.golem.core.command.Permissions` (`gamemasters()`, `level(int)`), which works on every node. Client
commands use `CompatCommands.client(...)`.

## Config files

HBM reads `hbm.cfg` with a 1.7-format `com.hbm.config.Configuration`, and an addon can use the same class for its own
file. NTM: Space reads `config/ntmspace.cfg` this way:

```java title="com/ntmspace/config/SpaceConfig.java (shortened)"
public static boolean showOreLocations = true;

public static void load() {
    Configuration config = new Configuration(ConfigFiles.configDir().resolve("ntmspace.cfg"));
    config.load();
    showOreLocations = CommonConfig.createConfigBool(config, CommonConfig.CATEGORY_GENERAL, "1.93_showOreLocations",
            "Should ores indicate which planets they can be found on.", true);
    config.save();
}
```

- `com.hbm.config.CommonConfig` has `createConfigBool`, `createConfigInt`, `createConfigDouble`, `createConfigString`,
  `createConfigIntList` and `createConfigStringList`, each `(config, category, key, comment, default)`.
- `save()` writes every key that is missing at its default, so the file appears on first start.
- `dev.golem.core.platform.ConfigFiles.configDir()` is the game's config folder on every loader, available from mod
  construction on both sides. Call `load()` from `declare()`.
- The file is read on each side separately and nothing syncs it: a value a client must agree with the server on has to
  travel in a payload.

## Dejson: what to declare and what to author

Dejson is for uniform boilerplate only: simple blocks and items, their loot and tags, and crafting and smelting recipes
(see [Recipes and data](../recipes-and-data/)). Hand-tuned JSON stays an authored file under `src/main/resources`: custom
`elements` geometry, `display` transforms, one-off OBJ item definitions, dimensions and worldgen. The chain only points
at such a file (`Presets.statesOnly(...)`, `.icon(d -> d.shares("ns:item/x"))`).

Two lists in `gradle/` tell the build which is which:

```text title="gradle/dejson-classes.txt"
# Classes whose static declarations Dejson collects, one per line, in initialisation order.
com.ntmspace.registry.SpaceBlocks
com.ntmspace.registry.DunaBlocks
com.ntmspace.recipe.SpaceCraftingRecipes
```

```text title="gradle/dejson-authored.txt"
# Authored JSON under Dejson-owned folders: exact paths, or a folder ending in a slash.
data/ntmspace/dimension/
data/ntmspace/dimension_type/
data/ntmspace/worldgen/
assets/ntmspace/blockstates/vinyl_vine.json
assets/ntmspace/models/block/vinyl_vine.json
```

- Every class with chain declarations must be listed in `dejson-classes.txt`. Dejson initialises each one and calls its
  static `declare()` if it has one.
- Every authored file in a Dejson-owned folder must be listed in `dejson-authored.txt`. The owned folders, in any
  namespace: `assets/*/items`, `models`, `blockstates`, `equipment`, `atlases`, and `data/*/tags`, `loot_table`,
  `recipe`, `advancement`, `damage_type`, `worldgen`, `data_maps`, `jukebox_song`, `neoforge/biome_modifier`. A
  hand-written machine recipe in `data/<ns>/recipe/` counts too. Other data folders (`value_maps`, `fluid_property`,
  `recipe_removals`, `dimension`, `structure`, ...) are not owned. The `dejsonOwnership` task fails the
  build on an unlisted authored file, and on a listed path that no longer exists.
- An authored file at a declared path must say the same as the declaration, or the build stops with `N declaration(s)
  disagree with the file they stand in for:`, followed by each path, what the chain declared and what the file says.
  It usually means a chain declares a model, blockstate, loot table or recipe (`.transform(...)`, `.loot(...)`,
  `.icon(...)`) that also exists as a hand-written file under `src/main/resources`. Keep one: delete the file to let the
  declaration write it, or delete the declaration and list the file in `dejson-authored.txt`. A Blockbench model is
  always the second case: declare the block with `Presets.statesOnly(Variants.simple())` (or another `Variants`
  dispatch), which writes only the blockstate and points it at your file. A texture Dejson writes
  reports `PNG pixels differ` or `PNG dimensions differ` the same way.
- `golem.build.dejson.unownedFolders` in `gradle.properties` leaves folders that hold no models (exported animations)
  out of the ownership check.
- Run `:26.1-neoforge:dejsonVerify` after declaring: it is the check that every declared texture exists.

## The plain-JVM rule

Dejson runs your listed classes' static initialisers in a plain JVM, with Minecraft on the classpath but **never
bootstrapped**. 26.1 is lenient here; 1.20.1 is not. In a listed class, a static initialiser must not:

- create a `ResourceKey` or name `Registries.X` (use the typed register factories),
- read a registry or call `get()`/`getId()` on a handle,
- touch a `SoundType` constant or build an `Item.Properties`.

Keep all of that inside the factory and properties lambdas, which registration only stores. `SoundType.STONE` inside
`p -> p.sound(SoundType.STONE)` is fine. For lazy values Golem Core offers `GolemComponent.of(ns, name, () -> CODEC)` and
`ToolTier.of(..., () -> repairTag)`.
