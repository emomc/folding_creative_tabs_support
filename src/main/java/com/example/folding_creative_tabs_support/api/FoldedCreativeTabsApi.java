package com.example.folding_creative_tabs_support.api;

import com.example.folding_creative_tabs_support.impl.FoldedCreativeTabRegistry;
import java.util.Arrays;
import java.util.List;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTab;

public final class FoldedCreativeTabsApi {
    private FoldedCreativeTabsApi() {
    }

    @SafeVarargs
    public static void register(
        Identifier groupId,
        ResourceKey<CreativeModeTab> anchorTab,
        ResourceKey<CreativeModeTab>... childTabs
    ) {
        register(groupId, anchorTab, Arrays.asList(childTabs));
    }

    public static void register(
        Identifier groupId,
        ResourceKey<CreativeModeTab> anchorTab,
        List<ResourceKey<CreativeModeTab>> childTabs
    ) {
        FoldedCreativeTabRegistry.register(groupId, anchorTab, childTabs);
    }
}
