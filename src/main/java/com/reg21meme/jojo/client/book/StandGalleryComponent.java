package com.reg21meme.jojo.client.book;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.ModColors;
import com.reg21meme.jojo.entity.StandEntity;
import com.reg21meme.jojo.registry.ModStands;
import com.reg21meme.jojo.stand.StandDiscs;
import com.reg21meme.jojo.stand.StandTier;
import com.reg21meme.jojo.stand.StandType;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.UnaryOperator;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.glfw.GLFW;
import vazkii.patchouli.api.IComponentRenderContext;
import vazkii.patchouli.api.ICustomComponent;
import vazkii.patchouli.api.IVariable;

/**
 * The Stand Compendium's gallery (the user's ask, like a gacha game's unit screen): Stands by tier. Each tier (and
 * "All") is an entry, {@code gallery/<tier>}: a cover page with a tab for every tier, the tier's banner, what it means
 * and how many of its Stands the player has had, then pages of cards, one per Stand of that tier, in number order: a
 * box in its tier's colours ({@link TierLook}) with the Stand's upper body in it, live, its name and number, black as a
 * shadow if the player never had it. Clicking a tab opens that tier; clicking a card opens the Stand's pages.
 *
 * <p>From the template's JSON: {@code tier} ("all", or "S".."F"), {@code page} ("cover", or which page of cards: "0",
 * "1", ...) and {@code busts}, how each Stand's upper body fills a card
 * ("craftingrequiem:king_crimson=bottom,top,pivot,shift;...": the heights in blocks its card shows, where it turns
 * round and how far right it is moved to sit in the middle, from the script).
 */
public class StandGalleryComponent implements ICustomComponent {
    /** The tabs, in order: "All", then the tiers from the top. */
    static final List<String> TABS = List.of("all", "s", "a", "b", "c", "d", "f");
    static final int CARDS_PER_PAGE = 6;

    private static final int PAGE_WIDTH = StandPageComponent.PAGE_WIDTH;
    private static final int TAB_WIDTH = 16;
    private static final int TAB_HEIGHT = 13;
    private static final int TAB_OPEN_HEIGHT = 16;
    private static final int TABS_X = (PAGE_WIDTH - TAB_WIDTH * 7) / 2;
    private static final float BANNER_Y = 24;
    private static final float BANNER_HEIGHT = 44;
    private static final float BANNER_SLANT = 10;
    private static final int TITLE_Y = 75;
    private static final int BLURB_Y = 89;
    private static final int COUNT_Y = 138;
    private static final int CARD_WIDTH = 56;
    private static final int CARD_HEIGHT = 46;
    private static final int CARD_GAP_X = PAGE_WIDTH - 2 * CARD_WIDTH;
    private static final int CARD_GAP_Y = 4;
    /** The strip at a card's bottom with the Stand's name. */
    private static final int STRIP_HEIGHT = 11;
    /** Space over a Stand's head in its card. */
    private static final float HEAD_ROOM = 2f;
    /** Stands are drawn at a player's 0.9375 (StandRenderer). */
    private static final float MODEL_SCALE = 0.9375f;
    /** Degrees a card's Stand is turned from facing the reader. */
    private static final float CARD_YAW = -22f;

    String tier = "#tier";
    String page = "#page";
    String busts = "#busts";

    private transient int x;
    private transient int y;
    @Nullable
    private transient StandTier shownTier;
    private transient boolean cover;
    private transient int cardPage;
    private transient Map<ResourceLocation, float[]> framing = Map.of();
    private transient Map<StandType, StandEntity> stands = new HashMap<>();
    private transient int shownAt;

    @Override
    public void build(int componentX, int componentY, int pageNum) {
        x = componentX;
        y = componentY;
    }

    @Override
    public void onVariablesAvailable(UnaryOperator<IVariable> lookup, HolderLookup.Provider registries) {
        String tierText = StandPageComponent.text(lookup, tier, "all");
        shownTier = tierText.equalsIgnoreCase("all") ? null : StandTier.valueOf(tierText.toUpperCase(Locale.ROOT));
        String pageText = StandPageComponent.text(lookup, page, "cover");
        cover = pageText.equals("cover");
        cardPage = cover ? 0 : Integer.parseInt(pageText);
        Map<ResourceLocation, float[]> read = new HashMap<>();
        for (String bust : StandPageComponent.text(lookup, busts, "").split(";")) {
            String[] parts = bust.split("=");
            if (parts.length == 2) {
                String[] numbers = parts[1].split(",");
                float[] values = new float[numbers.length];
                for (int i = 0; i < numbers.length; i++) {
                    values[i] = Float.parseFloat(numbers[i].trim());
                }
                read.put(ResourceLocation.parse(parts[0].trim()), values);
            }
        }
        framing = read;
    }

