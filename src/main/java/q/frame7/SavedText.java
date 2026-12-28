package q.frame7;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.FormattedCharSink;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;

public final class SavedText implements FormattedCharSequence {
    public static boolean enabled = true;
    private static final int LIFETIME = 20;
    private static final int LAYOUTS = 4;

    private static int fonts;

    private final FormattedCharSequence text;
    private final int width;
    private final Language language;
    private final int madeWith = fonts;
    private final long until;
    private final boolean scrambled;
    private final Layout[] layouts = new Layout[LAYOUTS];
    private int next;

    private static final class Layout implements Font.PreparedText {
        private final float x;
        private final float y;
        private final int color;
        private final boolean shadow;
        private final int background;
        private final Font.PreparedText text;
        private final @Nullable LetterMesh letters;

        private Layout(float x, float y, int color, boolean shadow, int background, Font.PreparedText text) {
            this.x = x;
            this.y = y;
            this.color = color;
            this.shadow = shadow;
            this.background = background;
            this.text = text;
            this.letters = LetterMesh.of(text);
        }

        @Override
        public void visit(Font.GlyphVisitor visitor) {
            if (this.letters != null && visitor instanceof LetterMesh.Writer writer) {
                this.letters.write(writer);
            } else {
                this.text.visit(visitor);
            }
        }

        @Override
        public @Nullable ScreenRectangle bounds() {
            return this.text.bounds();
        }
    }

    public interface Owner {
        @Nullable
        SavedText frame7$saved();

        void frame7$saved(SavedText saved);

        boolean frame7$kept();

        void frame7$keep();
    }

    private SavedText(Font font, Component name) {
        this.text = name.getVisualOrderText();
        this.width = font.width(name);
        this.language = Language.getInstance();
        this.until = RenderCache.tick + LIFETIME + (System.identityHashCode(name) & 15);
        this.scrambled = !this.text.accept((position, style, codepoint) -> !style.isObfuscated());
    }

    private static long names = 1L;

    public static void namesChanged() {
        names++;
    }

    public static long version() {
        return names;
    }

    public static boolean isCurrent(Entity entity, long version) {
        return RenderCache.enabled && enabled && version == names && entity instanceof Player;
    }

    public static @Nullable Component again(@Nullable Component name) {
        if (name instanceof Owner owner) {
            owner.frame7$keep();
        }

        return name;
    }

    public static @Nullable Component sameOrNew(@Nullable Component last, @Nullable Component name) {
        if (RenderCache.enabled && enabled && name != null && last instanceof Owner owner && last.equals(name)) {
            owner.frame7$keep();
            return last;
        }

        return name;
    }

    public static @Nullable SavedText of(Font font, Component name) {
        if (!RenderCache.enabled || !enabled || !(name instanceof Owner owner) || !owner.frame7$kept()) {
            return null;
        }

        SavedText saved = owner.frame7$saved();
        if (saved == null || saved.madeWith != fonts || RenderCache.tick >= saved.until || saved.language != Language.getInstance()) {
            saved = new SavedText(font, name);
            owner.frame7$saved(saved);
        }

        return saved;
    }

    public static void fontsChanged() {
        fonts++;
    }

    public int width() {
        return this.width;
    }

    public Font.@Nullable PreparedText layout(Font font, float x, float y, int color, boolean shadow, int background) {
        if (this.scrambled || this.madeWith != fonts) {
            return null;
        }

        for (Layout layout : this.layouts) {
            if (layout != null && layout.x == x && layout.y == y && layout.color == color && layout.shadow == shadow && layout.background == background) {
                return layout;
            }
        }

        Font.PreparedText prepared = font.prepareText(this.text, x, y, color, shadow, false, background);
        Layout layout = new Layout(x, y, color, shadow, background, prepared);
        this.layouts[this.next] = layout;
        this.next = (this.next + 1) % LAYOUTS;
        return layout;
    }

    @Override
    public boolean accept(FormattedCharSink output) {
        return this.text.accept(output);
    }
}
