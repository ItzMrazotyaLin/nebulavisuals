package me.itzmr.nebulavisuals.module.utilities;

import me.itzmr.nebulavisuals.module.Category;
import me.itzmr.nebulavisuals.module.ModuleManager;
import me.itzmr.nebulavisuals.module.StringSetting;
import me.itzmr.nebulavisuals.module.VisualModule;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.CharacterVisitor;
import net.minecraft.text.MutableText;
import net.minecraft.text.OrderedText;
import net.minecraft.text.StringVisitable;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.text.TextContent;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Модуль Streamer Mode (категория Utilities):
 * скрывает реальный никнейм игрока в чате, Tab-листе, скорборде, неймтегах и HUD,
 * заменяя его на настраиваемый псевдоним с сохранением цветов, градиентов и событий клика.
 */
public class StreamerModeModule extends VisualModule {
    private static final String DEFAULT_SPOOF_NAME = "NebulaUser";
    private static final ThreadLocal<Integer> SUPPRESS_DEPTH = ThreadLocal.withInitial(() -> 0);

    public final StringSetting spoofName = new StringSetting(
            "Spoof Name",
            "Custom replacement username shown instead of your real name",
            DEFAULT_SPOOF_NAME,
            32,
            DEFAULT_SPOOF_NAME
    );

    public StreamerModeModule() {
        super("Streamer Mode", "Hides your real username across chat, Tab, scoreboard, nametags, and HUD", Category.UTILITIES, false);
        addSettings(spoofName);
    }

    public static void beginSuppress() {
        SUPPRESS_DEPTH.set(SUPPRESS_DEPTH.get() + 1);
    }

    public static void endSuppress() {
        int cur = SUPPRESS_DEPTH.get();
        if (cur <= 1) {
            SUPPRESS_DEPTH.remove();
        } else {
            SUPPRESS_DEPTH.set(cur - 1);
        }
    }

    public static boolean isSpoofSuppressed() {
        return SUPPRESS_DEPTH.get() > 0;
    }

    public static boolean isActive() {
        if (isSpoofSuppressed()) {
            return false;
        }
        StreamerModeModule module = ModuleManager.getStreamerModeModule();
        if (module == null || !module.isEnabled()) {
            return false;
        }
        MinecraftClient mc = MinecraftClient.getInstance();
        return mc != null && mc.player != null && mc.world != null;
    }

    public static String getSpoofName() {
        StreamerModeModule module = ModuleManager.getStreamerModeModule();
        if (module == null) {
            return DEFAULT_SPOOF_NAME;
        }
        String raw = module.spoofName.getValue();
        return (raw == null || raw.isEmpty()) ? DEFAULT_SPOOF_NAME : raw;
    }

