package com.reg21meme.jojo.client.book;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.config.ModCommonConfig;
import com.reg21meme.jojo.item.StandCompendium;
import com.reg21meme.jojo.registry.ModStands;
import com.reg21meme.jojo.stand.AbilityTier;
import com.reg21meme.jojo.stand.StandTier;
import com.reg21meme.jojo.stand.StandType;
import com.reg21meme.jojo.stand.wonderofu.ObjectStrike;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.registries.DeferredHolder;
import vazkii.patchouli.api.IStyleStack;
import vazkii.patchouli.api.PatchouliAPI;
import vazkii.patchouli.client.book.ClientBookRegistry;
import vazkii.patchouli.client.book.gui.GuiBook;
import vazkii.patchouli.client.book.gui.GuiBookLanding;
import vazkii.patchouli.client.book.gui.button.GuiButtonCategory;
import vazkii.patchouli.common.book.Book;
import vazkii.patchouli.common.book.BookRegistry;

/**
 * The client side of the Stand Compendium (the Patchouli book, {@link StandCompendium}).
 *
 * <ul>
 *   <li><b>Stands you never had are "???"</b>: each Stand has two entries in the book, its real one (flag
 *       {@code craftingrequiem:had_<stand>}) and a silhouette one ({@code !craftingrequiem:had_<stand>}). Patchouli
 *       picks which to build by its config flags, which this sets from the Stands the server says the player has had
 *       ({@link #onKnownStands}), rebuilding the book when one changes.</li>
 *   <li><b>Numbers come from the config</b>: {@code $(jojo:<format>:<config name>)} in the book's text is the
 *       setting's value as this client reads it (its own COMMON config), e.g. {@code $(jojo:hearts:donutPunchDamage)}
 *       is "4 hearts" ({@link #configText}), so the pages never go out of date when the numbers are tuned.</li>
 * </ul>
 */
@EventBusSubscriber(modid = CraftingRequiem.MODID, value = Dist.CLIENT)
public final class CompendiumClient {
    /** The text function's name: $(jojo:...). */
    public static final String FUNCTION = "jojo";
    private static final String FLAG_PREFIX = CraftingRequiem.MODID + ":had_";
    /** What each Stand's flag is set to now. */
    private static final Map<ResourceLocation, Boolean> FLAGS = new HashMap<>();

    private CompendiumClient() {}

    /** From the client mod's constructor: every Stand starts unknown, and the text function is registered. */
    public static void init() {
        setAllFlags(false);
        PatchouliAPI.get().registerFunction(FUNCTION, CompendiumClient::configText);
    }

    /** The Patchouli config flag that is on while the player has had this Stand. */
    public static String flag(ResourceLocation stand) {
        return FLAG_PREFIX + stand.getPath();
    }

    /** The Stands the player has ever had (from the server): their pages open, the others stay "???". */
    public static void onKnownStands(Set<ResourceLocation> known) {
        boolean changed = false;
        for (DeferredHolder<StandType, ? extends StandType> holder : ModStands.STANDS.getEntries()) {
            boolean had = known.contains(holder.getId());
            if (!Boolean.valueOf(had).equals(FLAGS.get(holder.getId()))) {
                setFlag(holder.getId(), had);
                changed = true;
            }
        }
        if (changed) {
            rebuildBook();
        }
    }

    private static void setAllFlags(boolean had) {
        for (DeferredHolder<StandType, ? extends StandType> holder : ModStands.STANDS.getEntries()) {
            setFlag(holder.getId(), had);
        }
    }

    private static void setFlag(ResourceLocation stand, boolean had) {
        FLAGS.put(stand, had);
        PatchouliAPI.get().setConfigFlag(flag(stand), had);
    }

    /**
     * Builds the book's contents again, so its entries follow the flags. Patchouli first builds it when the first
     * advancements arrive after joining, which is after the player's Stands arrive (the login sync): until then it has
     * no language to load the pages in ({@code currentLang} is null, and building then fails), and its own first build
     * will read the flags anyway.
     */
    private static void rebuildBook() {
        Minecraft mc = Minecraft.getInstance();
        Book book = BookRegistry.INSTANCE.books.get(StandCompendium.BOOK_ID);
        if (mc.level == null || book == null || ClientBookRegistry.INSTANCE.currentLang == null) {
            return;
        }
        book.reloadContents(mc.level, false);
        book.reloadLocks(true);
    }

    /** The category holding every Stand's own pages, which the gallery's cards open; it has no button of its own. */
    private static final ResourceLocation EVERY_STAND = CraftingRequiem.id("stands_by_number");

