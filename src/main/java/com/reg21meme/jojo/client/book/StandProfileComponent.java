package com.reg21meme.jojo.client.book;

import com.reg21meme.jojo.ModColors;
import com.reg21meme.jojo.stand.StandDiscs;
import com.reg21meme.jojo.stand.StandTier;
import com.reg21meme.jojo.stand.StandType;
import java.util.function.UnaryOperator;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import vazkii.patchouli.api.IComponentRenderContext;
import vazkii.patchouli.api.IVariable;

/**
 * A Stand's first page in the Stand Compendium: its name (in its tier's colour), its number and tier (a badge in the
 * tier's colours, {@link TierLook}), its model turning in a frame (drag to turn it), its user and the part of the story
 * it is from. For a Stand the player never had ({@code silhouette}), the same page with its name, user and part hidden
 * and its model a flat black silhouette.
 *
 * <p>From the template's JSON: {@code stand}, {@code user}, {@code part}, and how its model fits the frame:
 * {@code model_scale} (GUI units per block), {@code model_lift} (blocks its feet sit above the frame's bottom) and
 * {@code model_pivot} (blocks behind its origin it turns round: a model that sits back from its origin).
 */
public class StandProfileComponent extends StandPageComponent {
    private static final int NAME_Y = 0;
    private static final int INFO_Y = 16;
    private static final int FRAME_Y = 24;
    private static final int USER_Y = 132;
    private static final int PART_Y = 141;
    private static final String UNKNOWN = "???";
    private static final int TIER_BADGE_HEIGHT = 9;

    String user = "#user";
    String part = "#part";
    String silhouette = "false";
    String model_scale = "#model_scale";
    String model_lift = "#model_lift";
    String model_pivot = "#model_pivot";

    private transient String userText = "";
    private transient String partText = "";
    private transient boolean unknown;
    private transient BookStandView view;

    @Override
    void readVariables(UnaryOperator<IVariable> lookup) {
        userText = text(lookup, user, "");
        partText = text(lookup, part, "");
        unknown = Boolean.parseBoolean(text(lookup, silhouette, "false"));
        view = new BookStandView(type, number(lookup, model_scale, 40f), number(lookup, model_lift, 0.15f),
                number(lookup, model_pivot, 0f));
    }

    @Override
    public void onDisplayed(IComponentRenderContext context) {
        if (view != null) {
            view.onDisplayed(context);
        }
    }

    @Override
    public boolean mouseClicked(IComponentRenderContext context, double mouseX, double mouseY, int mouseButton) {
        return view != null && view.mouseClicked(context, frameX(), y + FRAME_Y, mouseX, mouseY, mouseButton);
    }

    private int frameX() {
        return x + (PAGE_WIDTH - BookStandView.FRAME_SIZE) / 2;
    }

    @Override
    void draw(GuiGraphics graphics, IComponentRenderContext context, StandType type, float partialTick, int mouseX, int mouseY) {
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        int tierColour = unknown ? ModColors.BOOK_SILHOUETTE : CompendiumClient.colour(type.tier());
        Component name = unknown ? Component.literal(UNKNOWN) : type.displayName();
        if (!unknown && type.tier() == StandTier.S) { // white would be lost on the paper: white in the rainbow
            TierLook.outlinedCentred(graphics, name.copy().withStyle(ChatFormatting.BOLD), PAGE_WIDTH / 2f, NAME_Y,
                    TierLook.letter(StandTier.S), 1f, PAGE_WIDTH);
            BookDraw.separator(graphics, context, 12);
        } else {
            BookDraw.title(graphics, context, name.copy().withStyle(ChatFormatting.BOLD), tierColour);
        }
        BookDraw.text(graphics, BookDraw.body(Component.translatable("book.craftingrequiem.number", StandDiscs.number(type)), context),
                2, INFO_Y, ModColors.BOOK_SOFT_TEXT, PAGE_WIDTH / 2f);
        // the tier as a badge in its colours (shown for a Stand never had too: the gallery's tabs show it anyway)
        Component tier = Component.translatable("book.craftingrequiem.tier", type.tier().name());
        float badgeWidth = BookDraw.font().width(tier) + 6;
        float badgeX = PAGE_WIDTH - 1 - badgeWidth;
        TierLook.panel(graphics, type.tier(), badgeX, INFO_Y - 1, badgeWidth, TIER_BADGE_HEIGHT, 0, null);
        TierLook.outlinedCentred(graphics, tier, badgeX + badgeWidth / 2f, INFO_Y, TierLook.letter(type.tier()), 1f, badgeWidth);
        graphics.pose().popPose();

        if (view != null) {
            view.render(graphics, context, partialTick, mouseX, frameX(), y + FRAME_Y, unknown);
        }

        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        if (unknown) {
            BookDraw.centred(graphics, BookDraw.body(Component.translatable("book.craftingrequiem.unknown.never_had"), context),
                    PAGE_WIDTH / 2f, USER_Y, ModColors.BOOK_SOFT_TEXT, PAGE_WIDTH);
            BookDraw.centred(graphics, BookDraw.body(Component.translatable("book.craftingrequiem.unknown.hint"), context)
                    .withStyle(ChatFormatting.ITALIC), PAGE_WIDTH / 2f, PART_Y, ModColors.BOOK_SOFT_TEXT, PAGE_WIDTH);
        } else {
            BookDraw.centred(graphics, BookDraw.body(Component.translatable("book.craftingrequiem.user", userText), context),
                    PAGE_WIDTH / 2f, USER_Y, context.getTextColor(), PAGE_WIDTH);
            BookDraw.centred(graphics, BookDraw.body(Component.literal(partText), context).withStyle(ChatFormatting.ITALIC),
                    PAGE_WIDTH / 2f, PART_Y, ModColors.BOOK_SOFT_TEXT, PAGE_WIDTH);
        }
        graphics.pose().popPose();
    }
}
