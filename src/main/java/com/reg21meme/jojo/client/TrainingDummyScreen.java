package com.reg21meme.jojo.client;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.ModColors;
import com.reg21meme.jojo.entity.TrainingDummy;
import com.reg21meme.jojo.menu.TrainingDummyMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

/**
 * A Training Dummy's menu, in vanilla's look: its armor slots and a view of it (turning after the mouse, like the
 * player's in the inventory) on the left, its settings on the right (how long hits stay on show, the hit list and the
 * total on or off, whether it chases, reset, pick up), the player's inventory below. The buttons only ask the server
 * ({@link TrainingDummyMenu#clickMenuButton}); their labels follow the dummy's synced settings.
 */
public class TrainingDummyScreen extends AbstractContainerScreen<TrainingDummyMenu> {
    private static final ResourceLocation BACKGROUND = CraftingRequiem.id("textures/gui/training_dummy.png");
    // these match tools/training_dummy/make_training_dummy.py's menu background
    private static final int WIDTH = 176;
    private static final int HEIGHT = 184;
    private static final int PREVIEW_X = 26;
    private static final int PREVIEW_Y = 8;
    private static final int PREVIEW_WIDTH = 49;
    private static final int PREVIEW_HEIGHT = 70;
    private static final int PREVIEW_SCALE = 30; // the inventory's player
    // the settings column
    private static final int SETTINGS_X = 80;
    private static final int SETTINGS_WIDTH = 88;
    private static final int FIRST_ROW_Y = 17;
    private static final int ROW_HEIGHT = 13;
    private static final int ROW_STEP = 14; // five rows, the last ending 4 above the inventory label
    private static final int SMALL_WIDTH = 16;
    private static final int HALF_WIDTH = 43;

    private Button replay;
    private Button total;
    private Button chase;

    public TrainingDummyScreen(TrainingDummyMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = WIDTH;
        imageHeight = HEIGHT;
        titleLabelX = SETTINGS_X;
        inventoryLabelY = imageHeight - 94; // vanilla's: 12 above the inventory's first row
    }

    @Override
    protected void init() {
        super.init();
        int x = leftPos + SETTINGS_X;
        int y = topPos + FIRST_ROW_Y;
        addRenderableWidget(button(Component.literal("-"), TrainingDummyMenu.REPLAY_SHORTER, x, y, SMALL_WIDTH, "replay_shorter"));
        addRenderableWidget(button(Component.literal("+"), TrainingDummyMenu.REPLAY_LONGER, x + SETTINGS_WIDTH - SMALL_WIDTH, y, SMALL_WIDTH,
                "replay_longer"));
        replay = addRenderableWidget(button(replayText(), TrainingDummyMenu.TOGGLE_REPLAY, x, y + ROW_STEP, SETTINGS_WIDTH, "replay"));
        total = addRenderableWidget(button(totalText(), TrainingDummyMenu.TOGGLE_TOTAL, x, y + 2 * ROW_STEP, SETTINGS_WIDTH, "total"));
        chase = addRenderableWidget(button(chaseText(), TrainingDummyMenu.TOGGLE_CHASE, x, y + 3 * ROW_STEP, SETTINGS_WIDTH, "chase"));
        addRenderableWidget(button(Component.translatable("gui.craftingrequiem.training_dummy.reset"), TrainingDummyMenu.RESET,
                x, y + 4 * ROW_STEP, HALF_WIDTH, "reset"));
        addRenderableWidget(button(Component.translatable("gui.craftingrequiem.training_dummy.pick_up"), TrainingDummyMenu.PICK_UP,
                x + SETTINGS_WIDTH - HALF_WIDTH, y + 4 * ROW_STEP, HALF_WIDTH, "pick_up"));
    }

    private Button button(Component text, int id, int x, int y, int width, String key) {
        return Button.builder(text, pressed -> press(id))
                .bounds(x, y, width, ROW_HEIGHT)
                .tooltip(Tooltip.create(Component.translatable("gui.craftingrequiem.training_dummy." + key + ".tooltip")))
                .build();
    }

    private void press(int id) {
        if (minecraft != null && minecraft.gameMode != null) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
        }
    }

    private Component replayText() {
        TrainingDummy dummy = menu.dummy();
        return Component.translatable("gui.craftingrequiem.training_dummy.replay", onOff(dummy != null && dummy.showsReplay()));
    }

    private Component totalText() {
        TrainingDummy dummy = menu.dummy();
        return Component.translatable("gui.craftingrequiem.training_dummy.total", onOff(dummy != null && dummy.showsTotal()));
    }

    private Component chaseText() {
        TrainingDummy dummy = menu.dummy();
        return Component.translatable("gui.craftingrequiem.training_dummy.chase", onOff(dummy != null && dummy.chases()));
    }

    private static Component onOff(boolean on) {
        return on ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF;
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        replay.setMessage(replayText());
        total.setMessage(totalText());
        chase.setMessage(chaseText());
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.blit(BACKGROUND, leftPos, topPos, 0, 0, imageWidth, imageHeight);
        TrainingDummy dummy = menu.dummy();
        if (dummy != null) {
            TrainingDummyRenderer.inMenu = true;
            try {
                InventoryScreen.renderEntityInInventoryFollowsMouse(graphics, leftPos + PREVIEW_X, topPos + PREVIEW_Y,
                        leftPos + PREVIEW_X + PREVIEW_WIDTH, topPos + PREVIEW_Y + PREVIEW_HEIGHT, PREVIEW_SCALE, 0.0625f,
                        mouseX, mouseY, dummy);
            } finally {
                TrainingDummyRenderer.inMenu = false;
            }
        }
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderLabels(graphics, mouseX, mouseY);
        TrainingDummy dummy = menu.dummy();
        if (dummy == null) {
            return;
        }
        // the replay time, between its - and +
        Component time = Component.translatable("gui.craftingrequiem.training_dummy.replay_time", dummy.getReplaySeconds());
        graphics.drawString(font, time, SETTINGS_X + (SETTINGS_WIDTH - font.width(time)) / 2, FIRST_ROW_Y + 3, // in the row's middle
                ModColors.TRAINING_DUMMY_MENU_TEXT, false);
        // the total so far, on the inventory label's line
        Component sum = Component.translatable("gui.craftingrequiem.training_dummy.total_so_far", TrainingDummyClient.number(dummy.getTotal()));
        graphics.drawString(font, sum, imageWidth - 8 - font.width(sum), inventoryLabelY, ModColors.TRAINING_DUMMY_MENU_TEXT, false);
    }
}
