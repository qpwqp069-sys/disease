package com.diseasemod.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

import com.diseasemod.ArmlessSyncPayload;
import com.diseasemod.Disease;
import com.diseasemod.DiseaseManager;
import com.diseasemod.DiseaseSyncPayload;
import com.diseasemod.Diseases;
import com.diseasemod.ModItems;
import com.diseasemod.StutterSyncPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public class DiseasesClient implements ClientModInitializer {
    private static volatile List<Disease> diseases = List.of();
    private static volatile boolean synced = false;
    private static volatile int ticksToNext = 0;
    private static volatile int ticksToReset = 0;

    private static final Random RNG = new Random();
    private static int spasmCooldown = 100;
    private static int schizoCooldown = 400;
    private static int epilepsyCooldown = 2400;
    private static int seizureTicks = 0;
    private static int narcoCooldown = 2400;
    private static int sleepTicks = 0;
    private static int hiccupCooldown = 400;
    private static int tickAge = 0;
    private static final int BANNER_TOTAL = 100; // баннер висит 5 секунд
    private static String bannerHeadKey = "hud.diseases.banner_title";
    private static String bannerTitleKey = "";
    private static int bannerTicks = 0;
    private static int paranoiaCooldown = 1500;
    private static int feverCooldown = 900;
    private static int feverTicks = 0;
    private static boolean clientFeverHot = false;
    private static float lastVertigoYaw = Float.NaN;
    private static float vertigoTurnBoost = 0f;
    private static boolean lastDeaf = false;
    private static volatile boolean panicking = false;
    private static int panicBeatTicks = 0;
    private static int panicPulse = 0;
    private static volatile int bloodSugar = DiseaseManager.NORMAL_SUGAR;
    private static volatile int sugarTrend = 0;
    private static volatile int bandageTicks = 0;
    private static volatile int sedativeTicks = 0;
    private static volatile int allergyGuardTicks = 0;
    private static volatile int inhalerTicks = 0;
    private static volatile int splintTicks = 0;
    private static volatile int elixirTicks = 0;
    private static volatile int memoryTicks = 0;
    private static volatile int feverCoolTicks = 0;

    private static boolean isEffectsEnabled(LocalPlayer player) {
        return player != null && !player.isCreative() && !player.isSpectator();
    }

    public static boolean isDeaf() {
        Minecraft mc = Minecraft.getInstance();
        return diseases.contains(Disease.DEAFNESS) && isEffectsEnabled(mc.player);
    }

    // Звуки для шизофрении (слышит только сам игрок; ленивая инициализация, чтобы класс грузился в JUnit)
    private static volatile SoundEvent[] phantomSoundsCache = null;

    private static SoundEvent[] phantomSounds() {
        SoundEvent[] arr = phantomSoundsCache;
        if (arr == null) {
            arr = new SoundEvent[]{
                    SoundEvents.ZOMBIE_AMBIENT,
                    SoundEvents.CREEPER_PRIMED,
                    SoundEvents.SKELETON_AMBIENT,
                    SoundEvents.ENDERMAN_STARE,
                    SoundEvents.WARDEN_HEARTBEAT
            };
            phantomSoundsCache = arr;
        }
        return arr;
    }

    @Override
    public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(DiseaseSyncPayload.ID, (payload, context) -> {
            List<Disease> out = new ArrayList<>();
            for (String id : payload.ids()) {
                Disease d = Disease.byId(id);
                if (d != null) {
                    out.add(d);
                }
            }
            // Баннер при получении новой болезни (не при входе в мир)
            List<Disease> old = diseases;
            if (synced) {
                for (Disease d : out) {
                    if (!old.contains(d)) {
                        bannerHeadKey = d.isPhobia() ? "hud.diseases.banner_title_phobia" : "hud.diseases.banner_title";
                        bannerTitleKey = d.titleKey();
                        bannerTicks = BANNER_TOTAL;
                    }
                }
            }
            diseases = out;
            resetInactiveEffectTimers(out);
            AlexiaScrambler.partial = !out.contains(Disease.ALEXIA);
            AlexiaScrambler.active = out.contains(Disease.ALEXIA) || out.contains(Disease.DYSLEXIA);
            ticksToNext = payload.ticksToNext();
            ticksToReset = payload.ticksToReset();
            panicking = payload.panicking();
            bloodSugar = payload.bloodSugar();
            sugarTrend = payload.sugarTrend();
            bandageTicks = payload.bandageTicks();
            sedativeTicks = payload.sedativeTicks();
            allergyGuardTicks = payload.allergyGuardTicks();
            inhalerTicks = payload.inhalerTicks();
            splintTicks = payload.splintTicks();
            elixirTicks = payload.elixirTicks();
            memoryTicks = payload.memoryTicks();
            feverCoolTicks = payload.feverCoolTicks();
            AmnesiaTracker.active = out.contains(Disease.AMNESIA) && memoryTicks <= 0;
            if (!panicking) {
                panicBeatTicks = 0;
            }
            synced = true;
        });

        // Кто из игроков без левой руки (чтобы не рисовать руку на модели)
        ClientPlayNetworking.registerGlobalReceiver(ArmlessSyncPayload.ID, (payload, context) ->
                ArmlessTracker.ids = new java.util.HashSet<>(payload.ids()));

        // Кто из игроков заикается (для отображения в чате)
        ClientPlayNetworking.registerGlobalReceiver(StutterSyncPayload.ID, (payload, context) ->
                StutterTracker.ids = new java.util.HashSet<>(payload.ids()));

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            diseases = List.of();
            synced = false;
            AlexiaScrambler.active = false;
            AlexiaScrambler.suspended = false;
            AmnesiaTracker.active = false;
            ArmlessTracker.ids = java.util.Set.of();
            StutterTracker.ids = java.util.Set.of();
            StutterTracker.currentSender = null;
            bannerTicks = 0;
            bannerHeadKey = "hud.diseases.banner_title";
            bannerTitleKey = "";
            panicking = false;
            panicBeatTicks = 0;
            panicPulse = 0;
            bloodSugar = DiseaseManager.NORMAL_SUGAR;
            sugarTrend = 0;
            bandageTicks = 0;
            sedativeTicks = 0;
            allergyGuardTicks = 0;
            inhalerTicks = 0;
            splintTicks = 0;
            elixirTicks = 0;
            memoryTicks = 0;
            feverCoolTicks = 0;
            seizureTicks = 0;
            sleepTicks = 0;
            feverTicks = 0;
            clientFeverHot = false;
            lastVertigoYaw = Float.NaN;
            vertigoTurnBoost = 0f;
            spasmCooldown = 100;
            schizoCooldown = 400;
            epilepsyCooldown = 2400;
            narcoCooldown = 2400;
            hiccupCooldown = 400;
            paranoiaCooldown = 1500;
            feverCooldown = 900;
            tickAge = 0;
            client.execute(() -> updateDeafness(client));
        });

        ClientTickEvents.END_CLIENT_TICK.register(DiseasesClient::clientTick);

        HudElementRegistry.attachElementBefore(
                VanillaHudElements.CHAT,
                Identifier.fromNamespaceAndPath(Diseases.MOD_ID, "disease_hud"),
                DiseasesClient::render);
    }

    static float vertigoMultiplier(boolean sneaking, double horizSpeed, boolean sprinting, boolean airborne, float turnBoost) {
        float base;
        if (sneaking) {
            base = 0.3f;
        } else if (horizSpeed < 0.02 && turnBoost < 0.05f && !airborne) {
            base = 0.35f;
        } else if (sprinting || airborne) {
            base = 1.6f;
        } else {
            base = 1.0f;
        }
        return Math.min(1.9f, base + turnBoost);
    }

    private static boolean isClientNearHeatSource(LocalPlayer player, ClientLevel level) {
        if (level == null) {
            return false;
        }
        if (level.dimension() == Level.NETHER) {
            return true;
        }
        BlockPos feet = player.blockPosition();
        BlockPos eyePos = BlockPos.containing(player.getX(), player.getEyeY(), player.getZ());
        if (level.dimensionType().hasSkyLight()
                && level.isBrightOutside()
                && !level.isRaining()
                && level.getBiome(feet).value().getBaseTemperature() >= 1.5f
                && level.canSeeSky(eyePos)) {
            return true;
        }
        for (int dx = -3; dx <= 3; dx++) {
            for (int dy = -2; dy <= 2; dy++) {
                for (int dz = -3; dz <= 3; dz++) {
                    BlockState bs = level.getBlockState(feet.offset(dx, dy, dz));
                    if (bs.is(BlockTags.FIRE) || bs.is(Blocks.LAVA) || bs.is(Blocks.MAGMA_BLOCK)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    static void resetInactiveEffectTimers(List<Disease> active) {
        if (!active.contains(Disease.EPILEPSY)) {
            seizureTicks = 0;
            epilepsyCooldown = 2400;
        }
        if (!active.contains(Disease.NARCOLEPSY)) {
            sleepTicks = 0;
            narcoCooldown = 2400;
        }
        if (!active.contains(Disease.FEVER)) {
            feverTicks = 0;
            feverCooldown = 900;
            clientFeverHot = false;
        }
        if (!active.contains(Disease.VERTIGO)) {
            lastVertigoYaw = Float.NaN;
            vertigoTurnBoost = 0f;
        }
        if (!active.contains(Disease.CEREBRAL_PALSY)) {
            spasmCooldown = 100;
        }
        if (!active.contains(Disease.SCHIZOPHRENIA)) {
            schizoCooldown = 400;
        }
        if (!active.contains(Disease.HICCUPS)) {
            hiccupCooldown = 400;
        }
        if (!active.contains(Disease.PARANOIA)) {
            paranoiaCooldown = 1500;
        }
    }

    // ===== Клиентские эффекты болезней =====
    private static void clientTick(Minecraft mc) {
        LocalPlayer player = mc.player;
        boolean effectsEnabled = isEffectsEnabled(player);
        AlexiaScrambler.suspended = !effectsEnabled;
        updateDeafness(mc);
        if (bannerTicks > 0) {
            bannerTicks--;
        }
        if (panicPulse > 0) {
            panicPulse--;
        }
        if (!effectsEnabled) {
            seizureTicks = 0;
            sleepTicks = 0;
            feverTicks = 0;
            panicBeatTicks = 0;
            panicPulse = 0;
            return;
        }
        List<Disease> list = diseases;
        if (list.isEmpty()) {
            seizureTicks = 0;
            sleepTicks = 0;
            feverTicks = 0;
            return;
        }
        if (mc.isPaused() || (mc.screen != null && !(mc.screen instanceof ChatScreen))) {
            return;
        }

        // Тремор: дрожит прицел (если не действует травяной эликсир; при сильной гипогликемии — лёгкая дрожь от слабости)
        if (list.contains(Disease.TREMOR) && elixirTicks <= 0) {
            shake(player, 0.5f);
        } else if (list.contains(Disease.DIABETES) && bloodSugar < 50) {
            shake(player, 0.35f);
        }

        // ДЦП: лёгкая дрожь, шаткая походка и редкие непроизвольные судороги
        if (list.contains(Disease.CEREBRAL_PALSY)) {
            shake(player, 0.3f);
            Vec3 v = player.getDeltaMovement();
            if (v.horizontalDistanceSqr() > 0.0004) {
                player.setDeltaMovement(
                        v.x + (RNG.nextFloat() - 0.5) * 0.03,
                        v.y,
                        v.z + (RNG.nextFloat() - 0.5) * 0.03);
            }
            if (--spasmCooldown <= 0) {
                spasmCooldown = 80 + RNG.nextInt(160);
                player.setYRot(player.getYRot() + (RNG.nextFloat() - 0.5f) * 30f);
                player.setXRot(Mth.clamp(player.getXRot() + (RNG.nextFloat() - 0.5f) * 14f, -90f, 90f));
                Vec3 v2 = player.getDeltaMovement();
                player.setDeltaMovement(
                        v2.x + (RNG.nextFloat() - 0.5) * 0.3,
                        v2.y,
                        v2.z + (RNG.nextFloat() - 0.5) * 0.3);
            }
        }

        // Шизофрения: звуки, которых нет у других игроков
        if (list.contains(Disease.SCHIZOPHRENIA) && --schizoCooldown <= 0) {
            schizoCooldown = 400 + RNG.nextInt(1000);
            ClientLevel level = mc.level;
            if (level != null) {
                double angle = RNG.nextDouble() * Math.PI * 2;
                double dist = 4 + RNG.nextDouble() * 6;
                double x = player.getX() + Math.cos(angle) * dist;
                double z = player.getZ() + Math.sin(angle) * dist;
                SoundEvent[] sounds = phantomSounds();
                SoundEvent sound = sounds[RNG.nextInt(sounds.length)];
                level.playLocalSound(x, player.getY(), z, sound, SoundSource.AMBIENT,
                        1.0f, 0.8f + RNG.nextFloat() * 0.4f, false);
            }
        }

        tickAge++;

        // Головокружение: сильнее при беге, прыжках и резких поворотах; тише в покое и на приседе
        if (list.contains(Disease.VERTIGO)) {
            float curYaw = player.getYRot();
            if (!Float.isNaN(lastVertigoYaw)) {
                float diff = Math.abs(Mth.wrapDegrees(curYaw - lastVertigoYaw));
                if (diff > 6f && diff < 90f) {
                    vertigoTurnBoost = Math.min(0.8f, vertigoTurnBoost + diff * 0.015f);
                }
            }
            vertigoTurnBoost *= 0.9f;
            float mult = vertigoMultiplier(
                    player.isShiftKeyDown(),
                    player.getDeltaMovement().horizontalDistance(),
                    player.isSprinting(),
                    !player.onGround(),
                    vertigoTurnBoost);
            player.setYRot(player.getYRot() + (float) Math.sin(tickAge * 0.07) * 0.35f * mult);
            player.setXRot(Mth.clamp(player.getXRot() + (float) Math.cos(tickAge * 0.05) * 0.25f * mult, -90f, 90f));
            lastVertigoYaw = player.getYRot();
        } else {
            lastVertigoYaw = Float.NaN;
            vertigoTurnBoost = 0f;
        }

        // Эпилепсия: редкие приступы (без мигания): замирание и сильная тряска
        if (list.contains(Disease.EPILEPSY)) {
            if (seizureTicks > 0) {
                seizureTicks--;
                shake(player, 6f);
                Vec3 v = player.getDeltaMovement();
                player.setDeltaMovement(0, v.y, 0);
            } else if (--epilepsyCooldown <= 0) {
                epilepsyCooldown = 1200 + RNG.nextInt(3600);
                seizureTicks = 80;
                player.displayClientMessage(
                        Component.translatable("msg.diseases.epilepsy_seizure").withStyle(ChatFormatting.RED), true);
            }
        } else {
            seizureTicks = 0;
        }

        // Нарколепсия: внезапно засыпаешь, замираешь и клонишь голову
        if (list.contains(Disease.NARCOLEPSY)) {
            if (sleepTicks > 0) {
                sleepTicks--;
                Vec3 v = player.getDeltaMovement();
                player.setDeltaMovement(0, v.y, 0);
                player.setXRot(Mth.lerp(0.08f, player.getXRot(), 60f));
            } else if (--narcoCooldown <= 0) {
                narcoCooldown = 1200 + RNG.nextInt(3600);
                sleepTicks = 100;
                player.displayClientMessage(
                        Component.translatable("msg.diseases.narcolepsy_sleep").withStyle(ChatFormatting.GRAY), true);
            }
        } else {
            sleepTicks = 0;
        }

        // Икота: периодический толчок камеры и звук
        if (list.contains(Disease.HICCUPS) && --hiccupCooldown <= 0) {
            hiccupCooldown = 300 + RNG.nextInt(600);
            player.setXRot(Mth.clamp(player.getXRot() - 5f, -90f, 90f));
            ClientLevel level = mc.level;
            if (level != null) {
                level.playLocalSound(player.getX(), player.getY(), player.getZ(),
                        Diseases.HICCUP_SOUND, SoundSource.PLAYERS, 0.9f, 0.95f + RNG.nextFloat() * 0.1f, false);
            }
        }

        // Паранойя: ложное сообщение "кто-то присоединился к игре" и звук рядом
        if (list.contains(Disease.PARANOIA) && --paranoiaCooldown <= 0) {
            paranoiaCooldown = 1200 + RNG.nextInt(2400);
            Component who = Component.translatable("paranoia.diseases.name." + (1 + RNG.nextInt(4)));
            player.displayClientMessage(
                    Component.translatable("multiplayer.player.joined", who).withStyle(ChatFormatting.YELLOW), false);
            ClientLevel lvl = mc.level;
            if (lvl != null) {
                double ang = RNG.nextDouble() * Math.PI * 2;
                SoundEvent[] sounds = phantomSounds();
                SoundEvent snd = sounds[RNG.nextInt(sounds.length)];
                lvl.playLocalSound(player.getX() + Math.cos(ang) * 3, player.getY(), player.getZ() + Math.sin(ang) * 3,
                        snd, SoundSource.AMBIENT, 0.5f, 0.8f + RNG.nextFloat() * 0.4f, false);
            }
        }

        // Лихорадка: в жаре (Незер, пустыня днём, у огня/лавы) озноб чаще и сильнее; эликсир и бутылочка воды охлаждают
        if (list.contains(Disease.FEVER) && elixirTicks <= 0 && feverCoolTicks <= 0) {
            if (tickAge % 20 == 0) {
                clientFeverHot = isClientNearHeatSource(player, mc.level);
            }
            if (feverTicks > 0) {
                feverTicks--;
                shake(player, clientFeverHot ? 2.8f : 2.2f);
            } else {
                feverCooldown -= clientFeverHot ? 2 : 1;
                if (feverCooldown <= 0) {
                    feverCooldown = 400 + RNG.nextInt(600);
                    feverTicks = clientFeverHot ? 140 : 120;
                    player.displayClientMessage(
                            Component.translatable("msg.diseases.fever_chills").withStyle(ChatFormatting.GRAY), true);
                }
            }
        } else {
            feverTicks = 0;
            clientFeverHot = false;
        }

        // Паническая атака: быстрое сердцебиение, пульсация краёв экрана и лёгкая дрожь в такт ударам
        if (panicking) {
            if (panicBeatTicks <= 0) {
                panicBeatTicks = 10;
                panicPulse = 9;
                ClientLevel lvl = mc.level;
                if (lvl != null) {
                    lvl.playLocalSound(player.getX(), player.getY(), player.getZ(),
                            Diseases.HEARTBEAT_SOUND, SoundSource.PLAYERS,
                            1.0f, 0.97f + RNG.nextFloat() * 0.06f, false);
                }
                shake(player, 0.7f);
            } else {
                panicBeatTicks--;
            }
        } else {
            panicBeatTicks = 0;
        }
    }

    // Глухота: громкость звуков снижается до 8% в SoundEngineMixin (настройки игры не трогаются)
    private static void updateDeafness(Minecraft mc) {
        boolean deaf = isDeaf();
        if (deaf != lastDeaf) {
            lastDeaf = deaf;
            mc.getSoundManager().refreshCategoryVolume(SoundSource.MASTER);
        }
    }

    private static void shake(LocalPlayer p, float amount) {
        p.setYRot(p.getYRot() + (RNG.nextFloat() - 0.5f) * amount * 2f);
        p.setXRot(Mth.clamp(p.getXRot() + (RNG.nextFloat() - 0.5f) * amount * 2f, -90f, 90f));
    }

    // ===== Интерфейс =====
    private static final int PANEL_BG = 0xA0101010;
    private static final int PANEL_BORDER = 0xFF7A1F1F;
    // Желаемый размер "пикселя" шрифта на экране. Меньше число = мельче текст.
    private static final float TARGET_TEXT_PIXELS = 1.7f;

    private static void panel(GuiGraphics g, int x1, int y1, int x2, int y2) {
        g.fill(x1, y1, x2, y2, PANEL_BG);
        g.fill(x1, y1, x2, y1 + 1, PANEL_BORDER);
        g.fill(x1, y2 - 1, x2, y2, PANEL_BORDER);
        g.fill(x1, y1, x1 + 1, y2, PANEL_BORDER);
        g.fill(x2 - 1, y1, x2, y2, PANEL_BORDER);
    }

    private static void render(GuiGraphics graphics, DeltaTracker tickCounter) {
        Minecraft mc = Minecraft.getInstance();
        if (!synced) {
            return;
        }
        boolean effectsEnabled = isEffectsEnabled(mc.player);
        AlexiaScrambler.suspended = !effectsEnabled;

        // Виньетки — часть "зрения", а не интерфейса: F1 их не отключает (в Креативе/Спектаторе не рисуются).
        if (effectsEnabled && diseases.contains(Disease.TUNNEL_VISION)) {
            drawTunnelVision(graphics);
        }
        if (effectsEnabled && panicPulse > 0) {
            drawPanicPulse(graphics);
        }

        if (mc.options.hideGui) {
            return;
        }

        // Масштаб подстраивается под "Масштаб интерфейса" в настройках игры
        float guiScale = (float) mc.getWindow().getGuiScale();
        float s = Mth.clamp(TARGET_TEXT_PIXELS / guiScale, 0.45f, 1.0f);

        graphics.pose().pushMatrix();
        graphics.pose().scale(s, s);
        AlexiaScrambler.exempt = true;
        try {
            drawHud(graphics, mc, mc.font, s);
        } finally {
            AlexiaScrambler.exempt = false;
            graphics.pose().popMatrix();
        }

        drawBanner(graphics, mc.font);
    }

    // Эксперимент: баннер "Новая болезнь" сверху по центру, плавно появляется и гаснет
    private static void drawBanner(GuiGraphics graphics, Font font) {
        if (bannerTicks <= 0) {
            return;
        }
        float alpha = Math.min(1f, Math.min(bannerTicks / 25f, (BANNER_TOTAL - bannerTicks) / 8f + 0.15f));
        int a = Mth.clamp((int) (alpha * 255), 0, 255);
        if (a < 8) {
            return;
        }
        String head = I18n.get(bannerHeadKey);
        String title = bannerTitleKey.isEmpty() ? "" : I18n.get(bannerTitleKey);
        int w = Math.max(font.width(head), font.width(title)) + 28;
        int cx = graphics.guiWidth() / 2;
        int x1 = cx - w / 2;
        int y1 = 22;
        int y2 = y1 + 31;
        int bg = ((a * 160 / 255) << 24) | 0x101010;
        int border = (a << 24) | 0x7A1F1F;
        graphics.fill(x1, y1, x1 + w, y2, bg);
        graphics.fill(x1, y1, x1 + w, y1 + 1, border);
        graphics.fill(x1, y2 - 1, x1 + w, y2, border);
        graphics.fill(x1, y1, x1 + 1, y2, border);
        graphics.fill(x1 + w - 1, y1, x1 + w, y2, border);
        AlexiaScrambler.exempt = true;
        try {
            graphics.drawString(font, head, cx - font.width(head) / 2, y1 + 6, (a << 24) | 0xAAAAAA, true);
            graphics.drawString(font, title, cx - font.width(title) / 2, y1 + 17,
                    (a << 24) | 0xFF5555, true);
        } finally {
            AlexiaScrambler.exempt = false;
        }
    }

    // Туннельное зрение: края экрана затемнены (виньетка из полупрозрачных полос)
    private static void drawTunnelVision(GuiGraphics graphics) {
        int w = graphics.guiWidth();
        int h = graphics.guiHeight();
        int depth = Math.min(w, h) / 3;
        for (int i = 0; i < depth; i += 2) {
            int a = (int) (235 * (1f - i / (float) depth));
            if (a < 8) {
                continue;
            }
            int col = a << 24;
            graphics.fill(0, i, w, i + 2, col);
            graphics.fill(0, h - i - 2, w, h - i, col);
            graphics.fill(i, 0, i + 2, h, col);
            graphics.fill(w - i - 2, 0, w - i, h, col);
        }
    }

    // Пульсирующая бордово-красная виньетка по краям экрана в такт сердцебиению при панической атаке
    private static void drawPanicPulse(GuiGraphics graphics) {
        float strength = panicPulse / 9f;
        int w = graphics.guiWidth();
        int h = graphics.guiHeight();
        int depth = Math.min(w, h) / 6;
        for (int i = 0; i < depth; i += 2) {
            int a = (int) (90 * strength * (1f - i / (float) depth));
            if (a < 4) {
                continue;
            }
            int col = (a << 24) | 0x7A1212;
            graphics.fill(0, i, w, i + 2, col);
            graphics.fill(0, h - i - 2, w, h - i, col);
            graphics.fill(i, 0, i + 2, h, col);
            graphics.fill(w - i - 2, 0, w - i, h, col);
        }
    }

    private static void drawHud(GuiGraphics graphics, Minecraft mc, Font font, float s) {
        List<Disease> list = diseases;
        int virtualW = (int) (graphics.guiWidth() / s);
        int virtualH = (int) ((graphics.guiHeight() - 60) / s);

        // ----- Слева сверху: панель со списком болезней (колонками, если не влезает) -----
        record StatusLine(String text, int color) {}
        List<StatusLine> extraLines = new ArrayList<>();
        if (list.contains(Disease.DIABETES)) {
            int col = (bloodSugar >= DiseaseManager.SUGAR_NORM_LOW && bloodSugar <= DiseaseManager.SUGAR_NORM_HIGH)
                    ? 0xFF55FF55
                    : (bloodSugar >= 55 && bloodSugar < 180 ? 0xFFFFFF55 : 0xFFFF5555);
            if (hasGlucometer(mc.player)) {
                String arrow = sugarTrend > 0 ? "↑" : (sugarTrend < 0 ? "↓" : "→");
                extraLines.add(new StatusLine(
                        I18n.get("hud.diseases.sugar_exact", String.valueOf(bloodSugar), arrow), col));
            } else {
                String feelingKey = bloodSugar < 55 ? "hud.diseases.feeling.weakness"
                        : (bloodSugar < DiseaseManager.SUGAR_NORM_LOW ? "hud.diseases.feeling.sweet"
                        : (bloodSugar <= DiseaseManager.SUGAR_NORM_HIGH ? "hud.diseases.feeling.normal"
                        : (bloodSugar < 180 ? "hud.diseases.feeling.thirst" : "hud.diseases.feeling.nausea")));
                extraLines.add(new StatusLine(
                        I18n.get("hud.diseases.sugar_feeling", I18n.get(feelingKey)), col));
            }
        }
        if (bandageTicks > 0) {
            extraLines.add(new StatusLine(I18n.get("hud.diseases.timer.bandage", formatTime(bandageTicks)), 0xFF55FF55));
        }
        if (sedativeTicks > 0) {
            extraLines.add(new StatusLine(I18n.get("hud.diseases.timer.sedative", formatTime(sedativeTicks)), 0xFF55FFFF));
        }
        if (allergyGuardTicks > 0) {
            extraLines.add(new StatusLine(I18n.get("hud.diseases.timer.nasal", formatTime(allergyGuardTicks)), 0xFF70E0FF));
        }
        if (inhalerTicks > 0) {
            extraLines.add(new StatusLine(I18n.get("hud.diseases.timer.inhaler", formatTime(inhalerTicks)), 0xFF55FFAA));
        }
        if (splintTicks > 0) {
            extraLines.add(new StatusLine(I18n.get("hud.diseases.timer.splint", formatTime(splintTicks)), 0xFFFFAA55));
        }
        if (elixirTicks > 0) {
            extraLines.add(new StatusLine(I18n.get("hud.diseases.timer.elixir", formatTime(elixirTicks)), 0xFF88FF55));
        }
        if (memoryTicks > 0) {
            extraLines.add(new StatusLine(I18n.get("hud.diseases.timer.memory", formatTime(memoryTicks)), 0xFFD299FF));
        }
        if (feverCoolTicks > 0) {
            extraLines.add(new StatusLine(I18n.get("hud.diseases.timer.cool", formatTime(feverCoolTicks)), 0xFF66CCFF));
        }

        String header = I18n.get(list.isEmpty() ? "hud.diseases.header_empty" : "hud.diseases.header");
        int rowH = 10;
        int extraH = extraLines.isEmpty() ? 0 : 4 + extraLines.size() * rowH;
        int maxRows = Math.max(4, (virtualH - 24 - extraH) / rowH);
        int rows = Math.min(list.size(), maxRows);
        int cols = list.isEmpty() ? 0 : (list.size() + maxRows - 1) / maxRows;

        List<String> localizedTitles = new ArrayList<>(list.size());
        int textW = 0;
        for (Disease d : list) {
            String title = I18n.get(d.titleKey());
            localizedTitles.add(title);
            textW = Math.max(textW, font.width(title));
        }
        int colW = textW + 7 + 10; // маркер + текст + отступ
        int contentW = Math.max(font.width(header), cols * colW - 10);
        for (StatusLine sl : extraLines) {
            contentW = Math.max(contentW, font.width(sl.text()));
        }

        int x1 = 4;
        int y1 = 4;
        int x2 = x1 + 6 + contentW + 6;
        int baseY2 = rows > 0 ? y1 + 20 + rows * rowH + 3 : y1 + 19;
        int y2 = baseY2 + extraH;
        panel(graphics, x1, y1, x2, y2);
        graphics.drawString(font, header, x1 + 6, y1 + 5, 0xFFFFFF55, true);

        for (int i = 0; i < list.size(); i++) {
            int col = i / maxRows;
            int row = i % maxRows;
            int x = x1 + 6 + col * colW;
            int y = y1 + 20 + row * rowH;
            graphics.fill(x, y + 2, x + 3, y + 7, 0xFFFF5555);
            graphics.drawString(font, localizedTitles.get(i), x + 7, y, 0xFFFF7777, true);
        }

        if (!extraLines.isEmpty()) {
            int sy = baseY2 + 1;
            graphics.fill(x1 + 5, sy, x2 - 5, sy + 1, 0xFF4A2525);
            sy += 3;
            for (StatusLine sl : extraLines) {
                graphics.drawString(font, sl.text(), x1 + 6, sy, sl.color(), true);
                sy += rowH;
            }
        }

        // ----- Справа сверху: панель с таймерами (сдвигается ниже, если активны иконки эффектов) -----
        int effectBottom = 0;
        if (mc.player != null) {
            for (MobEffectInstance inst : mc.player.getActiveEffects()) {
                if (inst.showIcon()) {
                    int rowBottom = inst.getEffect().value().isBeneficial() ? 28 : 54;
                    effectBottom = Math.max(effectBottom, rowBottom);
                }
            }
            if (effectBottom > 0 && mc.isDemo()) {
                effectBottom += 15;
            }
        }
        int ry1 = Math.max(4, (int) Math.ceil(effectBottom / s));
        String next = ticksToNext < 0
                ? I18n.get("hud.diseases.next_all")
                : I18n.get("hud.diseases.next_in", formatTime(ticksToNext));
        String reset = I18n.get("hud.diseases.reset_in",
                String.format(Locale.ROOT, "%.1f", ticksToReset / 24000.0));
        int rw = Math.max(font.width(next), font.width(reset)) + 12;
        int rx2 = virtualW - 4;
        int rx1 = rx2 - rw;
        panel(graphics, rx1, ry1, rx2, ry1 + 32);
        graphics.drawString(font, next, rx1 + 6, ry1 + 5, 0xFFFFAA00, true);
        graphics.drawString(font, reset, rx1 + 6, ry1 + 18, 0xFFAAAAAA, true);
    }

    private static boolean hasGlucometer(LocalPlayer player) {
        if (player == null) {
            return false;
        }
        if (player.getOffhandItem().is(ModItems.GLUCOMETER)) {
            return true;
        }
        var inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (inv.getItem(i).is(ModItems.GLUCOMETER)) {
                return true;
            }
        }
        return false;
    }

    private static String formatTime(int ticks) {
        int seconds = (ticks + 19) / 20;
        return String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
    }
}
