package com.diseasemod.client;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.network.chat.contents.TranslatableContents;

public final class StutterTracker {
    public static volatile Set<UUID> ids = Set.of();
    public static volatile UUID currentSender = null;

    private static final Set<String> CHAT_KEYS = Set.of(
            "chat.type.text",
            "chat.type.text.narrate",
            "chat.type.emote",
            "chat.type.announcement",
            "commands.message.display.incoming",
            "commands.message.display.outgoing",
            "chat.type.team.text"
    );

    private StutterTracker() {}

    public static boolean isStuttering(UUID uuid) {
        return uuid != null && ids != null && ids.contains(uuid);
    }

    public static String stutter(String text) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        StringBuilder sb = new StringBuilder();
        String[] words = text.split(" ", -1);
        for (int i = 0; i < words.length; i++) {
            if (i > 0) {
                sb.append(' ');
            }
            String w = words[i];
            if (w.length() > 1 && Character.isLetter(w.charAt(0)) && rnd.nextInt(100) < 60) {
                String first = w.substring(0, 1);
                sb.append(first).append('-');
                if (rnd.nextBoolean()) {
                    sb.append(first).append('-');
                }
            }
            sb.append(w);
        }
        return sb.toString();
    }

    public static Component processComponent(Component message) {
        if (message == null || ids == null || ids.isEmpty()) {
            return message;
        }

        UUID sender = currentSender;

        // If message is TranslatableContents (chat, /me, /say, /msg, /teammsg — ignore death/advancement messages)
        if (message.getContents() instanceof TranslatableContents tc) {
            String key = tc.getKey();
            if (!CHAT_KEYS.contains(key)) {
                return message;
            }
            Object[] args = tc.getArgs();
            if (sender == null) {
                sender = resolveTranslatableSender(key, args);
            }

            if (sender != null && isStuttering(sender) && args.length >= 2) {
                Object[] newArgs = args.clone();
                int targetIndex = newArgs.length - 1;
                if (newArgs[targetIndex] instanceof Component contentComp) {
                    newArgs[targetIndex] = stutterComponent(contentComp);
                } else if (newArgs[targetIndex] instanceof String contentStr) {
                    newArgs[targetIndex] = stutter(contentStr);
                }
                MutableComponent mutable = MutableComponent.create(
                        new TranslatableContents(tc.getKey(), tc.getFallback(), newArgs))
                        .withStyle(message.getStyle());
                for (Component sibling : message.getSiblings()) {
                    mutable.append(sibling);
                }
                return mutable;
            }
            return message;
        }

        String fullText = message.getString();
        if (sender == null) {
            if (fullText.startsWith("<") && fullText.contains("> ")) {
                int end = fullText.indexOf("> ");
                sender = lookupPlayerUuid(fullText.substring(1, end));
            }
        }

        if (sender != null && isStuttering(sender)) {
            if (!message.getSiblings().isEmpty()) {
                return stutterAfterPrefixComponent(message);
            }
            int prefixEnd = fullText.indexOf("> ");
            int colonIndex = fullText.indexOf(": ");
            int split = -1;
            if (prefixEnd != -1 && (colonIndex == -1 || prefixEnd < colonIndex)) {
                split = prefixEnd + 2;
            } else if (colonIndex != -1) {
                split = colonIndex + 2;
            }
            if (split != -1) {
                String prefix = fullText.substring(0, split);
                String body = fullText.substring(split);
                return Component.literal(prefix + stutter(body)).withStyle(message.getStyle());
            }
            return stutterComponent(message);
        }

        return message;
    }

    private static UUID resolveTranslatableSender(String key, Object[] args) {
        if ("commands.message.display.outgoing".equals(key)) {
            Minecraft mc = Minecraft.getInstance();
            if (mc != null && mc.player != null && isStuttering(mc.player.getUUID())) {
                return mc.player.getUUID();
            }
            return null;
        }
        int senderIdx = "chat.type.team.text".equals(key) ? 1 : 0;
        if (args.length > senderIdx && args[senderIdx] instanceof Component senderComp) {
            return lookupPlayerUuid(senderComp.getString());
        }
        return null;
    }

    private static UUID lookupPlayerUuid(String name) {
        if (name == null || name.isEmpty()) {
            return null;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.getConnection() != null) {
            var info = mc.getConnection().getPlayerInfo(name);
            if (info != null && isStuttering(info.getProfile().id())) {
                return info.getProfile().id();
            }
        }
        return null;
    }

    /** Сохраняет все цвета, ClickEvent и HoverEvent у нестандартных сообщений с префиксом игрока (">" или ":"). */
    private static Component stutterAfterPrefixComponent(Component root) {
        boolean[] seenPrefix = {false};
        Component res = stutterAfterPrefixRecursive(root, seenPrefix);
        return seenPrefix[0] ? res : stutterComponent(root);
    }

    private static Component stutterAfterPrefixRecursive(Component comp, boolean[] seenPrefix) {
        MutableComponent out;
        if (comp.getContents() instanceof PlainTextContents ptc) {
            String text = ptc.text();
            if (seenPrefix[0]) {
                out = Component.literal(stutter(text)).withStyle(comp.getStyle());
            } else {
                int prefixEnd = text.indexOf("> ");
                int colonIndex = text.indexOf(": ");
                int split = -1;
                if (prefixEnd != -1 && (colonIndex == -1 || prefixEnd < colonIndex)) {
                    split = prefixEnd + 2;
                } else if (colonIndex != -1) {
                    split = colonIndex + 2;
                }
                if (split != -1) {
                    seenPrefix[0] = true;
                    out = Component.literal(text.substring(0, split) + stutter(text.substring(split)))
                            .withStyle(comp.getStyle());
                } else {
                    out = Component.literal(text).withStyle(comp.getStyle());
                }
            }
        } else {
            out = MutableComponent.create(comp.getContents()).withStyle(comp.getStyle());
        }
        for (Component sibling : comp.getSiblings()) {
            out.append(stutterAfterPrefixRecursive(sibling, seenPrefix));
        }
        return out;
    }

    /** Рекурсивно заикает только текст, полностью сохраняя цвета, ClickEvent, HoverEvent и вложенные компоненты. */
    private static Component stutterComponent(Component comp) {
        MutableComponent out;
        if (comp.getContents() instanceof PlainTextContents ptc) {
            out = Component.literal(stutter(ptc.text())).withStyle(comp.getStyle());
        } else {
            out = MutableComponent.create(comp.getContents()).withStyle(comp.getStyle());
        }
        for (Component sibling : comp.getSiblings()) {
            out.append(stutterComponent(sibling));
        }
        return out;
    }
}