    @Override
    public void onDisplayed(IComponentRenderContext context) {
        stands = new HashMap<>(); // fresh Stands, each idling from the start (StandEntity.showInBook)
        shownAt = context.getTicksInBook();
    }

    /** The tab's entry: "craftingrequiem:gallery/s". */
    static ResourceLocation entry(String tab) {
        return CraftingRequiem.id("gallery/" + tab);
    }

    @Nullable
    private static StandTier tabTier(String tab) {
        return tab.equals("all") ? null : StandTier.valueOf(tab.toUpperCase(Locale.ROOT));
    }

    /** Every Stand of the shown tier (all of them for "All"), by number. */
    private List<StandType> shown() {
        List<StandType> list = new ArrayList<>();
        for (StandType type : ModStands.REGISTRY) {
            if (shownTier == null || type.tier() == shownTier) {
                list.add(type);
            }
        }
        list.sort(Comparator.comparingInt(StandDiscs::number));
        return list;
    }

    private List<StandType> onThisPage() {
        List<StandType> all = shown();
        int from = Math.min(all.size(), cardPage * CARDS_PER_PAGE);
        return all.subList(from, Math.min(all.size(), from + CARDS_PER_PAGE));
    }

    // ---------------------------------------------------------------- drawing

    @Override
    public void render(GuiGraphics graphics, IComponentRenderContext context, float partialTick, int mouseX, int mouseY) {
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        if (cover) {
            drawCover(graphics, context, mouseX, mouseY);
        } else {
            drawCards(graphics, context, partialTick, mouseX, mouseY);
        }
        graphics.pose().popPose();
    }

    private void drawCover(GuiGraphics graphics, IComponentRenderContext context, int mouseX, int mouseY) {
        // the tabs: the open one raised and bright, the others lower and dimmed
        for (int i = 0; i < TABS.size(); i++) {
            String tab = TABS.get(i);
            StandTier tabTier = tabTier(tab);
            boolean open = tabTier == shownTier;
            int tabX = TABS_X + i * TAB_WIDTH;
            int height = open ? TAB_OPEN_HEIGHT : TAB_HEIGHT;
            int tabY = TAB_OPEN_HEIGHT - height;
            boolean hovered = context.isAreaHovered(mouseX, mouseY, x + tabX, y + tabY, TAB_WIDTH, height);
            TierLook.panel(graphics, tabTier, tabX, tabY, TAB_WIDTH - 1, height, 0,
                    open || hovered ? ModColors.BOOK_CARD_HOVER : null);
            Component label = Component.literal(tabTier == null ? "All" : tabTier.name());
            TierLook.outlinedCentred(graphics, label, tabX + (TAB_WIDTH - 1) / 2f, tabY + (height - 7) / 2f,
                    TierLook.letter(tabTier), 1f, TAB_WIDTH - 3);
            if (!open && !hovered) {
                graphics.fill(tabX, tabY, tabX + TAB_WIDTH - 1, tabY + height, ModColors.BOOK_TAB_DIM);
            }
            if (hovered) {
                context.setHoverTooltipComponents(List.of(tabName(tabTier)));
            }
        }

        // the banner: the tier's letter, big
        TierLook.panel(graphics, shownTier, 6, BANNER_Y, PAGE_WIDTH - 12, BANNER_HEIGHT, BANNER_SLANT, null);
        Component big = Component.literal(shownTier == null ? "ALL" : shownTier.name());
        float bigScale = shownTier == null ? 3f : 4f;
        TierLook.outlinedCentred(graphics, big, PAGE_WIDTH / 2f, BANNER_Y + (BANNER_HEIGHT - 7 * bigScale) / 2f,
                TierLook.letter(shownTier), bigScale, PAGE_WIDTH - 40);

        // its name, what it means, and how many of its Stands the player has had
        if (shownTier == StandTier.S) { // white would be lost on the paper: white in the rainbow, like its letter
            TierLook.outlinedCentred(graphics, tabName(shownTier).copy().withStyle(ChatFormatting.BOLD), PAGE_WIDTH / 2f,
                    TITLE_Y, TierLook.letter(shownTier), 1f, PAGE_WIDTH);
        } else {
            int ink = shownTier == null ? context.getHeaderColor() : TierLook.ink(shownTier);
            BookDraw.centred(graphics, tabName(shownTier).copy().withStyle(ChatFormatting.BOLD), PAGE_WIDTH / 2f, TITLE_Y,
                    ink, PAGE_WIDTH);
        }
        Component blurb = BookDraw.body(Component.translatable("book.craftingrequiem.gallery.blurb."
                + (shownTier == null ? "all" : shownTier.name().toLowerCase(Locale.ROOT))), context);
        int lineY = BLURB_Y;
        for (FormattedCharSequence line : BookDraw.font().split(blurb, PAGE_WIDTH - 4)) {
            graphics.drawString(BookDraw.font(), line, 2, lineY, context.getTextColor(), false);
            lineY += BookDraw.font().lineHeight + 1;
        }
        List<StandType> all = shown();
        long had = all.stream().filter(type -> CompendiumClient.hadStand(type.id())).count();
        Component count = all.isEmpty() ? Component.translatable("book.craftingrequiem.gallery.empty")
                : Component.translatable(all.size() == 1 ? "book.craftingrequiem.gallery.count.one" : "book.craftingrequiem.gallery.count",
                        all.size(), had);
        BookDraw.centred(graphics, BookDraw.body(count, context).withStyle(ChatFormatting.ITALIC), PAGE_WIDTH / 2f, COUNT_Y,
                ModColors.BOOK_SOFT_TEXT, PAGE_WIDTH);
    }

