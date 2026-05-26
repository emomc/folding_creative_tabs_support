package com.example.folding_creative_tabs_support.mixin;

import com.example.folding_creative_tabs_support.impl.FoldedCreativeTabRegistry;
import com.example.folding_creative_tabs_support.impl.FoldedCreativeTabRegistry.ResolvedGroup;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.gui.CreativeTabsScreenPage;
import net.neoforged.neoforge.common.CreativeModeTabRegistry;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(CreativeModeInventoryScreen.class)
public abstract class CreativeModeInventoryScreenMixin extends AbstractContainerScreen<CreativeModeInventoryScreen.ItemPickerMenu> {
    @Unique
    private static final int FCTS_TAB_WIDTH = 26;
    @Unique
    private static final int FCTS_TAB_HEIGHT = 32;
    @Unique
    private static final int FCTS_TAB_GAP = 2;
    @Unique
    private static final int FCTS_POPUP_PADDING = 3;
    @Unique
    private static final long FCTS_CLOSE_DELAY_MS = 250L;

    @Shadow
    private static CreativeModeTab selectedTab;

    @Shadow
    private List<CreativeTabsScreenPage> pages;

    @Shadow
    private CreativeTabsScreenPage currentPage;

    @Unique
    private @Nullable CreativeModeTab fcts$hiddenSelectedBeforeInit;
    @Unique
    private @Nullable ResolvedGroup fcts$activeGroup;
    @Unique
    private long fcts$activeGroupCloseAt;
    @Unique
    private List<FctsTabButton> fcts$lastButtons = List.of();
    @Unique
    private @Nullable FctsRect fcts$lastPopupBounds;
    @Unique
    private @Nullable FctsTabButton fcts$hoveredButton;
    @Unique
    private int fcts$lastMouseX;
    @Unique
    private int fcts$lastMouseY;

    private CreativeModeInventoryScreenMixin(
        CreativeModeInventoryScreen.ItemPickerMenu menu,
        Inventory playerInventory,
        Component title,
        int imageWidth,
        int imageHeight
    ) {
        super(menu, playerInventory, title, imageWidth, imageHeight);
    }

    @Shadow
    private void selectTab(CreativeModeTab tab) {
    }

    @Shadow
    public abstract void setCurrentPage(CreativeTabsScreenPage currentPage);

    @Shadow
    protected abstract boolean checkTabClicked(CreativeModeTab tab, double xm, double ym);

    @Shadow
    private int getTabX(CreativeModeTab tab) {
        return 0;
    }

    @Shadow
    private int getTabY(CreativeModeTab tab) {
        return 0;
    }

    @Redirect(
        method = "init",
        at = @At(value = "INVOKE", target = "Lnet/neoforged/neoforge/common/CreativeModeTabRegistry;getSortedCreativeModeTabs()Ljava/util/List;")
    )
    private List<CreativeModeTab> fcts$hideFoldedChildrenInNativeTabs() {
        return FoldedCreativeTabRegistry.visibleTabs(CreativeModeTabRegistry.getSortedCreativeModeTabs());
    }