    private static List<String> getRealTargets(String replacement) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.player == null || mc.world == null) {
            return List.of();
        }
        String sessionName = mc.getSession() != null ? mc.getSession().getUsername() : null;
        String playerName = mc.player.getName() != null ? mc.player.getName().getString() : null;
        String profileName = mc.player.getGameProfile() != null ? mc.player.getGameProfile().name() : null;

        List<String> targets = new ArrayList<>(3);
        addTargetIfValid(targets, sessionName, replacement);
        addTargetIfValid(targets, playerName, replacement);
        addTargetIfValid(targets, profileName, replacement);
        if (targets.size() > 1) {
            targets.sort((a, b) -> Integer.compare(b.length(), a.length()));
        }
        return targets;
    }

    private static void addTargetIfValid(List<String> targets, String candidate, String replacement) {
        if (candidate == null || candidate.isBlank() || candidate.equalsIgnoreCase(replacement)) {
            return;
        }
        for (String existing : targets) {
            if (existing.equalsIgnoreCase(candidate)) {
                return;
            }
        }
        targets.add(candidate);
    }

    public static String spoofString(String input) {
        if (input == null || input.isEmpty() || !isActive()) {
            return input;
        }
        String replacement = getSpoofName();
        List<String> targets = getRealTargets(replacement);
        if (targets.isEmpty() || !containsAnyIgnoreCase(input, targets)) {
            return input;
        }

        StringBuilder out = new StringBuilder(input.length() + 8);
        int len = input.length();
        int i = 0;
        while (i < len) {
            String matched = matchTargetAt(input, i, targets);
            if (matched != null) {
                out.append(replacement);
                i += matched.length();
            } else {
                out.append(input.charAt(i));
                i++;
            }
        }
        return out.toString();
    }

    public static Text spoofText(Text input) {
        if (input == null || input instanceof SpoofedText || !isActive()) {
            return input;
        }
        String replacement = getSpoofName();
        List<String> targets = getRealTargets(replacement);
        if (targets.isEmpty()) {
            return input;
        }
        String plain = input.getString();
        if (!containsAnyIgnoreCase(plain, targets)) {
            return input;
        }

        List<Integer> cps = new ArrayList<>(plain.length());
        List<Style> styles = new ArrayList<>(plain.length());
        input.visit((style, part) -> {
            appendCodePoints(part, style, cps, styles);
            return Optional.empty();
        }, Style.EMPTY);

        if (cps.isEmpty()) {
            return input;
        }
        StyledCodePointBuffer replaced = replaceCodePoints(cps, styles, targets, replacement);
        if (!replaced.changed) {
            return input;
        }
        return new SpoofedText(buildMutableText(replaced.codePoints, replaced.styles));
    }

    public static StringVisitable spoofStringVisitable(StringVisitable input) {
        if (input == null || input instanceof SpoofedText || !isActive()) {
            return input;
        }
        if (input instanceof Text text) {
            return spoofText(text);
        }
        String replacement = getSpoofName();
        List<String> targets = getRealTargets(replacement);
        if (targets.isEmpty()) {
            return input;
        }
        String plain = input.getString();
        if (!containsAnyIgnoreCase(plain, targets)) {
            return input;
        }

        List<Integer> cps = new ArrayList<>(plain.length());
        List<Style> styles = new ArrayList<>(plain.length());
        input.visit((style, part) -> {
            appendCodePoints(part, style, cps, styles);
            return Optional.empty();
        }, Style.EMPTY);

        if (cps.isEmpty()) {
            return input;
        }
        StyledCodePointBuffer replaced = replaceCodePoints(cps, styles, targets, replacement);
        if (!replaced.changed) {
            return input;
        }
        return new SpoofedText(buildMutableText(replaced.codePoints, replaced.styles));
    }

    public static OrderedText spoofOrderedText(OrderedText input) {
        if (input == null || input instanceof SpoofedOrderedText || !isActive()) {
            return input;
        }
        String replacement = getSpoofName();
        List<String> targets = getRealTargets(replacement);
        if (targets.isEmpty()) {
            return input;
        }

        List<Integer> cps = new ArrayList<>(32);
        List<Style> styles = new ArrayList<>(32);
        StringBuilder plain = new StringBuilder(32);
        input.accept((index, style, codePoint) -> {
            cps.add(codePoint);
            styles.add(style);
            plain.appendCodePoint(codePoint);
            return true;
        });

        if (cps.isEmpty() || !containsAnyIgnoreCase(plain, targets)) {
            return input;
        }

        StyledCodePointBuffer replaced = replaceCodePoints(cps, styles, targets, replacement);
        if (!replaced.changed) {
            return input;
        }
        return new SpoofedOrderedText(replaced.codePoints, replaced.styles);
    }

    private static void appendCodePoints(String part, Style style, List<Integer> cps, List<Style> styles) {
        int i = 0;
        int len = part.length();
        while (i < len) {
            int cp = part.codePointAt(i);
            cps.add(cp);
            styles.add(style);
            i += Character.charCount(cp);
        }
    }

    private static StyledCodePointBuffer replaceCodePoints(List<Integer> cps, List<Style> styles,
                                                           List<String> targets, String replacement) {
        int[][] targetCps = new int[targets.size()][];
        for (int t = 0; t < targets.size(); t++) {
            targetCps[t] = toLowerCodePoints(targets.get(t));
        }
        int[] repCps = replacement.codePoints().toArray();

        int srcLen = cps.size();
        List<Integer> outCps = new ArrayList<>(srcLen + 8);
        List<Style> outStyles = new ArrayList<>(srcLen + 8);
        boolean changed = false;

        int i = 0;
        while (i < srcLen) {
            int matchedTargetLen = -1;
            for (int[] tCps : targetCps) {
                if (tCps.length > 0 && i + tCps.length <= srcLen && matchesCodePointsIgnoreCase(cps, i, tCps)) {
                    matchedTargetLen = tCps.length;
                    break;
                }
            }

            if (matchedTargetLen > 0) {
                changed = true;
                int repLen = repCps.length;
                for (int k = 0; k < repLen; k++) {
                    int styleIdx = i + Math.min(matchedTargetLen - 1, (k * matchedTargetLen) / Math.max(1, repLen));
                    outCps.add(repCps[k]);
                    outStyles.add(styles.get(styleIdx));
                }
                i += matchedTargetLen;
            } else {
                outCps.add(cps.get(i));
                outStyles.add(styles.get(i));
                i++;
            }
        }

        int[] finalCps = new int[outCps.size()];
        Style[] finalStyles = new Style[outStyles.size()];
        for (int k = 0; k < finalCps.length; k++) {
            finalCps[k] = outCps.get(k);
            finalStyles[k] = outStyles.get(k);
        }
        return new StyledCodePointBuffer(finalCps, finalStyles, changed);
    }

    private static MutableText buildMutableText(int[] cps, Style[] styles) {
        MutableText root = Text.empty();
        if (cps.length == 0) {
            return root;
        }
        StringBuilder run = new StringBuilder();
        Style runStyle = styles[0];
        for (int i = 0; i < cps.length; i++) {
            Style s = styles[i];
            if (!Objects.equals(runStyle, s) && !run.isEmpty()) {
                root.append(Text.literal(run.toString()).setStyle(runStyle));
                run.setLength(0);
                runStyle = s;
            }
            run.appendCodePoint(cps[i]);
        }
        if (!run.isEmpty()) {
            root.append(Text.literal(run.toString()).setStyle(runStyle));
        }
        return root;
    }

    private static int[] toLowerCodePoints(String s) {
        return s.codePoints().map(Character::toLowerCase).toArray();
    }

    private static boolean matchesCodePointsIgnoreCase(List<Integer> cps, int offset, int[] lowerTarget) {
        for (int j = 0; j < lowerTarget.length; j++) {
            if (Character.toLowerCase(cps.get(offset + j)) != lowerTarget[j]) {
                return false;
            }
        }
        return true;
    }

    private static boolean containsAnyIgnoreCase(CharSequence text, List<String> targets) {
        int textLen = text.length();
        for (String target : targets) {
            int tLen = target.length();
            if (tLen == 0 || tLen > textLen) {
                continue;
            }
            char firstLower = Character.toLowerCase(target.charAt(0));
            char firstUpper = Character.toUpperCase(target.charAt(0));
            for (int i = 0; i <= textLen - tLen; i++) {
                char c = text.charAt(i);
                if ((c == firstLower || c == firstUpper) && regionMatchesIgnoreCase(text, i, target)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static String matchTargetAt(String text, int offset, List<String> targets) {
        for (String target : targets) {
            int tLen = target.length();
            if (offset + tLen <= text.length() && text.regionMatches(true, offset, target, 0, tLen)) {
                return target;
            }
        }
        return null;
    }

    private static boolean regionMatchesIgnoreCase(CharSequence text, int offset, String target) {
        int tLen = target.length();
        for (int j = 0; j < tLen; j++) {
            char a = text.charAt(offset + j);
            char b = target.charAt(j);
            if (a != b && Character.toLowerCase(a) != Character.toLowerCase(b)) {
                return false;
            }
        }
        return true;
    }

    private record StyledCodePointBuffer(int[] codePoints, Style[] styles, boolean changed) {}

    public static final class SpoofedOrderedText implements OrderedText {
        private final int[] codePoints;
        private final Style[] styles;
        private final OrderedText delegate;

        private SpoofedOrderedText(int[] codePoints, Style[] styles) {
            this.codePoints = codePoints;
            this.styles = styles;
            this.delegate = null;
        }

        private SpoofedOrderedText(OrderedText delegate) {
            this.codePoints = null;
            this.styles = null;
            this.delegate = delegate;
        }

        @Override
        public boolean accept(CharacterVisitor visitor) {
            if (delegate != null) {
                return delegate.accept(visitor);
            }
            for (int i = 0; i < codePoints.length; i++) {
                if (!visitor.accept(i, styles[i], codePoints[i])) {
                    return false;
                }
            }
            return true;
        }
    }

    public static final class SpoofedText implements Text {
        private final MutableText delegate;
        private OrderedText cachedOrdered;

        private SpoofedText(MutableText delegate) {
            this.delegate = delegate;
        }

        @Override
        public Style getStyle() {
            return delegate.getStyle();
        }

        @Override
        public TextContent getContent() {
            return delegate.getContent();
        }

        @Override
        public List<Text> getSiblings() {
            return delegate.getSiblings();
        }

        @Override
        public String getString() {
            return delegate.getString();
        }

        @Override
        public OrderedText asOrderedText() {
            if (cachedOrdered == null) {
                cachedOrdered = new SpoofedOrderedText(delegate.asOrderedText());
            }
            return cachedOrdered;
        }

        @Override
        public <T> Optional<T> visit(StyledVisitor<T> styledVisitor, Style style) {
            return delegate.visit(styledVisitor, style);
        }

        @Override
        public <T> Optional<T> visit(Visitor<T> visitor) {
            return delegate.visit(visitor);
        }

        @Override
        public MutableText copyContentOnly() {
            return delegate.copyContentOnly();
        }

        @Override
        public MutableText copy() {
            return delegate.copy();
        }
    }
}