    private static Component tabName(@Nullable StandTier tier) {
        return tier == null ? Component.translatable("book.craftingrequiem.gallery.all")
                : Component.translatable("book.craftingrequiem.gallery.tier", tier.name());
    }

    private void drawCards(GuiGraphics graphics, IComponentRenderContext context, float partialTick, int mouseX, int mouseY) {
        List<StandType> cards = onThisPage();
        for (int slot = 0; slot < CARDS_PER_PAGE; slot++) {
            int cardX = (slot % 2) * (CARD_WIDTH + CARD_GAP_X);
            int cardY = (slot / 2) * (CARD_HEIGHT + CARD_GAP_Y);
            if (slot >= cards.size()) {
                graphics.fill(cardX + 1, cardY + 1, cardX + CARD_WIDTH - 1, cardY + CARD_HEIGHT - 1, ModColors.BOOK_EMPTY_SLOT);
                continue;
            }
            StandType type = cards.get(slot);
            boolean hovered = context.isAreaHovered(mouseX, mouseY, x + cardX, y + cardY, CARD_WIDTH, CARD_HEIGHT);
            drawCard(graphics, context, type, cardX, cardY - (hovered ? 1 : 0), hovered, partialTick);
            if (hovered) {
                boolean had = CompendiumClient.hadStand(type.id());
                context.setHoverTooltipComponents(List.of(
                        had ? type.displayName().copy().withStyle(style -> style.withColor(TierLook.ink(type.tier())))
                                : Component.literal("???"),
                        Component.translatable("book.craftingrequiem.gallery.card", StandDiscs.number(type), type.tier().name())
                                .withStyle(ChatFormatting.GRAY)));
            }
        }
    }

