package org.itzmr.nebulavisuals.mixin.client;

import me.itzmr.nebulavisuals.module.ModuleManager;
import me.itzmr.nebulavisuals.module.utilities.MouseTweaksModule;
import me.itzmr.nebulavisuals.render.engine2d.AnimatedScreenAccess;
import me.itzmr.nebulavisuals.render.engine2d.CreativeScrollAccess;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.CreativeInventoryScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Применяет масштаб открытия к {@code HandledScreen#drawBackground},
 * синхронный сдвиг и {@code scissor}-обрезку для креативного инвентаря,
 * а также механику {@code Mouse Tweaks} (RMB Drag, Shift+LMB Drag и перенос колёсиком мыши).
 */
@Mixin(HandledScreen.class)
public abstract class HandledScreenMixin {
    @Shadow @Final protected ScreenHandler handler;
    @Shadow protected int x;
    @Shadow protected int y;
    @Shadow protected Slot focusedSlot;

    @Shadow protected abstract Slot getSlotAt(double x, double y);
    @Shadow protected abstract void onMouseClick(Slot slot, int slotId, int button, SlotActionType actionType);

    @Unique private boolean nebulavisuals$pushedBgScale = false;
    @Unique private boolean nebulavisuals$pushedSlotTransform = false;
    @Unique private boolean nebulavisuals$pushedHighlightTransform = false;

    // Mouse Tweaks drag state
    @Unique private int nebulavisuals$mtActiveButton = -1;
    @Unique private Slot nebulavisuals$mtLastSlot = null;

    @Inject(method = "close", at = @At("HEAD"), cancellable = true)
    private void nebulavisuals$preventDuplicateClosePacket(CallbackInfo ci) {
        if ((Object) this instanceof AnimatedScreenAccess access && access.nebulavisuals$isClosing()) {
            ci.cancel();
        }
    }

    @Inject(
            method = "renderBackground",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/screen/ingame/HandledScreen;drawBackground(Lnet/minecraft/client/gui/DrawContext;FII)V"
            )
    )
    private void nebulavisuals$pushContainerBgScale(DrawContext context, int mouseX, int mouseY, float deltaTicks, CallbackInfo ci) {
        this.nebulavisuals$pushedBgScale = false;
        if (!((Object) this instanceof AnimatedScreenAccess access) || !access.nebulavisuals$isScaleActive()) {
            return;
        }
        Screen screen = (Screen) (Object) this;
        float scale = access.nebulavisuals$getScale();
        float centerX = screen.width / 2.0f;
        float centerY = screen.height / 2.0f;
        context.getMatrices().pushMatrix();
        context.getMatrices().translate(centerX, centerY);
        context.getMatrices().scale(scale, scale);
        context.getMatrices().translate(-centerX, -centerY);
        this.nebulavisuals$pushedBgScale = true;
    }

    @Inject(
            method = "renderBackground",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/screen/ingame/HandledScreen;drawBackground(Lnet/minecraft/client/gui/DrawContext;FII)V",
                    shift = At.Shift.AFTER
            )
    )
    private void nebulavisuals$popContainerBgScale(DrawContext context, int mouseX, int mouseY, float deltaTicks, CallbackInfo ci) {
        if (this.nebulavisuals$pushedBgScale) {
            context.getMatrices().popMatrix();
            this.nebulavisuals$pushedBgScale = false;
        }
    }

    @Inject(method = "drawSlot", at = @At("HEAD"))
    private void nebulavisuals$pushCreativeSlotOffset(DrawContext context, Slot slot, int mouseX, int mouseY, CallbackInfo ci) {
        this.nebulavisuals$pushedSlotTransform = false;
        if (!((Object) this instanceof CreativeScrollAccess scrollAccess)) {
            return;
        }
        if (!scrollAccess.nebulavisuals$isCreativeScrollTransformActive()
                || !scrollAccess.nebulavisuals$isCreativeGridSlot(slot)) {
            return;
        }
        context.enableScissor(8, 17, 170, 107);
        context.getMatrices().pushMatrix();
        context.getMatrices().translate(0.0f, scrollAccess.nebulavisuals$getSlotYOffset());
        this.nebulavisuals$pushedSlotTransform = true;
    }

    @Inject(method = "drawSlot", at = @At("RETURN"))
    private void nebulavisuals$popCreativeSlotOffset(DrawContext context, Slot slot, int mouseX, int mouseY, CallbackInfo ci) {
        if ((Object) this instanceof CreativeScrollAccess scrollAccess && scrollAccess.nebulavisuals$shouldFadeSlot(slot)) {
            float alpha = 1.0f - MathHelper.clamp(scrollAccess.nebulavisuals$getTabFadeAlpha(), 0.0f, 1.0f);
            int a = MathHelper.clamp(Math.round(alpha * 220.0f), 0, 220);
            if (a > 2) {
                context.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, (a << 24) | 0x8B8B8B);
            }
        }
        if (this.nebulavisuals$pushedSlotTransform) {
            context.getMatrices().popMatrix();
            context.disableScissor();
            this.nebulavisuals$pushedSlotTransform = false;
        }
    }

    @Inject(method = "drawSlots", at = @At("TAIL"))
    private void nebulavisuals$drawExtraPeekingRow(DrawContext context, int mouseX, int mouseY, CallbackInfo ci) {
        if ((Object) this instanceof CreativeScrollAccess scrollAccess) {
            scrollAccess.nebulavisuals$renderExtraBottomRow(context);
        }
    }

    @Inject(method = "drawSlotHighlightBack", at = @At("HEAD"))
    private void nebulavisuals$pushHighlightBackOffset(DrawContext context, CallbackInfo ci) {
        this.nebulavisuals$pushFocusedHighlightTransform(context);
    }

    @Inject(method = "drawSlotHighlightBack", at = @At("RETURN"))
    private void nebulavisuals$popHighlightBackOffset(DrawContext context, CallbackInfo ci) {
        this.nebulavisuals$popFocusedHighlightTransform(context);
    }

    @Inject(method = "drawSlotHighlightFront", at = @At("HEAD"))
    private void nebulavisuals$pushHighlightFrontOffset(DrawContext context, CallbackInfo ci) {
        this.nebulavisuals$pushFocusedHighlightTransform(context);
    }

    @Inject(method = "drawSlotHighlightFront", at = @At("RETURN"))
    private void nebulavisuals$popHighlightFrontOffset(DrawContext context, CallbackInfo ci) {
        this.nebulavisuals$popFocusedHighlightTransform(context);
    }

    @Inject(method = "isPointOverSlot", at = @At("HEAD"), cancellable = true)
    private void nebulavisuals$clipCreativeHoverBounds(Slot slot, double pointX, double pointY, CallbackInfoReturnable<Boolean> cir) {
        if (!((Object) this instanceof CreativeScrollAccess scrollAccess)) {
            return;
        }
        if (!scrollAccess.nebulavisuals$isCreativeScrollTransformActive()
                || !scrollAccess.nebulavisuals$isCreativeGridSlot(slot)) {
            return;
        }
        double relX = pointX - this.x;
        double relY = pointY - this.y;
        if (relX < 8.0 || relX >= 170.0 || relY < 17.0 || relY >= 107.0) {
            cir.setReturnValue(false);
        }
    }

    @ModifyVariable(method = "isPointOverSlot", at = @At("HEAD"), argsOnly = true, ordinal = 1)
    private double nebulavisuals$adjustHoverYForCreativeScroll(double pointY, Slot slot) {
        if ((Object) this instanceof CreativeScrollAccess scrollAccess
                && scrollAccess.nebulavisuals$isCreativeScrollTransformActive()
                && scrollAccess.nebulavisuals$isCreativeGridSlot(slot)) {
            return pointY - scrollAccess.nebulavisuals$getSlotYOffset();
        }
        return pointY;
    }

    @Unique
    private void nebulavisuals$pushFocusedHighlightTransform(DrawContext context) {
        this.nebulavisuals$pushedHighlightTransform = false;
        if (!((Object) this instanceof CreativeScrollAccess scrollAccess)) {
            return;
        }
        if (!scrollAccess.nebulavisuals$isCreativeScrollTransformActive()
                || !scrollAccess.nebulavisuals$isCreativeGridSlot(this.focusedSlot)) {
            return;
        }
        context.enableScissor(8, 17, 170, 107);
        context.getMatrices().pushMatrix();
        context.getMatrices().translate(0.0f, scrollAccess.nebulavisuals$getSlotYOffset());
        this.nebulavisuals$pushedHighlightTransform = true;
    }

    @Unique
    private void nebulavisuals$popFocusedHighlightTransform(DrawContext context) {
        if (this.nebulavisuals$pushedHighlightTransform) {
            context.getMatrices().popMatrix();
            context.disableScissor();
            this.nebulavisuals$pushedHighlightTransform = false;
        }
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true, require = 0)
    private void nebulavisuals$mouseTweaksClick(Click click, boolean doubled, CallbackInfoReturnable<Boolean> cir) {
        MouseTweaksModule mt = ModuleManager.getMouseTweaksModule();
        if (mt == null || !mt.isEnabled() || click == null) {
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.player == null || client.interactionManager == null) {
            return;
        }

        int btn = click.button();
        Slot slot = this.getSlotAt(click.x(), click.y());
        boolean isCreative = (Object) this instanceof CreativeInventoryScreen;

        // RMB Drag: сразу начинаем протяжку по 1 предмету, перехватывая стандартный cursorDragSlots
        if (btn == GLFW.GLFW_MOUSE_BUTTON_RIGHT && Boolean.TRUE.equals(mt.rmbDrag.getValue())) {
            ItemStack cursor = this.handler.getCursorStack();
            if (!cursor.isEmpty() && slot != null && this.nebulavisuals$canAcceptOneFromCursor(slot, cursor)) {
                this.nebulavisuals$mtActiveButton = GLFW.GLFW_MOUSE_BUTTON_RIGHT;
                this.nebulavisuals$mtLastSlot = slot;
                this.onMouseClick(slot, slot.id, 1, SlotActionType.PICKUP);
                cir.setReturnValue(true);
                return;
            }
        }

        // Shift + LMB Drag: фиксируем начало протягивания быстрым переносом (в креативе — со слота инвентаря/хотбара)
        if (btn == GLFW.GLFW_MOUSE_BUTTON_LEFT && Boolean.TRUE.equals(mt.lmbShiftDrag.getValue())
                && client.isShiftPressed() && this.handler.getCursorStack().isEmpty()) {
            if (!isCreative || (slot != null && slot.inventory instanceof PlayerInventory)) {
                this.nebulavisuals$mtActiveButton = GLFW.GLFW_MOUSE_BUTTON_LEFT;
                this.nebulavisuals$mtLastSlot = slot;
            }
        }
    }

    @Inject(method = "mouseDragged", at = @At("HEAD"), cancellable = true, require = 0)
    private void nebulavisuals$mouseTweaksDrag(Click click, double offsetX, double offsetY, CallbackInfoReturnable<Boolean> cir) {
        MouseTweaksModule mt = ModuleManager.getMouseTweaksModule();
        if (mt == null || !mt.isEnabled() || click == null || this.nebulavisuals$mtActiveButton == -1) {
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.player == null || client.interactionManager == null) {
            return;
        }

        boolean isCreative = (Object) this instanceof CreativeInventoryScreen;
        Slot slot = this.getSlotAt(click.x(), click.y());
        if (this.nebulavisuals$mtActiveButton == GLFW.GLFW_MOUSE_BUTTON_RIGHT && Boolean.TRUE.equals(mt.rmbDrag.getValue())) {
            ItemStack cursor = this.handler.getCursorStack();
            if (cursor.isEmpty()) {
                this.nebulavisuals$mtActiveButton = -1;
                this.nebulavisuals$mtLastSlot = null;
                return;
            }
            if (slot != this.nebulavisuals$mtLastSlot) {
                this.nebulavisuals$mtLastSlot = slot;
                if (slot != null && this.nebulavisuals$canAcceptOneFromCursor(slot, cursor)) {
                    this.onMouseClick(slot, slot.id, 1, SlotActionType.PICKUP);
                }
            }
            cir.setReturnValue(true);
            return;
        }

        if (this.nebulavisuals$mtActiveButton == GLFW.GLFW_MOUSE_BUTTON_LEFT && Boolean.TRUE.equals(mt.lmbShiftDrag.getValue())) {
            if (!client.isShiftPressed() || !this.handler.getCursorStack().isEmpty()) {
                this.nebulavisuals$mtActiveButton = -1;
                this.nebulavisuals$mtLastSlot = null;
                return;
            }
            if (slot != this.nebulavisuals$mtLastSlot) {
                this.nebulavisuals$mtLastSlot = slot;
                if (slot != null && slot.isEnabled() && slot.hasStack() && slot.canTakeItems(client.player)
                        && (!isCreative || slot.inventory instanceof PlayerInventory)) {
                    this.onMouseClick(slot, slot.id, 0, SlotActionType.QUICK_MOVE);
                }
            }
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "mouseReleased", at = @At("HEAD"), require = 0)
    private void nebulavisuals$mouseTweaksRelease(Click click, CallbackInfoReturnable<Boolean> cir) {
        this.nebulavisuals$mtActiveButton = -1;
        this.nebulavisuals$mtLastSlot = null;
    }

    @Inject(method = "mouseScrolled", at = @At("HEAD"), cancellable = true, require = 0)
    private void nebulavisuals$mouseTweaksScroll(
            double mouseX, double mouseY, double horizontalAmount, double verticalAmount, CallbackInfoReturnable<Boolean> cir) {
        if (Math.abs(verticalAmount) < 1e-4) {
            return;
        }
        MouseTweaksModule mt = ModuleManager.getMouseTweaksModule();
        if (mt == null || !mt.isEnabled() || !Boolean.TRUE.equals(mt.wheelTweaks.getValue())) {
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.player == null || client.interactionManager == null) {
            return;
        }
        if (!this.handler.getCursorStack().isEmpty()) {
            return;
        }

        Slot hovered = this.getSlotAt(mouseX, mouseY);
        if (hovered == null || !hovered.isEnabled() || !hovered.hasStack() || !hovered.canTakeItems(client.player)) {
            return;
        }

        if ((Object) this instanceof CreativeInventoryScreen creative) {
            // Вне вкладки выживания не мешаем скроллу каталога предметов; обрабатываем только слоты хотбара игрока
            if (!(hovered.inventory instanceof PlayerInventory)) {
                return;
            }
            if (creative.isInventoryTabSelected()) {
                int idx = hovered.getIndex();
                boolean inHotbar = idx >= 36 && idx < 45;
                boolean inMainInv = idx >= 9 && idx < 36;
                boolean pullToHotbar = inMainInv && verticalAmount < 0.0;
                boolean pushToMainInv = inHotbar && verticalAmount > 0.0;
                if (!pullToHotbar && !pushToMainInv) {
                    return;
                }
                Slot destSlot = this.nebulavisuals$findCreativeInventoryDestSlot(hovered.getStack(), pullToHotbar);
                if (destSlot == null) {
                    return;
                }
                if (hovered.getStack().getCount() == 1) {
                    this.onMouseClick(hovered, hovered.id, 0, SlotActionType.QUICK_MOVE);
                } else {
                    this.onMouseClick(hovered, hovered.id, 0, SlotActionType.PICKUP);
                    this.onMouseClick(destSlot, destSlot.id, 1, SlotActionType.PICKUP);
                    this.onMouseClick(hovered, hovered.id, 0, SlotActionType.PICKUP);
                }
                cir.setReturnValue(true);
                return;
            }

            // Вкладка предметов креатива + колёсико над слотом хотбара: +1 / -1 предмет в слоте
            int idx = hovered.getIndex();
            if (idx >= 0 && idx < 9) {
                ItemStack cur = hovered.getStack();
                int nextCount = verticalAmount > 0.0
                        ? Math.min(cur.getMaxCount(), cur.getCount() + 1)
                        : Math.max(0, cur.getCount() - 1);
                if (nextCount != cur.getCount()) {
                    ItemStack updated = nextCount <= 0 ? ItemStack.EMPTY : cur.copyWithCount(nextCount);
                    hovered.setStackNoCallbacks(updated);
                    client.interactionManager.clickCreativeStack(updated, 36 + idx);
                }
                cir.setReturnValue(true);
            }
            return;
        }

        boolean hasExternalContainer = false;
        for (Slot s : this.handler.slots) {
            if (s.isEnabled() && !(s.inventory instanceof PlayerInventory)) {
                hasExternalContainer = true;
                break;
            }
        }
        if (!hasExternalContainer) {
            return;
        }

        boolean hoveredIsPlayer = hovered.inventory instanceof PlayerInventory;
        // Вниз (< 0): из верхнего контейнера в инвентарь; Вверх (> 0): из инвентаря в контейнер
        boolean pullToPlayer = !hoveredIsPlayer && verticalAmount < 0.0;
        boolean pushToContainer = hoveredIsPlayer && verticalAmount > 0.0;
        if (!pullToPlayer && !pushToContainer) {
            return;
        }

        ItemStack stack = hovered.getStack();
        Slot destSlot = this.nebulavisuals$findDestinationSlot(stack, pullToPlayer);
        if (destSlot == null) {
            return;
        }

        if (stack.getCount() == 1) {
            this.onMouseClick(hovered, hovered.id, 0, SlotActionType.QUICK_MOVE);
        } else {
            this.onMouseClick(hovered, hovered.id, 0, SlotActionType.PICKUP);
            this.onMouseClick(destSlot, destSlot.id, 1, SlotActionType.PICKUP);
            this.onMouseClick(hovered, hovered.id, 0, SlotActionType.PICKUP);
        }
        cir.setReturnValue(true);
    }

    @Unique
    private Slot nebulavisuals$findCreativeInventoryDestSlot(ItemStack stack, boolean targetIsHotbar) {
        Slot firstEmpty = null;
        for (Slot s : this.handler.slots) {
            if (!s.isEnabled() || !(s.inventory instanceof PlayerInventory) || !s.canInsert(stack)) {
                continue;
            }
            int idx = s.getIndex();
            boolean slotIsTarget = targetIsHotbar ? (idx >= 36 && idx < 45) : (idx >= 9 && idx < 36);
            if (!slotIsTarget) {
                continue;
            }
            ItemStack cur = s.getStack();
            if (cur.isEmpty()) {
                if (firstEmpty == null) {
                    firstEmpty = s;
                }
            } else if (ItemStack.areItemsAndComponentsEqual(cur, stack)
                    && cur.getCount() < Math.min(s.getMaxItemCount(cur), cur.getMaxCount())) {
                return s;
            }
        }
        return firstEmpty;
    }

    @Unique
    private boolean nebulavisuals$canAcceptOneFromCursor(Slot slot, ItemStack cursor) {
        if (!slot.isEnabled() || !slot.canInsert(cursor)) {
            return false;
        }
        if ((Object) this instanceof CreativeInventoryScreen && !(slot.inventory instanceof PlayerInventory)) {
            return false;
        }
        ItemStack existing = slot.getStack();
        if (existing.isEmpty()) {
            return slot.getMaxItemCount(cursor) >= 1;
        }
        return ItemStack.areItemsAndComponentsEqual(existing, cursor)
                && existing.getCount() < Math.min(slot.getMaxItemCount(existing), existing.getMaxCount());
    }

    @Unique
    private Slot nebulavisuals$findDestinationSlot(ItemStack stack, boolean targetIsPlayerInv) {
        Slot firstEmpty = null;
        for (Slot s : this.handler.slots) {
            if (!s.isEnabled() || !s.canInsert(stack)) {
                continue;
            }
            boolean isPlayerSlot = s.inventory instanceof PlayerInventory;
            if (isPlayerSlot != targetIsPlayerInv) {
                continue;
            }
            ItemStack cur = s.getStack();
            if (cur.isEmpty()) {
                if (firstEmpty == null) {
                    firstEmpty = s;
                }
            } else if (ItemStack.areItemsAndComponentsEqual(cur, stack)
                    && cur.getCount() < Math.min(s.getMaxItemCount(cur), cur.getMaxCount())) {
                return s;
            }
        }
        return firstEmpty;
    }
}
