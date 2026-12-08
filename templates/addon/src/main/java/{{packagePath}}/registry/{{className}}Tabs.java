package {{package}}.registry;

import {{package}}.{{className}};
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

public final class {{className}}Tabs {

    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(() -> Registries.CREATIVE_MODE_TAB, {{className}}.MOD_ID);

    private static final List<RegistryObject<? extends Item>> MAIN_ITEMS = new ArrayList<>();
    /** The tab as a chain sees it: {@code .tab({{className}}Tabs.MAIN)} adds the item to this tab's list. */
    public static final TabTarget MAIN = item -> MAIN_ITEMS.add(item);

    public static final RegistryObject<CreativeModeTab> MAIN_TAB = TABS.register("main", () ->
            CreativeModeTab.builder(CreativeModeTab.Row.TOP, 0)
                    .title(Component.translatable("itemGroup.{{modId}}.main"))
                    .icon(() -> new ItemStack({{className}}Blocks.EXAMPLE_BLOCK_ITEM.get()))
                    .build());

    private {{className}}Tabs() {}

    // The key is asked for here, not at class load: 1.20.1 cannot create one in Dejson's plain JVM.
    public static void init() {
        Tabs.modifyEntries(MAIN_TAB.getKey(), entries -> {
            for (var item : MAIN_ITEMS) entries.accept(new ItemStack(item.get()));
        });
    }
}
