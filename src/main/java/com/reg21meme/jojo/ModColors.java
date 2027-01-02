package com.reg21meme.jojo;

/**
 * Every color used by the mod, as named ARGB constants (0xAARRGGBB).
 * Add new colors here; never inline color literals elsewhere.
 */
public final class ModColors {
    /** Stands render untinted; only their alpha changes while they come out or go back in. */
    public static final int STAND_TINT = 0xFFFFFFFF;

    // ---- King Crimson's Time Erase (the user's view; the shaders get these as uniforms)
    /** Outline of every captured mob and player, seen through walls. */
    public static final int TIME_ERASE_OUTLINE = 0xFFFF1E3C;
    /** The see-through ghost standing where a captured mob or player will be snapped back to. */
    public static final int TIME_ERASE_GHOST = 0x80FF2E63;
    /** Black ink on the edges of the blocks that touch air, and of the floating ground. */
    public static final int TIME_ERASE_INK = 0xFF000000;
    /** The hole a floating piece of ground leaves behind. */
    public static final int TIME_ERASE_HOLE = 0xF00A0414;
    /** The world, darkened and pushed toward purple (multiplied in). */
    public static final int TIME_ERASE_GRADE = 0xFFB880EB;
    /** Space: the near-black base, the two nebula hazes, and the big stars' glows. */
    public static final int TIME_ERASE_SPACE = 0xFF030107;
    public static final int TIME_ERASE_NEBULA = 0xFF26104A;
    public static final int TIME_ERASE_NEBULA_RED = 0xFF3A0A2C;
    public static final int TIME_ERASE_STAR_PINK = 0xFFFF8CCC;
    public static final int TIME_ERASE_STAR_BLUE = 0xFF99B3FF;
    /** The jagged aura on the screen edges, from its root at the edge to its tip, and its dark speckles. */
    public static final int TIME_ERASE_AURA_ROOT = 0xFF73001A;
    public static final int TIME_ERASE_AURA_HOT = 0xFFFF2E6B;
    public static final int TIME_ERASE_AURA_TIP = 0xFFFF9ED2;
    public static final int TIME_ERASE_AURA_SPECKLE = 0xFF140008;

    // ---- King Crimson's Donut Punch and Bleeding
    /** Bleeding's colour in the effect list. */
    public static final int BLEEDING = 0xFF9E0B16;
    /** A drop of blood dripping from a bleeding mob or player. */
    public static final int BLEED_DRIP = 0xFF8A0610;
    /** The spray of blood out of the target's back when a Donut Punch goes through. */
    public static final int DONUT_PUNCH_SPRAY = 0xFFB0101C;

    // ---- King Crimson's Epitaph (the user's view)
    /** The red pulse on the screen edges while Epitaph is open. */
    public static final int EPITAPH_PULSE = 0xFFD01030;
    /** The flash when Epitaph dodges a hit. */
    public static final int EPITAPH_FLASH = 0xFFFF4A6E;
    /** The ring of dots round Epitaph's face at the top of the screen: the time left, and the time gone. */
    public static final int EPITAPH_RING_LEFT = 0xFFFF3355;
    public static final int EPITAPH_RING_GONE = 0x66300810;
    /** The time left's inner and outer edge pixels, in the pixel-art ring. */
    public static final int EPITAPH_RING_EDGE = 0xFFA81430;
    /** The red afterimage Stand users see where the user was before Epitaph's dodge. */
    public static final int EPITAPH_AFTERIMAGE = 0xFFE8325A;

