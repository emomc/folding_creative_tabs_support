package com.example.folding_creative_tabs_support.impl;

import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTab;
import net.neoforged.neoforge.common.CreativeModeTabRegistry;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

public final class FoldedCreativeTabRegistry {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Map<Identifier, Registration> REGISTRATIONS = new LinkedHashMap<>();
    private static final Map<ResourceKey<CreativeModeTab>, Identifier> CHILD_TO_GROUP = new HashMap<>();
    private static final Map<ResourceKey<CreativeModeTab>, Identifier> ANCHOR_TO_GROUP = new HashMap<>();
    private static final Set<String> WARNED_RESOLUTION_MESSAGES = new HashSet<>();
    private static ResolvedState resolvedState = ResolvedState.EMPTY;

    private FoldedCreativeTabRegistry() {
    }

    public static synchronized void register(
        Identifier groupId,
        ResourceKey<CreativeModeTab> anchorTab,
        List<ResourceKey<CreativeModeTab>> childTabs
    ) {
        Objects.requireNonNull(groupId, "groupId");
        Objects.requireNonNull(anchorTab, "anchorTab");
        Objects.requireNonNull(childTabs, "childTabs");

        if (REGISTRATIONS.containsKey(groupId)) {
            LOGGER.warn("Folded creative tab group {} is already registered; ignoring duplicate registration", groupId);
            return;
        }

        Identifier existingAnchorGroup = ANCHOR_TO_GROUP.putIfAbsent(anchorTab, groupId);
        if (existingAnchorGroup != null) {
            LOGGER.warn("Creative tab {} is already used as anchor for folded group {}; ignoring group {}", anchorTab.identifier(), existingAnchorGroup, groupId);
            return;
        }

        List<ResourceKey<CreativeModeTab>> acceptedChildren = new ArrayList<>();
        Set<ResourceKey<CreativeModeTab>> uniqueChildren = new LinkedHashSet<>();
        for (ResourceKey<CreativeModeTab> childTab : childTabs) {
            Objects.requireNonNull(childTab, "childTabs contains null");
            if (childTab.equals(anchorTab)) {
                continue;
            }
            if (!uniqueChildren.add(childTab)) {
                LOGGER.warn("Creative tab {} was registered twice inside folded group {}; keeping the first entry", childTab.identifier(), groupId);
                continue;
            }

            Identifier existingGroup = CHILD_TO_GROUP.putIfAbsent(childTab, groupId);
            if (existingGroup != null) {
                LOGGER.warn("Creative tab {} is already folded by group {}; ignoring it in group {}", childTab.identifier(), existingGroup, groupId);
                continue;
            }
            acceptedChildren.add(childTab);
        }

        REGISTRATIONS.put(groupId, new Registration(groupId, anchorTab, List.copyOf(acceptedChildren)));
        resolvedState = ResolvedState.EMPTY;
    }

    public static synchronized List<CreativeModeTab> visibleTabs(List<CreativeModeTab> sortedTabs) {
        ResolvedState state = resolve(sortedTabs);
        if (state.hiddenTabs.isEmpty()) {
            return sortedTabs;
        }

        List<CreativeModeTab> visibleTabs = new ArrayList<>(sortedTabs.size());
        for (CreativeModeTab tab : sortedTabs) {
            if (!state.hiddenTabs.contains(tab)) {
                visibleTabs.add(tab);
            }
        }
        return visibleTabs;
    }

    public static synchronized @Nullable ResolvedGroup groupForAnchor(CreativeModeTab anchorTab) {
        return resolvedState.groupsByAnchor.get(anchorTab);
    }

    public static synchronized @Nullable ResolvedGroup groupForHiddenTab(CreativeModeTab hiddenTab) {
        return resolvedState.groupsByHiddenTab.get(hiddenTab);
    }

    public static synchronized boolean isHidden(CreativeModeTab tab) {
        return resolvedState.hiddenTabs.contains(tab);
    }

    private static ResolvedState resolve(List<CreativeModeTab> sortedTabs) {
        Map<CreativeModeTab, ResolvedGroup> groupsByAnchor = new HashMap<>();
        Map<CreativeModeTab, ResolvedGroup> groupsByHiddenTab = new HashMap<>();
        Set<CreativeModeTab> hiddenTabs = new HashSet<>();
        Set<CreativeModeTab> sortedSet = new HashSet<>(sortedTabs);

        for (Registration registration : REGISTRATIONS.values()) {
            CreativeModeTab anchor = CreativeModeTabRegistry.getTab(registration.anchorTab().identifier());
            if (anchor == null) {
                warnOnce("Missing folded creative tab anchor " + registration.anchorTab().identifier() + " for group " + registration.groupId());
                continue;
            }
            if (!sortedSet.contains(anchor)) {
                warnOnce("Folded creative tab anchor " + registration.anchorTab().identifier() + " is not in the sorted tab list for group " + registration.groupId());
                continue;
            }
            if (!anchor.hasAnyItems()) {
                warnOnce("Folded creative tab anchor " + registration.anchorTab().identifier() + " has no items for group " + registration.groupId());
                continue;
            }

            List<CreativeModeTab> children = new ArrayList<>();
            for (ResourceKey<CreativeModeTab> childKey : registration.childTabs()) {
                CreativeModeTab child = CreativeModeTabRegistry.getTab(childKey.identifier());
                if (child == null) {
                    warnOnce("Missing folded creative tab child " + childKey.identifier() + " for group " + registration.groupId());
                    continue;
                }
                if (!sortedSet.contains(child)) {
                    warnOnce("Folded creative tab child " + childKey.identifier() + " is not in the sorted tab list for group " + registration.groupId());
                    continue;
                }
                if (!child.hasAnyItems()) {
                    warnOnce("Folded creative tab child " + childKey.identifier() + " has no items for group " + registration.groupId());
                    continue;
                }
                children.add(child);
            }

            if (children.isEmpty()) {
                continue;
            }

            ResolvedGroup group = new ResolvedGroup(registration.groupId(), anchor, List.copyOf(children));
            groupsByAnchor.put(anchor, group);
            for (CreativeModeTab child : children) {
                hiddenTabs.add(child);
                groupsByHiddenTab.put(child, group);
            }
        }

        resolvedState = new ResolvedState(
            Collections.unmodifiableMap(groupsByAnchor),
            Collections.unmodifiableMap(groupsByHiddenTab),
            Collections.unmodifiableSet(hiddenTabs)
        );
        return resolvedState;
    }

    private static void warnOnce(String message) {
        if (WARNED_RESOLUTION_MESSAGES.add(message)) {
            LOGGER.warn(message);
        }
    }

    private record Registration(
        Identifier groupId,
        ResourceKey<CreativeModeTab> anchorTab,
        List<ResourceKey<CreativeModeTab>> childTabs
    ) {
    }

    private record ResolvedState(
        Map<CreativeModeTab, ResolvedGroup> groupsByAnchor,
        Map<CreativeModeTab, ResolvedGroup> groupsByHiddenTab,
        Set<CreativeModeTab> hiddenTabs
    ) {
        private static final ResolvedState EMPTY = new ResolvedState(Map.of(), Map.of(), Set.of());
    }

    public record ResolvedGroup(Identifier groupId, CreativeModeTab anchorTab, List<CreativeModeTab> childTabs) {
    }
}
