package com.reg21meme.jojo.client.book;

import com.reg21meme.jojo.registry.ModStands;
import com.reg21meme.jojo.stand.StandType;
import java.util.function.UnaryOperator;
import javax.annotation.Nullable;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.ResourceLocation;
import vazkii.patchouli.api.IComponentRenderContext;
import vazkii.patchouli.api.ICustomComponent;
import vazkii.patchouli.api.IVariable;

/**
 * A part of a Stand Compendium page about one Stand (a Patchouli custom component, in a template of
 * {@code assets/craftingrequiem/patchouli_books/stand_compendium/en_us/templates/}). Patchouli fills its fields from the
 * template's JSON (the Stand's id, as the page's {@code #stand}); {@link #onVariablesAvailable} reads them. Its
 * coordinates are the page's (116 x 156 GUI units).
 */
abstract class StandPageComponent implements ICustomComponent {
    /** The page's width and height, in GUI units. */
    static final int PAGE_WIDTH = 116;
    static final int PAGE_HEIGHT = 156;

    /** From the JSON: the Stand's id ("craftingrequiem:king_crimson"), usually "#stand". */
    String stand = "#stand";

    @Nullable
    transient StandType type;
    transient int x;
    transient int y;

    @Override
    public void onVariablesAvailable(UnaryOperator<IVariable> lookup, HolderLookup.Provider registries) {
        String id = text(lookup, stand, "");
        ResourceLocation location = ResourceLocation.tryParse(id);
        type = location == null ? null : ModStands.REGISTRY.getOptional(location).orElse(null);
        if (type == null) {
            throw new IllegalArgumentException("no Stand " + id);
        }
        readVariables(lookup);
    }

    /** Reads the rest of its fields (after the Stand). */
    void readVariables(UnaryOperator<IVariable> lookup) {}

    @Override
    public void build(int componentX, int componentY, int pageNum) {
        x = componentX;
        y = componentY;
    }

    @Override
    public final void render(net.minecraft.client.gui.GuiGraphics graphics, IComponentRenderContext context, float partialTick,
                             int mouseX, int mouseY) {
        if (type != null) {
            draw(graphics, context, type, partialTick, mouseX, mouseY);
        }
    }

    abstract void draw(net.minecraft.client.gui.GuiGraphics graphics, IComponentRenderContext context, StandType type,
                       float partialTick, int mouseX, int mouseY);

    /** A field's value with the page's variables filled in ("#stand" is the page's "stand"). */
    static String text(UnaryOperator<IVariable> lookup, @Nullable String field, String fallback) {
        if (field == null) {
            return fallback;
        }
        return lookup.apply(IVariable.wrap(field)).asString(fallback);
    }

    static float number(UnaryOperator<IVariable> lookup, @Nullable String field, float fallback) {
        String value = text(lookup, field, "");
        try {
            return value.isEmpty() ? fallback : Float.parseFloat(value);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