    // ---- Made in Heaven's Accelerated Rush
    /** The beams of light its dashes leave: all white (the user's ask), a white middle in a white glow and halo. */
    public static final int ACCELERATED_RUSH_CORE = 0xFFFFFFFF;
    public static final int ACCELERATED_RUSH_GLOW = 0xFFFFFFFF;
    public static final int ACCELERATED_RUSH_HALO = 0xFFFAFCFF;
    /**
     * The sparks where a dash hits something, and the burst where the user vanishes and comes back: the light blue at
     * the base of Made in Heaven's feathers (the user's ask; FEATHER_BASE in tools/made_in_heaven).
     */
    public static final int ACCELERATED_RUSH_SPARK = 0xFFC4EEE2;
    /** Sparks where Made in Heaven's Rapid Strikes land: the same light blue as the rush's. */
    public static final int RAPID_STRIKES_SPARK = 0xFFC4EEE2;
    /**
     * Afterimages: the see-through copy of the user where a dodged hit lands, in the feathers' light blue (alpha: how
     * solid it is at the brightest of its flicker).
     */
    public static final int AFTERIMAGE = 0xB0C4EEE2;
    /** The dust it breaks into: the same light blue, like the rush's. */
    public static final int AFTERIMAGE_DUST = 0xFFC4EEE2;
    /** The knives' trails of light: white like the rush's beams. */
    public static final int KNIFE_TRAIL = 0xFFFFFFFF;
    /** The user's screen during it, all white like the beams (the user's ask): the speed lines from the edges, the edge
     *  glow and the flash at both ends. */
    public static final int ACCELERATED_RUSH_LINES = 0xFFFFFFFF;
    public static final int ACCELERATED_RUSH_EDGE = 0xFFFFFFFF;
    public static final int ACCELERATED_RUSH_FLASH = 0xFFFFFFFF;
    /** Universe Reset: a hit stored for the reset (a small mint spark on the target). */
    public static final int UNIVERSE_RESET_MARK = 0xFFC4EEE2;
    /** Universe Reset: the burst on each target as its stored hits land at the reset. */
    public static final int UNIVERSE_RESET_BURST = 0xFFE8FFF8;
    /** Universe Reset: the white flash every player sees at the reset. */
    public static final int UNIVERSE_RESET_FLASH = 0xFFFFFFFF;
    /** The trail Made in Heaven's user leaves while Accelerated World or Universe Reset speeds them up: a whitish light
     * blue, not white (the user's ask), paler in the middle. */
    public static final int SPEED_TRAIL_CORE = 0xFFD6F1FF;
    public static final int SPEED_TRAIL_GLOW = 0xFFB3E3FF;
    public static final int SPEED_TRAIL_HALO = 0xFF9CD9FF;
    /** The racing clock (Accelerated World and Universe Reset, on the user's screen): the hour and minute hands, the red
     * second hand and the gold cap over them (tools/racing_clock/make_racing_clock.py draws them the same). */
    public static final int RACING_CLOCK_HAND = 0xFF1E1A22;
    public static final int RACING_CLOCK_SECOND_HAND = 0xFFCE2834;
    public static final int RACING_CLOCK_CAP = 0xFFECBA3A;
    public static final int RACING_CLOCK_CAP_LIGHT = 0xFFFFE882;
    /** The racing clock's ring of time left: light blue like the speed trail. */
    public static final int RACING_CLOCK_RING_LEFT = 0xFF9CD9FF;
    public static final int RACING_CLOCK_RING_EDGE = 0xFF4A8FC8;
    public static final int RACING_CLOCK_RING_GONE = 0x66102838;

    /** The Training Dummy's readouts: the total over its head, the hit list's header, each hit's damage (after armor),
     * its damage before armor and what did it; and its menu's text (vanilla's label grey). */
    public static final int TRAINING_DUMMY_TOTAL = 0xFFFFD25A;
    public static final int TRAINING_DUMMY_HEADER = 0xFFFFFFFF;
    public static final int TRAINING_DUMMY_HIT = 0xFFFF6B5E;
    public static final int TRAINING_DUMMY_BEFORE_ARMOR = 0xFFA0A0A0;
    public static final int TRAINING_DUMMY_LABEL = 0xFFD8D8D8;
    public static final int TRAINING_DUMMY_MENU_TEXT = 0xFF404040;

    /** Each Stand tier's colour: a Stand Disc's name and the tier in its tooltip (S gold, A red, down to F grey). */
    public static final int TIER_F = 0xFF9A9A9A;
    public static final int TIER_D = 0xFF5FC8C8;
    public static final int TIER_C = 0xFF5F9BFF;
    public static final int TIER_B = 0xFFB27CFF;
    public static final int TIER_A = 0xFFFF5A6E;
    public static final int TIER_S = 0xFFFFC83C;

    // ---- Omamori: the outline of whoever its holder looks at (vanilla's glow outline; its alpha is unused)
    /** Protected from its holder's Wonder of U. */
    public static final int OMAMORI_PROTECTED = 0xFF55FF55;
    /** Not protected. */
    public static final int OMAMORI_NOT_PROTECTED = 0xFFFF5555;

