package com.reg21meme.jojo.client.book;

import com.mojang.blaze3d.platform.InputConstants;
import com.reg21meme.jojo.ModColors;
import com.reg21meme.jojo.client.ModKeyMappings;
import com.reg21meme.jojo.stand.AbilitySlot;
import com.reg21meme.jojo.stand.AbilityTier;
import com.reg21meme.jojo.stand.StandAbility;
import com.reg21meme.jojo.stand.StandPassive;
import com.reg21meme.jojo.stand.StandType;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.UnaryOperator;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import vazkii.patchouli.api.IComponentRenderContext;
import vazkii.patchouli.api.IVariable;

/**
 * A Stand's moves in the Stand Compendium, one row each: its passives, its basic attack, Block and its Z/X/C/V
 * abilities, each with the key it is on now (the player's own binding), its name, its tier and its cooldown, all read
 * from the Stand itself ({@link StandType}) and the config, so the page follows any change. Hovering a row shows more.
 *
 * <p>From the template's JSON: {@code basic_attack} (its name: "ability.craftingrequiem.&lt;name&gt;") and
 * {@code basic_attack_tier}: the Stand's basic attack has neither in the game.
 */
public class StandMovesComponent extends StandPageComponent {
    /** Block is the same for every Stand, a C-tier move (the design's tables). */
    private static final AbilityTier BLOCK_TIER = AbilityTier.C;
    private static final int FIRST_ROW_Y = 18;
    private static final int ROW_HEIGHT = 13;
    private static final int KEY_WIDTH = 17;
    private static final int KEY_HEIGHT = 10;
    private static final int NAME_X = 21;
    private static final int TIER_X = 86;
    private static final int COOLDOWN_RIGHT = PAGE_WIDTH;
    private static final int HINT_Y = 140;
    /** Shown in a passive's key box: always on. */
    private static final String ALWAYS = "∞";

    String basic_attack = "#basic_attack";
    String basic_attack_tier = "#basic_attack_tier";

    private transient String basicAttackName = "";
    private transient AbilityTier basicAttackTier = AbilityTier.C;

    @Override
    void readVariables(UnaryOperator<IVariable> lookup) {
        basicAttackName = text(lookup, basic_attack, "");
        try {
            basicAttackTier = AbilityTier.valueOf(text(lookup, basic_attack_tier, "C"));
        } catch (IllegalArgumentException e) {
            basicAttackTier = AbilityTier.C;
        }
    }

    /** One row: its key's label, name, tier (none for a passive), cooldown text and what its tooltip says. */
    private record Row(String key, Component name, @Nullable AbilityTier tier, String cooldown, List<Component> tooltip) {}

    private List<Row> rows(StandType type) {
        List<Row> rows = new ArrayList<>();
        for (StandPassive passive : type.passives()) {
            Component name = Component.translatable("ability.craftingrequiem." + passive.name());
            rows.add(new Row(ALWAYS, name, null, "",
                    List.of(name, Component.translatable("book.craftingrequiem.moves.passive").withStyle(ChatFormatting.GRAY))));
        }
        type.basicAttack().ifPresent(attack -> {
            Component name = Component.translatable("ability.craftingrequiem." + basicAttackName);
            int cooldown = attack.cooldownTicks().getAsInt();
            rows.add(new Row(keyLabel(ModKeyMappings.BASIC_ATTACK), name, basicAttackTier, CompendiumClient.seconds(cooldown),
                    List.of(name, keyLine(ModKeyMappings.BASIC_ATTACK, "book.craftingrequiem.moves.basic_attack"),
                            tierLine(basicAttackTier),
                            Component.translatable("book.craftingrequiem.moves.every", CompendiumClient.seconds(cooldown))
                                    .withStyle(ChatFormatting.GRAY))));
        });
        Component block = Component.translatable("ability.craftingrequiem.block");
        rows.add(new Row(keyLabel(ModKeyMappings.BLOCK), block, BLOCK_TIER, "",
                List.of(block, keyLine(ModKeyMappings.BLOCK, "book.craftingrequiem.moves.hold"), tierLine(BLOCK_TIER))));
        for (AbilitySlot slot : AbilitySlot.values()) {
            Optional<StandAbility> ability = type.ability(slot);
            if (ability.isEmpty()) {
                continue;
            }
            StandAbility move = ability.get();
            KeyMapping key = ModKeyMappings.ability(slot);
            int cooldown = move.cooldownTicks().getAsInt();
            List<Component> tooltip = new ArrayList<>(List.of(move.displayName(),
                    keyLine(key, "book.craftingrequiem.moves.press"), tierLine(move.tier()),
                    Component.translatable("book.craftingrequiem.moves.cooldown", CompendiumClient.seconds(cooldown))
                            .withStyle(ChatFormatting.GRAY)));
            if (move.blockBreaker()) {
                tooltip.add(Component.translatable("book.craftingrequiem.moves.block_breaker").withStyle(ChatFormatting.DARK_RED));
            }
            rows.add(new Row(keyLabel(key), move.displayName(), move.tier(), CompendiumClient.seconds(cooldown), tooltip));
        }
        return rows;
    }