    /**
     * Buttons the book doesn't show (the user's ask; Patchouli has no setting for either): the landing page's Entry
     * Index (the category button with no category) and, on the Stands page, the button into the category of every
     * Stand's pages (it stays, for the gallery's cards to open). Hidden every frame, not only when the page is built:
     * Patchouli builds a category's buttons again whenever its page or its search text changes.
     */
    @SubscribeEvent
    static void onScreenRender(ScreenEvent.Render.Pre event) {
        if (!(event.getScreen() instanceof GuiBook screen) || !StandCompendium.BOOK_ID.equals(screen.book.id)) {
            return;
        }
        for (GuiEventListener listener : screen.children()) {
            if (listener instanceof GuiButtonCategory button && button.visible
                    && (button.getCategory() == null ? screen instanceof GuiBookLanding
                    : EVERY_STAND.equals(button.getCategory().getId()))) {
                button.visible = false; // not drawn, and takes no clicks
                button.active = false;
            }
        }
    }

    /** Leaving a world: the next one's Stands come with its own sync. */
    @SubscribeEvent
    static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        setAllFlags(false);
    }

    /**
     * {@code $(jojo:<format>:<config name>)}: a COMMON config setting, written for the page. Formats: {@code value}
     * (the number), {@code hearts} (half-hearts as hearts), {@code seconds} (ticks as seconds), {@code blocks},
     * {@code width} (a half width as the whole width, in blocks), {@code percent} (a share), {@code times} (a speed
     * bonus as how many times as fast: 1.5 is "2.5x"), {@code x} (a rate: 2 is "2x") and {@code strike} (what a block
     * of that TNT resistance does flung by Object Strike, in hearts to the nearest half: {@code $(jojo:strike:1200)} is
     * obsidian's "10 hearts"). The name can be a sum, for a
     * reach: {@code $(jojo:blocks:reach+standExtraReach+kingCrimsonChopExtraReach)}, where {@code reach} is a player's
     * own melee reach (3 blocks in survival).
     */
    static String configText(String parameter, IStyleStack style) {
        int colon = parameter.indexOf(':');
        String format = colon < 0 ? "value" : parameter.substring(0, colon);
        String name = colon < 0 ? parameter : parameter.substring(colon + 1);
        double value = 0;
        for (String part : name.split("\\+")) {
            Double term = term(part.trim());
            if (term == null) {
                return "[" + name + "?]";
            }
            value += term;
        }
        return switch (format) {
            case "hearts" -> hearts(value / 2);
            case "seconds" -> number(value / 20) + " s";
            case "blocks" -> blocks(value);
            case "width" -> blocks(2 * value);
            case "percent" -> number(value * 100) + "%";
            case "times" -> number(1 + value) + "x";
            case "x" -> number(value) + "x";
            case "strike" -> hearts(Math.round(ObjectStrike.damage(value, 1)) / 2.0);
            default -> number(value);
        };
    }

    /** One term of a config text's sum: {@code reach}, a COMMON config setting's value, or a number; null if none. */
    @Nullable
    private static Double term(String term) {
        if (term.equals("reach")) {
            return Attributes.ENTITY_INTERACTION_RANGE.value().getDefaultValue();
        }
        Object setting = ModCommonConfig.SPEC.getValues().get(term);
        if (setting instanceof ModConfigSpec.ConfigValue<?> config && config.get() instanceof Number number) {
            return number.doubleValue();
        }
        try {
            return Double.parseDouble(term);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String hearts(double hearts) {
        if (hearts == 0.5) {
            return "half a heart";
        }
        return number(hearts) + (hearts == 1 ? " heart" : " hearts");
    }

    private static String blocks(double blocks) {
        return number(blocks) + (blocks == 1 ? " block" : " blocks");
    }

    /** A number with at most two decimals and no trailing zeros: 4, 2.5, 0.35. */
    static String number(double value) {
        String text = String.format(Locale.ROOT, "%.2f", value);
        text = text.replaceAll("0+$", "");
        return text.endsWith(".") ? text.substring(0, text.length() - 1) : text;
    }

    /** Ticks as seconds for the moves page: "12 s", "0.6 s". */
    static String seconds(int ticks) {
        return number(ticks / 20.0) + " s";
    }

    /** A Stand tier's colour on the book's paper (S's goes round the rainbow: {@link TierLook#ink}). */
    static int colour(StandTier tier) {
        return TierLook.ink(tier);
    }

    /** Whether the player has ever had this Stand (its pages are open), as the server last said. */
    static boolean hadStand(ResourceLocation stand) {
        return FLAGS.getOrDefault(stand, false);
    }

    /** An ability tier's colour on the book's paper (the same letters, the same colours). */
    static int colour(AbilityTier tier) {
        return colour(StandTier.valueOf(tier.name()));
    }
}