    // ---- The Stand Compendium (a Patchouli book: dark ink on cream paper)
    /**
     * The book's tier colours (the user's picks): F blue, D green, C yellow, B orange, A red, S white, cool to hot, and
     * S "mystical". Each tier's ink on the paper, darkened so it reads on cream (S's ink is {@link #BOOK_PRISM} going
     * round; this is where it starts).
     */
    public static final int BOOK_TIER_F = 0xFF2F6BE0;
    public static final int BOOK_TIER_D = 0xFF2E9A3A;
    public static final int BOOK_TIER_C = 0xFFC49300;
    public static final int BOOK_TIER_B = 0xFFE06A00;
    public static final int BOOK_TIER_A = 0xFFD4202F;
    public static final int BOOK_TIER_S = 0xFF8C8CB4;
    /**
     * Each tier's anime-style card, badge and banner, like a gacha game's: {light, main, dark}, a gradient from light
     * (top) to main (bottom) inside a dark border. S is pearl white, with {@link #BOOK_PRISM}'s sheen sweeping across.
     */
    public static final int[] BOOK_CARD_F = {0xFF8EC2FF, 0xFF3C82F0, 0xFF163E9A};
    public static final int[] BOOK_CARD_D = {0xFF9BEF8A, 0xFF3FC04E, 0xFF17702A};
    public static final int[] BOOK_CARD_C = {0xFFFFF08A, 0xFFFFCC1A, 0xFFA87A00};
    public static final int[] BOOK_CARD_B = {0xFFFFC78A, 0xFFFF8C1A, 0xFFA84700};
    public static final int[] BOOK_CARD_A = {0xFFFF8C8C, 0xFFEE2A3E, 0xFF8A0F1E};
    public static final int[] BOOK_CARD_S = {0xFFFFFFFF, 0xFFE4E6F8, 0xFF8E94C4};
    /** The "All Stands" tab and banner: the book's purple under bands of every tier's colour. */
    public static final int[] BOOK_CARD_ALL = {0xFF5A2A7A, 0xFF3A1850, 0xFF1C0A28};
    /** S tier's rainbow: its ink on the paper goes round it, and its sheen is a band of it. */
    public static final int[] BOOK_PRISM = {0xFFFF4D6A, 0xFFFF9A3C, 0xFFFFE14D, 0xFF5BE36B, 0xFF4DD2FF, 0xFF6C7BFF, 0xFFC36BFF};
    /** The cards' diagonal stripes, their S sheen's alpha, their drop shadow, a sparkle. */
    public static final int BOOK_CARD_STRIPES = 0x30FFFFFF;
    public static final int BOOK_CARD_SHEEN_ALPHA = 0x90000000;
    public static final int BOOK_CARD_SHADOW = 0x38000000;
    public static final int BOOK_CARD_SPARKLE = 0xFFFFFFFF;
    /** The strip under a card's Stand with its name, and text on the cards (white, outlined black). */
    public static final int BOOK_CARD_NAME_STRIP = 0xB0140A1C;
    public static final int BOOK_CARD_TEXT = 0xFFFFFFFF;
    public static final int BOOK_CARD_TEXT_OUTLINE = 0xFF000000;
    /** A card or tab under the mouse: its border. A tab not open is dimmed by this. */
    public static final int BOOK_CARD_HOVER = 0xFFFFFFFF;
    public static final int BOOK_TAB_DIM = 0x70000000;
    /** The gallery's empty slot, where a tier has no Stands yet. */
    public static final int BOOK_EMPTY_SLOT = 0x30705A46;
    /** Small print: a Stand's number, its user, the stat names. */
    public static final int BOOK_SOFT_TEXT = 0xFF6B5B4B;
    /** A Stand you never had: its "???", and its stat card's shape. */
    public static final int BOOK_SILHOUETTE = 0xFF1E1A22;
    /**
     * What a Stand the player never had is drawn in: its model's every colour multiplied by this, glow too, so black
     * makes a flat shadow (anything lighter let its details and glowing parts show through).
     */
    public static final int BOOK_SILHOUETTE_MODEL = 0xFF000000;
    /** The stat card: its rings and spokes, and the Stand's shape on it (filled see-through, then outlined). */
    public static final int BOOK_STAT_GRID = 0x55705A46;
    public static final int BOOK_STAT_FILL_ALPHA = 0x70000000;
    /** A key's little box on the moves page. */
    public static final int BOOK_KEY_BOX = 0xFFE8DCC0;
    public static final int BOOK_KEY_EDGE = 0xFF8A7558;
    /** A moves page row under the mouse. */
    public static final int BOOK_ROW_HOVER = 0x22000000;

    /** Wonder of U's Calamity: the effects' colours (Twisted Ankle, Cramp). */
    public static final int TWISTED_ANKLE = 0xFF9A6A3C;
    public static final int CRAMP = 0xFF3C5FA0;
    /**
     * The faint dark stream only Wonder of U's user sees trailing behind whoever chases them: dust from the first colour
     * (a meter just started) to the second (about to strike).
     */
    public static final int CALAMITY_STREAM = 0xFF2A1430;
    public static final int CALAMITY_STREAM_FULL = 0xFF6A1020;
    /** Calamity's raindrops as they go through someone: their blood. */
    public static final int CALAMITY_BLOOD = 0xFF8A0610;
    /** Wonder of U's Akefu Step: the puff where its user steps from and to (the maroon of its suit). */
    public static final int AKEFU_STEP_PUFF = 0xFF5A1E2C;
    /** Flow of Calamity: the dark red pulsing at its user's screen edges, and its flash as the disasters strike. */
    public static final int FLOW_OF_CALAMITY_EDGE = 0xFF5C0A16;
    public static final int FLOW_OF_CALAMITY_FLASH = 0xFF8A0C1E;

    private ModColors() {}
}