    private static Component keyLine(KeyMapping key, String text) {
        return Component.translatable(text, key.getTranslatedKeyMessage()).withStyle(ChatFormatting.GRAY);
    }

    private static Component tierLine(AbilityTier tier) {
        return Component.translatable("book.craftingrequiem.moves.tier", tier.name()).withStyle(ChatFormatting.GRAY);
    }

    /** A key's short label for its little box: "Z", "G", "LMB". */
    static String keyLabel(KeyMapping mapping) {
        InputConstants.Key key = mapping.getKey();
        if (key.getType() == InputConstants.Type.MOUSE) {
            return switch (key.getValue()) {
                case 0 -> "LMB";
                case 1 -> "RMB";
                case 2 -> "MMB";
                default -> "M" + (key.getValue() + 1);
            };
        }
        String text = mapping.getTranslatedKeyMessage().getString();
        return text.length() > 3 ? text.substring(0, 3) : text;
    }

    @Override
    void draw(GuiGraphics graphics, IComponentRenderContext context, StandType type, float partialTick, int mouseX, int mouseY) {
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        BookDraw.title(graphics, context, Component.translatable("book.craftingrequiem.moves"), context.getHeaderColor());
        List<Row> rows = rows(type);
        int rowY = FIRST_ROW_Y;
        for (Row row : rows) {
            boolean hovered = context.isAreaHovered(mouseX, mouseY, x, y + rowY - 1, PAGE_WIDTH, ROW_HEIGHT - 1);
            if (hovered) {
                graphics.fill(0, rowY - 1, PAGE_WIDTH, rowY + ROW_HEIGHT - 2, ModColors.BOOK_ROW_HOVER);
                context.setHoverTooltipComponents(row.tooltip());
            }
            // the key's box
            graphics.fill(0, rowY, KEY_WIDTH, rowY + KEY_HEIGHT, ModColors.BOOK_KEY_EDGE);
            graphics.fill(1, rowY + 1, KEY_WIDTH - 1, rowY + KEY_HEIGHT - 1, ModColors.BOOK_KEY_BOX);
            BookDraw.centred(graphics, BookDraw.body(Component.literal(row.key()), context), KEY_WIDTH / 2f, rowY + 1,
                    context.getTextColor(), KEY_WIDTH - 3);
            BookDraw.text(graphics, BookDraw.body(row.name(), context), NAME_X, rowY + 1, context.getTextColor(),
                    TIER_X - NAME_X - 3);
            if (row.tier() != null) {
                MutableComponent tier = Component.literal(row.tier().name()).withStyle(ChatFormatting.BOLD);
                BookDraw.text(graphics, tier, TIER_X, rowY + 1, CompendiumClient.colour(row.tier()), 8);
            }
            if (!row.cooldown().isEmpty()) {
                BookDraw.right(graphics, BookDraw.body(Component.literal(row.cooldown()), context), COOLDOWN_RIGHT, rowY + 1,
                        ModColors.BOOK_SOFT_TEXT, COOLDOWN_RIGHT - TIER_X - 9);
            }
            rowY += ROW_HEIGHT;
        }
        BookDraw.centred(graphics, BookDraw.body(Component.translatable("book.craftingrequiem.moves.hint"), context)
                .withStyle(ChatFormatting.ITALIC), PAGE_WIDTH / 2f, HINT_Y, ModColors.BOOK_SOFT_TEXT, PAGE_WIDTH);
        graphics.pose().popPose();
    }
}
