package com.diseasemod.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

/**
 * Клиентское состояние Амнезии и маскировка координат / ориентиров на экране F3.
 * Методы фильтрации строк не обращаются к Minecraft.getInstance(), чтобы их можно было гонять в JUnit-тестах.
 */
public final class AmnesiaTracker {
    public static volatile boolean active = false;

    private AmnesiaTracker() {}

    public static boolean isActive() {
        if (!active) {
            return false;
        }
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        return player != null && !player.isCreative() && !player.isSpectator();
    }

    public static List<String> filterDebugLines(List<String> lines) {
        if (lines == null || lines.isEmpty()) {
            return lines;
        }
        List<String> out = new ArrayList<>(lines.size());
        for (String line : lines) {
            out.add(maskDebugLine(line));
        }
        return out;
    }

    public static String maskDebugLine(String line) {
        if (line == null || line.isEmpty()) {
            return line;
        }
        int idx = 0;
        while (idx + 1 < line.length() && line.charAt(idx) == '\u00A7') {
            idx += 2;
        }
        String prefix = line.substring(0, idx);
        String plain = line.substring(idx);
        if (plain.startsWith("XYZ:")) {
            return prefix + "XYZ: ??? / ??? / ???";
        }
        if (plain.startsWith("Block:")) {
            return prefix + "Block: ??? ??? ???";
        }
        if (plain.startsWith("Chunk:")) {
            return prefix + "Chunk: ??? ??? ???";
        }
        if (plain.startsWith("Section-relative:")) {
            return prefix + "Section-relative: ??? ??? ???";
        }
        if (plain.startsWith("Facing:")) {
            return prefix + "Facing: ??? (??? / ???)";
        }
        if (plain.startsWith("Targeted Block:")) {
            return prefix + "Targeted Block: ???, ???, ???";
        }
        if (plain.startsWith("Targeted Fluid:")) {
            return prefix + "Targeted Fluid: ???, ???, ???";
        }
        if (plain.startsWith("CH ")) {
            return prefix + "CH: ???";
        }
        if (plain.startsWith("SH ")) {
            return prefix + "SH: ???";
        }
        return line;
    }
}