    /** One Stand's card at (cardX, cardY) on the page. */
    private void drawCard(GuiGraphics graphics, IComponentRenderContext context, StandType type, int cardX, int cardY,
                          boolean hovered, float partialTick) {
        boolean had = CompendiumClient.hadStand(type.id());
        TierLook.panel(graphics, type.tier(), cardX, cardY, CARD_WIDTH, CARD_HEIGHT, 0,
                hovered ? ModColors.BOOK_CARD_HOVER : null);

        // the Stand's upper body, cut to the card above its name strip
        StandEntity stand = stand(type);
        float[] bust = framing.getOrDefault(type.id(), new float[] {0.9f, 2.05f, 0f, 0f});
        int areaTop = cardY + 1;
        int areaBottom = cardY + CARD_HEIGHT - STRIP_HEIGHT;
        if (stand != null) {
            stand.showInBook(Math.max(0, context.getTicksInBook() - shownAt));
            float scale = (areaBottom - areaTop - HEAD_ROOM) / ((bust[1] - bust[0]) * MODEL_SCALE);
            float feetY = areaTop + HEAD_ROOM + bust[1] * MODEL_SCALE * scale;
            scissor(graphics, cardX + 1, areaTop, cardX + CARD_WIDTH - 1, areaBottom);
            float shift = bust.length > 3 ? bust[3] * scale : 0f;
            BookStandView.drawModel(graphics, stand, partialTick, cardX + CARD_WIDTH / 2f + shift, feetY, scale, CARD_YAW,
                    bust.length > 2 ? bust[2] : 0f, !had);
            graphics.disableScissor();
        }

        // over the model: the name strip, the tier badge and the number
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 250);
        graphics.fill(cardX + 1, areaBottom, cardX + CARD_WIDTH - 1, cardY + CARD_HEIGHT - 1, ModColors.BOOK_CARD_NAME_STRIP);
        Component name = had ? type.displayName() : Component.literal("???");
        TierLook.outlinedCentred(graphics, name, cardX + CARD_WIDTH / 2f, areaBottom + 2, ModColors.BOOK_CARD_TEXT, 1f,
                CARD_WIDTH - 5);
        TierLook.panel(graphics, type.tier(), cardX + 2, cardY + 2, 10, 10, 0, null);
        TierLook.outlinedCentred(graphics, Component.literal(type.tier().name()), cardX + 7, cardY + 3.5f,
                TierLook.letter(type.tier()), 1f, 8);
        Component number = Component.translatable("book.craftingrequiem.gallery.number", StandDiscs.number(type));
        float numberWidth = BookDraw.font().width(number) * 0.75f;
        TierLook.outlined(graphics, number, cardX + CARD_WIDTH - 3 - numberWidth, cardY + 3, ModColors.BOOK_CARD_TEXT, 0.75f);
        graphics.pose().popPose();
    }

    @Nullable
    private StandEntity stand(StandType type) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return null;
        }
        return stands.computeIfAbsent(type, t -> t.entityType().create(mc.level));
    }

    /** Cuts drawing to a box given in the page's coordinates (the GUI's scissor takes the screen's, unturned and unscaled). */
    private static void scissor(GuiGraphics graphics, float x0, float y0, float x1, float y1) {
        Matrix4f matrix = graphics.pose().last().pose();
        Vector4f from = matrix.transform(new Vector4f(x0, y0, 0, 1));
        Vector4f to = matrix.transform(new Vector4f(x1, y1, 0, 1));
        graphics.enableScissor(Mth.floor(Math.min(from.x, to.x)), Mth.floor(Math.min(from.y, to.y)),
                Mth.ceil(Math.max(from.x, to.x)), Mth.ceil(Math.max(from.y, to.y)));
    }

    // ---------------------------------------------------------------- clicks

    /** Where a tab's middle is on its page ({@link #TABS} order), for the screenshot tour's clicks. */
    public static int[] tabCentre(int tab) {
        return new int[] {TABS_X + tab * TAB_WIDTH + TAB_WIDTH / 2, TAB_OPEN_HEIGHT / 2};
    }

    /** Where a card's middle is on its page (slot 0..5, two to a row), for the screenshot tour's clicks. */
    public static int[] cardCentre(int slot) {
        return new int[] {(slot % 2) * (CARD_WIDTH + CARD_GAP_X) + CARD_WIDTH / 2,
                (slot / 2) * (CARD_HEIGHT + CARD_GAP_Y) + CARD_HEIGHT / 2};
    }

    /**
     * A click on a tab or a card. Patchouli gives it the mouse as it gives {@code render} (offset by the page but not by
     * the book's corner), so it is tested with {@link IComponentRenderContext#isAreaHovered} like the hovering is: tested
     * against the page's own coordinates, every click missed.
     */
    @Override
    public boolean mouseClicked(IComponentRenderContext context, double mouseX, double mouseY, int mouseButton) {
        if (mouseButton != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            return false;
        }
        int mx = (int) mouseX;
        int my = (int) mouseY;
        if (cover) {
            for (int i = 0; i < TABS.size(); i++) {
                int tabX = x + TABS_X + i * TAB_WIDTH;
                if (context.isAreaHovered(mx, my, tabX, y, TAB_WIDTH, TAB_OPEN_HEIGHT)
                        && tabTier(TABS.get(i)) != shownTier) {
                    return context.navigateToEntry(entry(TABS.get(i)), 0, false);
                }
            }
            return false;
        }
        List<StandType> cards = onThisPage();
        for (int slot = 0; slot < cards.size(); slot++) {
            int cardX = x + (slot % 2) * (CARD_WIDTH + CARD_GAP_X);
            int cardY = y + (slot / 2) * (CARD_HEIGHT + CARD_GAP_Y);
            if (context.isAreaHovered(mx, my, cardX, cardY, CARD_WIDTH, CARD_HEIGHT)) {
                StandType type = cards.get(slot);
                String stand = type.id().getPath() + (CompendiumClient.hadStand(type.id()) ? "" : "_unknown");
                return context.navigateToEntry(CraftingRequiem.id("stands/" + stand), 0, true);
            }
        }
        return false;
    }
}