    @Inject(method = "init", at = @At("HEAD"))
    private void fcts$rememberHiddenSelection(CallbackInfo ci) {
        this.fcts$hiddenSelectedBeforeInit = FoldedCreativeTabRegistry.isHidden(selectedTab) ? selectedTab : null;
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void fcts$restoreHiddenSelection(CallbackInfo ci) {
        if (this.fcts$hiddenSelectedBeforeInit == null) {
            return;
        }

        ResolvedGroup group = FoldedCreativeTabRegistry.groupForHiddenTab(this.fcts$hiddenSelectedBeforeInit);
        if (group == null) {
            this.fcts$hiddenSelectedBeforeInit = null;
            return;
        }

        this.fcts$setPageContaining(group.anchorTab());
        this.selectTab(this.fcts$hiddenSelectedBeforeInit);
        this.fcts$hiddenSelectedBeforeInit = null;
    }

    @Inject(method = "extractRenderState", at = @At("HEAD"))
    private void fcts$prepareFoldedTabPopup(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        this.fcts$lastMouseX = mouseX;
        this.fcts$lastMouseY = mouseY;
        ResolvedGroup group = this.fcts$updateActiveGroup(mouseX, mouseY);
        if (group == null || group.childTabs().isEmpty()) {
            this.fcts$lastButtons = List.of();
            this.fcts$lastPopupBounds = null;
            this.fcts$hoveredButton = null;
            return;
        }

        FctsLayout layout = this.fcts$layout(group, graphics.guiWidth(), graphics.guiHeight());
        this.fcts$lastButtons = layout.buttons();
        this.fcts$lastPopupBounds = layout.bounds();
        this.fcts$hoveredButton = this.fcts$getPopupButtonAt(mouseX, mouseY);
    }

    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void fcts$extractFoldedTabPopup(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        if (this.fcts$lastPopupBounds == null || this.fcts$lastButtons.isEmpty()) {
            return;
        }

        FctsRect bounds = this.fcts$lastPopupBounds;
        graphics.nextStratum();
        graphics.nextStratum();
        graphics.fill(bounds.x() + 2, bounds.y() + 2, bounds.right() + 2, bounds.bottom() + 2, 0x66000000);
        graphics.fill(bounds.x(), bounds.y(), bounds.right(), bounds.bottom(), 0xF7FFFFFF);
        graphics.outline(bounds.x(), bounds.y(), bounds.width(), bounds.height(), 0xFFFFFFFF);
        graphics.outline(bounds.x() + 1, bounds.y() + 1, bounds.width() - 2, bounds.height() - 2, 0xFF747474);
        graphics.fill(bounds.x() + 2, bounds.y() + 2, bounds.right() - 2, bounds.y() + 3, 0xFFFFFFFF);

        for (FctsTabButton button : this.fcts$lastButtons) {
            boolean hovered = button.contains(mouseX, mouseY);
            boolean selected = button.tab() == selectedTab;

            this.fcts$drawButton(graphics, button, hovered, selected);
            graphics.item(button.tab().getIconItem(), button.x() + 5, button.y() + 8);

            if (hovered) {
                graphics.requestCursor(CursorTypes.POINTING_HAND);
            }
        }

        if (this.fcts$hoveredButton != null) {
            this.fcts$drawLabel(graphics, bounds, this.fcts$hoveredButton);
        }
    }

    @Inject(method = "getTooltipFromContainerItem", at = @At("HEAD"), cancellable = true)
    private void fcts$suppressItemTooltipUnderPopup(ItemStack itemStack, CallbackInfoReturnable<List<Component>> cir) {
        if (this.fcts$lastPopupBounds != null && this.fcts$lastPopupBounds.contains(this.fcts$lastMouseX, this.fcts$lastMouseY)) {
            cir.setReturnValue(Collections.emptyList());
        }
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void fcts$clickFoldedTab(MouseButtonEvent event, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
        if (event.button() != 0) {
            return;
        }

        CreativeModeTab clickedTab = this.fcts$getPopupTabAt(event.x(), event.y());
        if (clickedTab == null) {
            return;
        }

        ResolvedGroup group = FoldedCreativeTabRegistry.groupForHiddenTab(clickedTab);
        if (group != null) {
            this.fcts$setPageContaining(group.anchorTab());
        }
        this.selectTab(clickedTab);
        this.fcts$activeGroup = group;
        this.fcts$activeGroupCloseAt = System.currentTimeMillis() + FCTS_CLOSE_DELAY_MS;
        cir.setReturnValue(true);
    }

    @Inject(method = "mouseReleased", at = @At("HEAD"), cancellable = true)
    private void fcts$releaseFoldedTab(MouseButtonEvent event, CallbackInfoReturnable<Boolean> cir) {
        if (event.button() == 0 && this.fcts$getPopupTabAt(event.x(), event.y()) != null) {
            cir.setReturnValue(true);
        }
    }

    @Unique
    private @Nullable ResolvedGroup fcts$updateActiveGroup(int mouseX, int mouseY) {
        for (CreativeModeTab tab : this.currentPage.getVisibleTabs()) {
            ResolvedGroup hoveredGroup = FoldedCreativeTabRegistry.groupForAnchor(tab);
            if (hoveredGroup != null && this.checkTabClicked(tab, mouseX - this.leftPos, mouseY - this.topPos)) {
                this.fcts$activeGroup = hoveredGroup;
                this.fcts$activeGroupCloseAt = Long.MAX_VALUE;
                return hoveredGroup;
            }
        }

        if (this.fcts$activeGroup == null) {
            ResolvedGroup selectedHiddenGroup = FoldedCreativeTabRegistry.groupForHiddenTab(selectedTab);
            if (selectedHiddenGroup != null && this.fcts$isMouseInLastPopup(mouseX, mouseY)) {
                this.fcts$activeGroup = selectedHiddenGroup;
                this.fcts$activeGroupCloseAt = Long.MAX_VALUE;
                return selectedHiddenGroup;
            }
            return null;
        }

        if (this.fcts$isMouseInLastPopup(mouseX, mouseY)) {
            this.fcts$activeGroupCloseAt = Long.MAX_VALUE;
            return this.fcts$activeGroup;
        }

        if (this.fcts$activeGroupCloseAt == Long.MAX_VALUE) {
            this.fcts$activeGroupCloseAt = System.currentTimeMillis() + FCTS_CLOSE_DELAY_MS;
            return this.fcts$activeGroup;
        }

        if (System.currentTimeMillis() <= this.fcts$activeGroupCloseAt) {
            return this.fcts$activeGroup;
        }

        this.fcts$activeGroup = null;
        this.fcts$lastButtons = List.of();
        this.fcts$lastPopupBounds = null;
        this.fcts$hoveredButton = null;
        return null;
    }

    @Unique
    private boolean fcts$isMouseInLastPopup(double mouseX, double mouseY) {
        return this.fcts$lastPopupBounds != null && this.fcts$lastPopupBounds.contains(mouseX, mouseY);
    }

    @Unique
    private @Nullable CreativeModeTab fcts$getPopupTabAt(double mouseX, double mouseY) {
        FctsTabButton button = this.fcts$getPopupButtonAt(mouseX, mouseY);
        return button == null ? null : button.tab();
    }

    @Unique
    private @Nullable FctsTabButton fcts$getPopupButtonAt(double mouseX, double mouseY) {
        if (!this.fcts$isMouseInLastPopup(mouseX, mouseY)) {
            return null;
        }
        for (FctsTabButton button : this.fcts$lastButtons) {
            if (button.contains(mouseX, mouseY)) {
                return button;
            }
        }
        return null;
    }

    @Unique
    private FctsLayout fcts$layout(ResolvedGroup group, int guiWidth, int guiHeight) {
        int anchorX = this.leftPos + this.getTabX(group.anchorTab());
        int anchorY = this.topPos + this.getTabY(group.anchorTab());
        int maxWidth = Math.max(FCTS_TAB_WIDTH + FCTS_POPUP_PADDING * 2, guiWidth - 8);
        int maxColumns = Math.max(1, (maxWidth - FCTS_POPUP_PADDING * 2 + FCTS_TAB_GAP) / (FCTS_TAB_WIDTH + FCTS_TAB_GAP));
        int columns = Math.min(group.childTabs().size(), maxColumns);
        int rows = (int)Math.ceil((double)group.childTabs().size() / columns);
        int width = FCTS_POPUP_PADDING * 2 + columns * FCTS_TAB_WIDTH + (columns - 1) * FCTS_TAB_GAP;
        int height = FCTS_POPUP_PADDING * 2 + rows * FCTS_TAB_HEIGHT + (rows - 1) * FCTS_TAB_GAP;
        int x = fcts$clamp(anchorX + FCTS_TAB_WIDTH / 2 - width / 2, 4, Math.max(4, guiWidth - width - 4));
        int y = anchorY - height - 4;
        if (y < 4) {
            y = anchorY + FCTS_TAB_HEIGHT + 4;
        }
        y = fcts$clamp(y, 4, Math.max(4, guiHeight - height - 4));

        List<FctsTabButton> buttons = new ArrayList<>(group.childTabs().size());
        for (int index = 0; index < group.childTabs().size(); index++) {
            int column = index % columns;
            int row = index / columns;
            int buttonX = x + FCTS_POPUP_PADDING + column * (FCTS_TAB_WIDTH + FCTS_TAB_GAP);
            int buttonY = y + FCTS_POPUP_PADDING + row * (FCTS_TAB_HEIGHT + FCTS_TAB_GAP);
            buttons.add(new FctsTabButton(group.childTabs().get(index), buttonX, buttonY));
        }

        return new FctsLayout(new FctsRect(x, y, width, height), List.copyOf(buttons));
    }

    @Unique
    private void fcts$drawButton(GuiGraphicsExtractor graphics, FctsTabButton button, boolean hovered, boolean selected) {
        int fill = selected ? 0xFFFFF0B8 : hovered ? 0xFFFFFFFF : 0xFFE9E9E9;
        int outer = selected ? 0xFFFFC84A : hovered ? 0xFFFFFFFF : 0xFFFFFFFF;
        int inner = selected ? 0xFFE2A51C : hovered ? 0xFF8A8A8A : 0xFF9A9A9A;

        graphics.fill(button.x() + 1, button.y() + 1, button.right() + 1, button.bottom() + 1, 0x55000000);
        graphics.fill(button.x(), button.y(), button.right(), button.bottom(), fill);
        graphics.outline(button.x(), button.y(), FCTS_TAB_WIDTH, FCTS_TAB_HEIGHT, outer);
        graphics.outline(button.x() + 1, button.y() + 1, FCTS_TAB_WIDTH - 2, FCTS_TAB_HEIGHT - 2, inner);
        graphics.fill(button.x() + 2, button.y() + 2, button.right() - 2, button.y() + 3, 0xAAFFFFFF);
        graphics.fill(button.x() + 2, button.bottom() - 3, button.right() - 2, button.bottom() - 2, 0x22000000);

        if (selected) {
            graphics.outline(button.x() + 3, button.y() + 3, FCTS_TAB_WIDTH - 6, FCTS_TAB_HEIGHT - 6, 0xFFFFD96A);
        }
    }

    @Unique
    private void fcts$drawLabel(GuiGraphicsExtractor graphics, FctsRect popupBounds, FctsTabButton button) {
        Component label = button.tab().getDisplayName();
        int textWidth = this.font.width(label);
        int labelWidth = textWidth + 10;
        int labelHeight = 15;
        int labelX = fcts$clamp(button.x() + FCTS_TAB_WIDTH / 2 - labelWidth / 2, 4, Math.max(4, graphics.guiWidth() - labelWidth - 4));
        int labelY = popupBounds.y() - labelHeight - 4;
        if (labelY < 4) {
            labelY = popupBounds.bottom() + 4;
        }
        labelY = fcts$clamp(labelY, 4, Math.max(4, graphics.guiHeight() - labelHeight - 4));

        graphics.fill(labelX + 1, labelY + 1, labelX + labelWidth + 1, labelY + labelHeight + 1, 0x55000000);
        graphics.fill(labelX, labelY, labelX + labelWidth, labelY + labelHeight, 0xFAFFFFFF);
        graphics.outline(labelX, labelY, labelWidth, labelHeight, 0xFFFFFFFF);
        graphics.outline(labelX + 1, labelY + 1, labelWidth - 2, labelHeight - 2, 0xFF808080);
        graphics.fill(labelX + 3, labelY + labelHeight - 3, labelX + labelWidth - 3, labelY + labelHeight - 2, 0xFFFFC84A);
        graphics.text(this.font, label, labelX + 5, labelY + 3, 0xFF303030, false);
    }

    @Unique
    private void fcts$setPageContaining(CreativeModeTab tab) {
        for (CreativeTabsScreenPage page : this.pages) {
            if (page.getVisibleTabs().contains(tab)) {
                this.setCurrentPage(page);
                return;
            }
        }
    }

    @Unique
    private static int fcts$clamp(int value, int min, int max) {
        return Math.max(min, Math.min(value, max));
    }

    @Unique
    private record FctsLayout(FctsRect bounds, List<FctsTabButton> buttons) {
    }

    @Unique
    private record FctsRect(int x, int y, int width, int height) {
        private int right() {
            return this.x + this.width;
        }

        private int bottom() {
            return this.y + this.height;
        }

        private boolean contains(double mouseX, double mouseY) {
            return mouseX >= this.x && mouseX < this.right() && mouseY >= this.y && mouseY < this.bottom();
        }
    }

    @Unique
    private record FctsTabButton(CreativeModeTab tab, int x, int y) {
        private int right() {
            return this.x + FCTS_TAB_WIDTH;
        }

        private int bottom() {
            return this.y + FCTS_TAB_HEIGHT;
        }

        private boolean contains(double mouseX, double mouseY) {
            return mouseX >= this.x && mouseX < this.right() && mouseY >= this.y && mouseY < this.bottom();
        }
    }
}
