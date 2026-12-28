package com.diseasemod;

import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.selector.EntitySelectorParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.bee.Bee;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelResource;

public final class DiseaseManager {
    // ===== Настройки (в тиках: 20 тиков = 1 секунда) =====
    private static final int MIN_INTERVAL = 6 * 60 * 20;   // новая болезнь не раньше чем через 6 минут
    private static final int MAX_INTERVAL = 8 * 60 * 20;   // и не позже чем через 8
    private static final int RESET_TICKS = 5 * 24000;      // сброс болезней раз в 5 игровых дней
    private static final int OCD_MIN = 60 * 20;            // задание ОКР раз в 1-2 минуты
    private static final int OCD_MAX = 120 * 20;
    private static final int OCD_TIME = 20 * 20;           // на выполнение 20 секунд
    private static final int ASTHMA_SPRINT_LIMIT = 5 * 20; // после 5 секунд бега - приступ астмы
    private static final float PANIC_DAMAGE = 2.0f;       // урон паники раз в секунду (2.0 = 1 сердце)
    private static final int PANIC_AFTER = 8;              // через 8 секунд в "страшном месте" - урон
    private static final double BEE_RADIUS = 16.0;         // радиус поиска пчёл для "Неуважения к пчёлам"
    private static final int BEE_MAX_PER_SEC = 4;          // не более 4 новых пчёл в секунду на игрока

    // ===== Настройки диабета и лекарств =====
    public static final int NORMAL_SUGAR = 100;
    public static final int MIN_SUGAR = 0;
    public static final int MAX_SUGAR = 250;
    public static final int SUGAR_NORM_LOW = 70;
    public static final int SUGAR_NORM_HIGH = 140;
    private static final int BANDAGE_DURATION = 3 * 60 * 20;
    private static final int SEDATIVE_DURATION = 2 * 60 * 20;
    private static final int NASAL_DROPS_DURATION = 5 * 60 * 20;
    private static final int INHALER_DURATION = 4 * 60 * 20;
    private static final int SPLINT_DURATION = 4 * 60 * 20;
    private static final int ELIXIR_DURATION = 3 * 60 * 20;
    private static final int MEMORY_DURATION = 3 * 60 * 20;
    private static final int WATER_COOL_DURATION = 60 * 20;
    private static final int REMISSION_DURATION = 30 * 20;
    private static final int GLUCOMETER_ALARM_INTERVAL = 9 * 20;
    private static final int HEMOPHILIA_BLEED_VISUAL_TICKS = 4 * 20;
    private static final int ANEMIA_EXERTION_LIMIT = 240;
    private static final int ANEMIA_COOLDOWN = 20 * 20;
    private static final int HEMOPHILIA_BLEED_COOLDOWN = 15 * 20;
    private static final int DIABETES_DRIFT_STEP_SEC = 2;
    private static final int DIABETES_STRESS_STEP_SEC = 2;
    private static final int DIABETES_SPRINT_TICKS = 40;
    private static final float DIABETES_CRIT_DAMAGE = 2.0f;
    private static volatile Map<Item, Integer> foodSugarDeltaMap = null;

    private static final Map<UUID, PlayerState> STATES = new HashMap<>();
    private static int sinceReset = 0;
    private static int tickCounter = 0;
    private static int globalTimer = 0; // общий таймер до следующей болезни: у всех игроков одинаковый
    private static boolean saveBlocked = false;
    private static Set<Integer> lastBroadcastArmless = null;
    private static Set<UUID> lastBroadcastStutter = null;
    private static final Identifier DWARF_ID = Identifier.fromNamespaceAndPath(Diseases.MOD_ID, "dwarfism");
    private static final Identifier ANEMIA_ID = Identifier.fromNamespaceAndPath(Diseases.MOD_ID, "anemia");
    private static final Identifier GIANT_ID = Identifier.fromNamespaceAndPath(Diseases.MOD_ID, "gigantism");
    private static final Identifier LIMP_ID = Identifier.fromNamespaceAndPath(Diseases.MOD_ID, "limp");
    private static final Identifier SHORT_ARMS_BLOCK_ID = Identifier.fromNamespaceAndPath(Diseases.MOD_ID, "short_arms_block");
    private static final Identifier SHORT_ARMS_ENTITY_ID = Identifier.fromNamespaceAndPath(Diseases.MOD_ID, "short_arms_entity");
    private static final Identifier MUSCLE_WEAK_BREAK_ID = Identifier.fromNamespaceAndPath(Diseases.MOD_ID, "muscle_weak_break");
    private static final Identifier HEART_DISEASE_ID = Identifier.fromNamespaceAndPath(Diseases.MOD_ID, "heart_disease");
    private static final ResourceKey<DamageType> OSTEOPOROSIS_DAMAGE = ResourceKey.create(
            Registries.DAMAGE_TYPE, Identifier.fromNamespaceAndPath(Diseases.MOD_ID, "osteoporosis"));

    private DiseaseManager() {}

    private static final class PlayerState {
        final LinkedHashSet<Disease> diseases = new LinkedHashSet<>();
        int ocdCooldown = roll(OCD_MIN, OCD_MAX);
        int sprintTicks = 0;
        int exposureWater = 0, exposureTight = 0, exposureHeight = 0, exposureFlowers = 0, exposureSun = 0;
        boolean panicking = false;
        int dropCooldown = 0;
        int weakSprintTicks = 0;
        int bloodSugar = NORMAL_SUGAR;
        int sugarTrend = 0;
        int sugarTrendTicks = 0;
        int sugarDrift = 0;
        int sugarDriftTicks = 0;
        int sugarDriftCooldown = 0;
        int sugarSprintTicks = 0;
        int stressSugarTicks = 0;
        int stressStepTicks = 0;
        int bleedCooldown = 0;
        int bleedVisualTicks = 0;
        int glucometerAlarmCooldown = 0;
        int lastGlucometerAlarmKind = 0;
        int remissionTicks = 0;
        int anemiaExertion = 0;
        int anemiaCooldown = 0;
        int anemiaLastJumps = -1;
        boolean harshAir = false;
        boolean feverHot = false;
        int feverCoolTicks = 0;
        int bandageTicks = 0;
        int sedativeTicks = 0;
        int allergyGuardTicks = 0;
        int inhalerTicks = 0;
        int splintTicks = 0;
        int elixirTicks = 0;
        int memoryTicks = 0;
        OcdTask task = null;

        boolean has(Disease d) {
            return diseases.contains(d);
        }
    }

    private static final class OcdTask {
        boolean jump;
        int needed;
        int progress;
        int ticksLeft = OCD_TIME;
        int lastJumps;
        boolean lastSneak;
    }

    private static int roll(int min, int max) {
        return ThreadLocalRandom.current().nextInt(min, max + 1);
    }

    private static PlayerState state(ServerPlayer p) {
        return STATES.computeIfAbsent(p.getUUID(), u -> new PlayerState());
    }

    public static boolean hasDisease(ServerPlayer p, Disease d) {
        return state(p).has(d);
    }

    public static int clampSugar(int value) {
        return Math.max(MIN_SUGAR, Math.min(MAX_SUGAR, value));
    }

    public static String sugarStatusKey(int sugar) {
        if (sugar < 55) return "status.diseases.sugar.hypo";
        if (sugar < SUGAR_NORM_LOW) return "status.diseases.sugar.low";
        if (sugar <= SUGAR_NORM_HIGH) return "status.diseases.sugar.normal";
        if (sugar < 180) return "status.diseases.sugar.high";
        return "status.diseases.sugar.hyper";
    }

    public static String sugarStatusLabel(int sugar) {
        if (sugar < 55) return "Hypoglycemia!";
        if (sugar < SUGAR_NORM_LOW) return "Low";
        if (sugar <= SUGAR_NORM_HIGH) return "Normal";
        if (sugar < 180) return "High";
        return "Hyperglycemia!";
    }

    private static Map<Item, Integer> buildFoodSugarMap() {
        Map<Item, Integer> map = new HashMap<>();
        map.put(Items.HONEY_BOTTLE, 35);
        map.put(Items.CAKE, 32);
        map.put(Items.PUMPKIN_PIE, 28);
        map.put(Items.COOKIE, 20);
        map.put(Items.APPLE, 14);
        map.put(Items.CHORUS_FRUIT, 14);
        map.put(Items.SWEET_BERRIES, 12);
        map.put(Items.GLOW_BERRIES, 12);
        map.put(Items.MELON_SLICE, 12);
        map.put(Items.GOLDEN_APPLE, 10);
        map.put(Items.BREAD, 10);
        map.put(Items.BAKED_POTATO, 10);
        map.put(Items.CARROT, 10);
        map.put(Items.GOLDEN_CARROT, 10);
        map.put(Items.BEETROOT, 8);
        map.put(Items.BEETROOT_SOUP, 10);
        map.put(Items.MUSHROOM_STEW, 8);
        map.put(Items.RABBIT_STEW, 8);
        map.put(Items.SUSPICIOUS_STEW, 8);
        map.put(Items.DRIED_KELP, 4);
        map.put(Items.COOKED_BEEF, 4);
        map.put(Items.COOKED_PORKCHOP, 4);
        map.put(Items.COOKED_CHICKEN, 4);
        map.put(Items.COOKED_MUTTON, 4);
        map.put(Items.COOKED_RABBIT, 4);
        map.put(Items.COOKED_SALMON, 4);
        map.put(Items.COOKED_COD, 4);
        map.put(Items.BEEF, 3);
        map.put(Items.PORKCHOP, 3);
        map.put(Items.CHICKEN, 3);
        map.put(Items.MUTTON, 3);
        map.put(Items.RABBIT, 3);
        map.put(Items.SALMON, 3);
        map.put(Items.COD, 3);
        return Map.copyOf(map);
    }

    private static Map<Item, Integer> foodSugarMap() {
        Map<Item, Integer> m = foodSugarDeltaMap;
        if (m == null) {
            m = buildFoodSugarMap();
            foodSugarDeltaMap = m;
        }
        return m;
    }

    public static int foodSugarDelta(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return 0;
        }
        Integer known = foodSugarMap().get(stack.getItem());
        if (known != null) {
            return known;
        }
        FoodProperties fp = stack.get(DataComponents.FOOD);
        if (fp == null) {
            return 0;
        }
        return Math.max(3, Math.min(18, fp.nutrition() * 2));
    }

    // ===== Подключение событий =====
    public static void init() {
        ServerLifecycleEvents.SERVER_STARTED.register(DiseaseManager::load);

        // Остеопороз: урон от падения удваивается со звуком хруста костей (эндер-жемчуг не считается переломом)
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            if (entity instanceof ServerPlayer sp && amount > 0f
                    && !sp.isCreative() && !sp.isSpectator()
                    && source.is(DamageTypeTags.IS_FALL)
                    && !source.is(DamageTypes.ENDER_PEARL)
                    && !source.is(OSTEOPOROSIS_DAMAGE)
                    && state(sp).has(Disease.OSTEOPOROSIS)
                    && state(sp).splintTicks == 0
                    && state(sp).remissionTicks == 0) {
                ServerLevel lvl = (ServerLevel) sp.level();
                if (sp.hurtServer(lvl, diseaseSource(sp, "osteoporosis"), amount * 2f)) {
                    lvl.playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                            Diseases.BONE_CRACK_SOUND, SoundSource.PLAYERS, 1.0f,
                            0.92f + ThreadLocalRandom.current().nextFloat() * 0.16f);
                }
                return false;
            }
            return true;
        });
        // Слабые руки: шанс выронить предмет из главной руки при ударе моба или получении урона
        AttackEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
            if (!world.isClientSide() && player instanceof ServerPlayer sp
                    && hand == InteractionHand.MAIN_HAND && state(sp).remissionTicks == 0) {
                tryWeakHandsDrop(sp, 22);
            }
            return InteractionResult.PASS;
        });

        ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, baseDamageTaken, damageTaken, blocked) -> {
            if (entity instanceof ServerPlayer sp && sp.isAlive() && damageTaken >= 1.0f
                    && !sp.isCreative() && !sp.isSpectator() && state(sp).remissionTicks == 0) {
                tryWeakHandsDrop(sp, 25);
                boolean trauma = isPhysicalTrauma(source);
                PlayerState st = state(sp);
                if (trauma && st.has(Disease.DIABETES)) {
                    st.stressSugarTicks = 10;
                }
                if (trauma && st.has(Disease.HEMOPHILIA) && st.bleedCooldown <= 0) {
                    if (st.bandageTicks > 0) {
                        st.bleedCooldown = 200;
                        sp.displayClientMessage(
                                Component.translatable("msg.diseases.hemophilia_blocked").withStyle(ChatFormatting.GREEN), true);
                    } else {
                        st.bleedCooldown = HEMOPHILIA_BLEED_COOLDOWN;
                        st.bleedVisualTicks = HEMOPHILIA_BLEED_VISUAL_TICKS;
                        addModEffect(sp, MobEffects.POISON, 80, 0);
                        sp.displayClientMessage(
                                Component.translatable("msg.diseases.hemophilia_bleed").withStyle(ChatFormatting.DARK_RED), true);
                    }
                }
            }
        });

        ServerLifecycleEvents.SERVER_STOPPING.register(DiseaseManager::save);
        ServerTickEvents.END_SERVER_TICK.register(DiseaseManager::tick);

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayer p = handler.getPlayer();
            syncAttributes(p, state(p));
            sync(p);
            broadcastArmless(server);
            broadcastStutter(server);
        });

        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
            PlayerState st = state(newPlayer);
            if (!alive) {
                resetTransientState(st);
                st.bloodSugar = NORMAL_SUGAR;
                st.ocdCooldown = roll(OCD_MIN, OCD_MAX);
            }
            syncAttributes(newPlayer, st);
            sync(newPlayer);
            broadcastArmless(((ServerLevel) newPlayer.level()).getServer());
            broadcastStutter(((ServerLevel) newPlayer.level()).getServer());
        });

        // Немота: сообщения в чат блокируются (кроме Креатива и Спектатора)
        ServerMessageEvents.ALLOW_CHAT_MESSAGE.register((message, sender, params) -> {
            if (!sender.isCreative() && !sender.isSpectator()
                    && state(sender).remissionTicks == 0 && state(sender).has(Disease.MUTENESS)) {
                sender.displayClientMessage(
                        Component.translatable("msg.diseases.mute_blocked").withStyle(ChatFormatting.RED), true);
                return false;
            }
            return true;
        });

        // Немота: /say и /me перехватываются событием, а /msg, /tell, /w, /teammsg, /tm — миксинами Mute*CommandMixin.
        ServerMessageEvents.ALLOW_COMMAND_MESSAGE.register((message, source, params) -> !isMutedCommandBlocked(source));

        registerCommands();
    }

    // ===== Основной тик =====
    private static void tick(MinecraftServer server) {
        List<ServerPlayer> players = server.getPlayerList().getPlayers();
        if (players.isEmpty()) {
            return;
        }

        tickCounter++;
        sinceReset++;
        if (sinceReset >= RESET_TICKS) {
            resetAll(server);
        } else if (--globalTimer <= 0) {
            // Общий таймер: новая болезнь выдаётся ВСЕМ игрокам одновременно
            globalTimer = roll(MIN_INTERVAL, MAX_INTERVAL);
            for (ServerPlayer p : players) {
                giveRandom(p);
            }
        }

        for (ServerPlayer p : players) {
            if (!p.isAlive()) {
                continue;
            }
            PlayerState st = state(p);

            applyEffects(p, st);
            if (p.isAlive()) {
                tickOcd(server, p, st);
            }

            if (tickCounter % 20 == 0) {
                sync(p); // обновляем таймеры в интерфейсе раз в секунду
            }
        }

        if (tickCounter % 20 == 0) {
            broadcastArmlessIfChanged(server);
            broadcastStutterIfChanged(server);
        }

        if (tickCounter % 6000 == 0) {
            save(server);
        }
    }

    // ===== Выдача болезней =====
    /**
     * Проверяет совместимость болезни с уже имеющимися (6 пар несовместимостей):
     * 1. Карликовость / Гигантизм
     * 2. Алексия / Дислексия
     * 3. Немота / Заикание
     * 4. Слепота / Туннельное зрение
     * 5. Слепота / Куриная слепота
     * 6. Анемия / Порок сердца
     */
    private static boolean isCompatible(PlayerState st, Disease candidate) {
        if (candidate == Disease.DWARFISM && st.has(Disease.GIGANTISM)) return false;
        if (candidate == Disease.GIGANTISM && st.has(Disease.DWARFISM)) return false;

        if (candidate == Disease.ALEXIA && st.has(Disease.DYSLEXIA)) return false;
        if (candidate == Disease.DYSLEXIA && st.has(Disease.ALEXIA)) return false;

        if (candidate == Disease.MUTENESS && st.has(Disease.STUTTER)) return false;
        if (candidate == Disease.STUTTER && st.has(Disease.MUTENESS)) return false;

        if (candidate == Disease.BLINDNESS && (st.has(Disease.TUNNEL_VISION) || st.has(Disease.NIGHT_BLINDNESS))) return false;
        if ((candidate == Disease.TUNNEL_VISION || candidate == Disease.NIGHT_BLINDNESS) && st.has(Disease.BLINDNESS)) return false;

        if (candidate == Disease.ANEMIA && st.has(Disease.HEART_DISEASE)) return false;
        if (candidate == Disease.HEART_DISEASE && st.has(Disease.ANEMIA)) return false;

        return true;
    }

    private static String incompatibleReasonKey(PlayerState st, Disease d) {
        if ((d == Disease.DWARFISM && st.has(Disease.GIGANTISM)) || (d == Disease.GIGANTISM && st.has(Disease.DWARFISM))) {
            return "incompat.diseases.dwarfism_gigantism";
        }
        if ((d == Disease.ALEXIA && st.has(Disease.DYSLEXIA)) || (d == Disease.DYSLEXIA && st.has(Disease.ALEXIA))) {
            return "incompat.diseases.alexia_dyslexia";
        }
        if ((d == Disease.MUTENESS && st.has(Disease.STUTTER)) || (d == Disease.STUTTER && st.has(Disease.MUTENESS))) {
            return "incompat.diseases.muteness_stutter";
        }
        if ((d == Disease.BLINDNESS && st.has(Disease.TUNNEL_VISION)) || (d == Disease.TUNNEL_VISION && st.has(Disease.BLINDNESS))) {
            return "incompat.diseases.blindness_tunnel_vision";
        }
        if ((d == Disease.BLINDNESS && st.has(Disease.NIGHT_BLINDNESS)) || (d == Disease.NIGHT_BLINDNESS && st.has(Disease.BLINDNESS))) {
            return "incompat.diseases.blindness_night_blindness";
        }
        if ((d == Disease.ANEMIA && st.has(Disease.HEART_DISEASE)) || (d == Disease.HEART_DISEASE && st.has(Disease.ANEMIA))) {
            return "incompat.diseases.anemia_heart_disease";
        }
        return "incompat.diseases.generic";
    }

    private static List<Disease> availableDiseases(PlayerState st) {
        List<Disease> free = new ArrayList<>();
        for (Disease d : Disease.values()) {
            if (!st.has(d) && isCompatible(st, d)) {
                free.add(d);
            }
        }
        return free;
    }

    public static boolean grant(ServerPlayer p, Disease d) {
        PlayerState st = state(p);
        if (!isCompatible(st, d) || !st.diseases.add(d)) {
            return false;
        }
        if (d == Disease.OCD) {
            st.ocdCooldown = roll(OCD_MIN, OCD_MAX);
            st.task = null;
        }
        if (d == Disease.DIABETES) {
            st.bloodSugar = NORMAL_SUGAR;
            resetDiabetesTransients(st);
        }
        syncAttributes(p, st);
        String prefixKey = d.isPhobia() ? "msg.diseases.granted_prefix_phobia" : "msg.diseases.granted_prefix";
        p.sendSystemMessage(Component.translatable(prefixKey).withStyle(ChatFormatting.RED)
                .append(Component.translatable(d.titleKey()).withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD))
                .append(Component.literal(" - ").withStyle(ChatFormatting.GRAY))
                .append(Component.translatable(d.descriptionKey()).withStyle(ChatFormatting.GRAY)));
        sync(p);
        if (d == Disease.NO_LEFT_HAND) {
            broadcastArmless(((ServerLevel) p.level()).getServer());
        }
        if (d == Disease.STUTTER) {
            broadcastStutter(((ServerLevel) p.level()).getServer());
        }
        return true;
    }

    private static boolean giveRandom(ServerPlayer p) {
        List<Disease> free = availableDiseases(state(p));
        if (free.isEmpty()) {
            return false;
        }
        return grant(p, free.get(ThreadLocalRandom.current().nextInt(free.size())));
    }

    private static void resetDiabetesTransients(PlayerState st) {
        st.sugarTrend = 0;
        st.sugarTrendTicks = 0;
        st.sugarDrift = 0;
        st.sugarDriftTicks = 0;
        st.sugarDriftCooldown = 0;
        st.sugarSprintTicks = 0;
        st.stressSugarTicks = 0;
        st.stressStepTicks = 0;
    }

    private static void resetTransientState(PlayerState st) {
        st.task = null;
        st.sprintTicks = 0;
        st.weakSprintTicks = 0;
        st.dropCooldown = 0;
        st.bleedCooldown = 0;
        st.bleedVisualTicks = 0;
        st.glucometerAlarmCooldown = 0;
        st.lastGlucometerAlarmKind = 0;
        st.remissionTicks = 0;
        st.anemiaExertion = 0;
        st.anemiaCooldown = 0;
        st.anemiaLastJumps = -1;
        st.harshAir = false;
        st.feverHot = false;
        st.feverCoolTicks = 0;
        resetDiabetesTransients(st);
        st.bandageTicks = 0;
        st.sedativeTicks = 0;
        st.allergyGuardTicks = 0;
        st.inhalerTicks = 0;
        st.splintTicks = 0;
        st.elixirTicks = 0;
        st.memoryTicks = 0;
        resetPhobiaExposure(st);
    }

    private static void resetPhobiaExposure(PlayerState st) {
        st.exposureWater = st.exposureTight = st.exposureHeight = st.exposureFlowers = st.exposureSun = 0;
        st.panicking = false;
    }

    static void resetExposureForDisease(PlayerState st, Disease removed) {
        if (removed == null) {
            return;
        }
        switch (removed) {
            case AQUAPHOBIA -> st.exposureWater = 0;
            case CLAUSTROPHOBIA -> st.exposureTight = 0;
            case ACROPHOBIA -> st.exposureHeight = 0;
            case ALLERGY -> st.exposureFlowers = 0;
            case HELIOPHOBIA -> st.exposureSun = 0;
            default -> {}
        }
    }

    private static void afterDiseaseRemoved(ServerPlayer p, PlayerState st, Disease removed) {
        if (removed == Disease.OCD) {
            st.task = null;
        }
        if (removed == Disease.ASTHMA) {
            st.sprintTicks = 0;
        }
        if (removed == Disease.WEAK_HANDS) {
            st.weakSprintTicks = 0;
            st.dropCooldown = 0;
        }
        if (removed == Disease.DIABETES) {
            st.bloodSugar = NORMAL_SUGAR;
            st.glucometerAlarmCooldown = 0;
            st.lastGlucometerAlarmKind = 0;
            resetDiabetesTransients(st);
        }
        if (removed == Disease.HEMOPHILIA) {
            st.bleedCooldown = 0;
            st.bleedVisualTicks = 0;
        }
        if (removed == Disease.ANEMIA) {
            st.anemiaExertion = 0;
            st.anemiaCooldown = 0;
            st.anemiaLastJumps = -1;
        }
        if (removed == Disease.FEVER) {
            st.feverHot = false;
            st.feverCoolTicks = 0;
        }
        if (st.diseases.isEmpty()) {
            st.remissionTicks = 0;
        }
        resetExposureForDisease(st, removed);
        st.panicking = isPanicActive(p, st);
        removeDiseaseEffects(p);
        syncAttributes(p, st);
        sync(p);
        if (removed == Disease.NO_LEFT_HAND) {
            broadcastArmless(((ServerLevel) p.level()).getServer());
        }
        if (removed == Disease.STUTTER) {
            broadcastStutter(((ServerLevel) p.level()).getServer());
        }
    }

    private static void clearDiseases(ServerPlayer p) {
        PlayerState st = state(p);
        st.diseases.clear();
        st.bloodSugar = NORMAL_SUGAR;
        resetTransientState(st);
        removeDiseaseEffects(p);
        syncAttributes(p, st);
        sync(p);
        broadcastArmless(((ServerLevel) p.level()).getServer());
        broadcastStutter(((ServerLevel) p.level()).getServer());
    }

    /** Снимает эффект, только если ни одна из оставшихся болезней его больше не вызывает.
     *  Чужие зелья/маяки (у которых showIcon = true) не трогаем. */
    private static void removeDiseaseEffects(ServerPlayer p) {
        PlayerState st = state(p);
        if (!st.has(Disease.BLINDNESS) && !st.has(Disease.ASTHMA) && !st.has(Disease.ALLERGY)) {
            removeIfHidden(p, MobEffects.BLINDNESS);
        }
        if (!st.has(Disease.DIABETES)) {
            removeIfHidden(p, MobEffects.HUNGER);
            removeIfHidden(p, MobEffects.NAUSEA);
        }
        if (!st.has(Disease.DIABETES) && !st.has(Disease.FEVER)) {
            removeIfHidden(p, MobEffects.WEAKNESS);
        }
        if (!st.has(Disease.NIGHT_BLINDNESS) && !st.has(Disease.ANEMIA)
                && !st.has(Disease.AQUAPHOBIA) && !st.has(Disease.CLAUSTROPHOBIA)
                && !st.has(Disease.ACROPHOBIA) && !st.has(Disease.HELIOPHOBIA)
                && !(st.has(Disease.DIABETES) && st.bloodSugar < 40)) {
            removeIfHidden(p, MobEffects.DARKNESS);
        }
        if (!st.has(Disease.HEMOPHILIA)) {
            removeIfHidden(p, MobEffects.POISON);
        }
    }

    /** В креативе/спектаторе снимаем только скрытые эффекты мода (без иконки), не трогая /effect и зелья. */
    private static void clearModHiddenEffects(ServerPlayer p) {
        removeIfHidden(p, MobEffects.BLINDNESS);
        removeIfHidden(p, MobEffects.HUNGER);
        removeIfHidden(p, MobEffects.DARKNESS);
        removeIfHidden(p, MobEffects.POISON);
        removeIfHidden(p, MobEffects.WEAKNESS);
        removeIfHidden(p, MobEffects.NAUSEA);
    }

    public static boolean isMutedCommandBlocked(CommandSourceStack source) {
        ServerPlayer sp = source.getPlayer();
        if (sp != null && !sp.isCreative() && !sp.isSpectator()
                && state(sp).remissionTicks == 0 && state(sp).has(Disease.MUTENESS)) {
            sp.displayClientMessage(
                    Component.translatable("msg.diseases.mute_blocked").withStyle(ChatFormatting.RED), true);
            return true;
        }
        return false;
    }

    /** Добавляет скрытый эффект болезни, НЕ стирая иконку и не перетирая активный ванильный эффект зелья/моба. */
    private static void addModEffect(ServerPlayer p, Holder<MobEffect> effect, int duration, int amp) {
        MobEffectInstance existing = p.getEffect(effect);
        if (existing != null && existing.showIcon()) {
            if (existing.getAmplifier() > amp || (existing.getAmplifier() == amp && existing.getDuration() > duration)) {
                return;
            }
            p.addEffect(new MobEffectInstance(effect, duration, amp, existing.isAmbient(), existing.isVisible(), true));
            return;
        }
        p.addEffect(new MobEffectInstance(effect, duration, amp, false, false, false));
    }

    private static void clearDiabetesEffectsForSugar(ServerPlayer p, PlayerState st) {
        if (st.bloodSugar >= 40 && !st.has(Disease.NIGHT_BLINDNESS) && !st.has(Disease.ANEMIA)
                && !st.has(Disease.AQUAPHOBIA) && !st.has(Disease.CLAUSTROPHOBIA)
                && !st.has(Disease.ACROPHOBIA) && !st.has(Disease.HELIOPHOBIA)) {
            removeIfHidden(p, MobEffects.DARKNESS);
        }
        if (st.bloodSugar >= SUGAR_NORM_LOW && !(st.has(Disease.FEVER) && st.feverHot && st.elixirTicks == 0 && st.feverCoolTicks == 0)) {
            removeIfHidden(p, MobEffects.WEAKNESS);
        }
        if (st.bloodSugar >= SUGAR_NORM_LOW && st.bloodSugar <= SUGAR_NORM_HIGH) {
            removeIfHidden(p, MobEffects.HUNGER);
        }
        if (st.bloodSugar < 180) {
            removeIfHidden(p, MobEffects.NAUSEA);
        }
    }

    private static void removeIfHidden(ServerPlayer p, Holder<MobEffect> effect) {
        MobEffectInstance inst = p.getEffect(effect);
        if (inst != null && !inst.showIcon()) {
            p.removeEffect(effect);
        }
    }

    private static void resetAll(MinecraftServer server) {
        sinceReset = 0;
        globalTimer = roll(MIN_INTERVAL, MAX_INTERVAL);
        for (PlayerState st : STATES.values()) {
            st.diseases.clear();
            st.bloodSugar = NORMAL_SUGAR;
            resetTransientState(st);
        }
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            removeDiseaseEffects(p);
            syncAttributes(p, state(p));
            sync(p);
        }
        broadcastArmless(server);
        broadcastStutter(server);
        server.getPlayerList().broadcastSystemMessage(
                Component.translatable("msg.diseases.five_days_reset").withStyle(ChatFormatting.GREEN), false);
    }

    // ===== Синхронизация с клиентом =====
    public static void sync(ServerPlayer p) {
        if (!ServerPlayNetworking.canSend(p, DiseaseSyncPayload.ID)) {
            return;
        }
        PlayerState st = state(p);
        List<String> ids = new ArrayList<>();
        for (Disease d : st.diseases) {
            ids.add(d.id);
        }
        boolean all = availableDiseases(st).isEmpty();
        ServerPlayNetworking.send(p, new DiseaseSyncPayload(
                ids,
                all ? -1 : Math.max(0, globalTimer),
                Math.max(0, RESET_TICKS - sinceReset),
                st.panicking,
                st.bloodSugar,
                st.sugarTrend,
                st.bandageTicks,
                st.sedativeTicks,
                st.allergyGuardTicks,
                st.inhalerTicks,
                st.splintTicks,
                st.elixirTicks,
                st.memoryTicks,
                st.feverCoolTicks,
                st.remissionTicks));
    }

    private static void syncAttributes(ServerPlayer p, PlayerState st) {
        boolean active = !p.isCreative() && !p.isSpectator() && st.remissionTicks == 0;
        syncModifier(p, Attributes.SCALE, DWARF_ID, -0.25, AttributeModifier.Operation.ADD_VALUE,
                active && st.has(Disease.DWARFISM));
        syncModifier(p, Attributes.MAX_HEALTH, ANEMIA_ID, -4.0, AttributeModifier.Operation.ADD_VALUE,
                active && st.has(Disease.ANEMIA));
        syncModifier(p, Attributes.SCALE, GIANT_ID, 0.3, AttributeModifier.Operation.ADD_VALUE,
                active && st.has(Disease.GIGANTISM));
        syncModifier(p, Attributes.MOVEMENT_SPEED, LIMP_ID, -0.33, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL,
                active && st.has(Disease.LIMP) && st.splintTicks == 0);
        syncModifier(p, Attributes.BLOCK_INTERACTION_RANGE, SHORT_ARMS_BLOCK_ID, -2.0, AttributeModifier.Operation.ADD_VALUE,
                active && st.has(Disease.SHORT_ARMS));
        syncModifier(p, Attributes.ENTITY_INTERACTION_RANGE, SHORT_ARMS_ENTITY_ID, -1.5, AttributeModifier.Operation.ADD_VALUE,
                active && st.has(Disease.SHORT_ARMS));
        syncModifier(p, Attributes.BLOCK_BREAK_SPEED, MUSCLE_WEAK_BREAK_ID, -0.5, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL,
                active && st.has(Disease.MUSCLE_WEAKNESS));
        syncModifier(p, Attributes.MAX_HEALTH, HEART_DISEASE_ID, -6.0, AttributeModifier.Operation.ADD_VALUE,
                active && st.has(Disease.HEART_DISEASE));
    }

    static int glucometerAlarmKind(int sugar) {
        if (sugar < 55) return -1;
        if (sugar >= 180) return 1;
        return 0;
    }

    private static boolean hasGlucometerServer(ServerPlayer p) {
        if (p.getOffhandItem().is(ModItems.GLUCOMETER)) {
            return true;
        }
        if (p.containerMenu != null && p.containerMenu.getCarried().is(ModItems.GLUCOMETER)) {
            return true;
        }
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (inv.getItem(i).is(ModItems.GLUCOMETER)) {
                return true;
            }
        }
        return false;
    }

    private static void tickGlucometerAlarm(ServerPlayer p, PlayerState st) {
        int kind = glucometerAlarmKind(st.bloodSugar);
        if (kind == 0 || !hasGlucometerServer(p)) {
            st.glucometerAlarmCooldown = 0;
            st.lastGlucometerAlarmKind = 0;
            return;
        }
        if (kind != st.lastGlucometerAlarmKind) {
            st.glucometerAlarmCooldown = 0;
            st.lastGlucometerAlarmKind = kind;
        }
        if (st.glucometerAlarmCooldown > 0) {
            st.glucometerAlarmCooldown--;
            return;
        }
        st.glucometerAlarmCooldown = GLUCOMETER_ALARM_INTERVAL;
        boolean critical = st.bloodSugar < 40 || st.bloodSugar >= 205;
        float pitch = kind < 0 ? 0.85f : 1.22f;
        float volume = critical ? 1.5f : 1.15f;
        ServerLevel lvl = (ServerLevel) p.level();
        lvl.playSound(null, p.getX(), p.getY() + 1.0, p.getZ(),
                Diseases.GLUCOMETER_ALARM_SOUND, SoundSource.PLAYERS, volume, pitch);
        p.displayClientMessage(
                Component.translatable(
                        kind < 0 ? "msg.diseases.glucometer_alarm_low" : "msg.diseases.glucometer_alarm_high",
                        String.valueOf(st.bloodSugar))
                        .withStyle(kind < 0 ? ChatFormatting.RED : ChatFormatting.GOLD),
                true);
    }

    /** Тотем бессмертия вызывает 30 секунд шоковой ремиссии, если у игрока есть болезни или фобии. */
    public static void onTotemUsed(ServerPlayer p) {
        if (p == null || p.isCreative() || p.isSpectator()) {
            return;
        }
        PlayerState st = state(p);
        if (st.diseases.isEmpty()) {
            return;
        }
        st.remissionTicks = Math.max(st.remissionTicks, REMISSION_DURATION);
        st.bleedVisualTicks = 0;
        st.bleedCooldown = 0;
        st.glucometerAlarmCooldown = 0;
        st.lastGlucometerAlarmKind = 0;
        resetDiabetesTransients(st);
        if (st.task != null) {
            st.task = null;
            st.ocdCooldown = roll(OCD_MIN, OCD_MAX);
        }
        st.sprintTicks = 0;
        st.weakSprintTicks = 0;
        st.anemiaExertion = 0;
        st.anemiaLastJumps = -1;
        st.feverHot = false;
        resetPhobiaExposure(st);
        clearModHiddenEffects(p);
        syncAttributes(p, st);
        sync(p);
        MinecraftServer server = ((ServerLevel) p.level()).getServer();
        broadcastArmless(server);
        broadcastStutter(server);
        p.sendSystemMessage(
                Component.translatable("msg.diseases.remission_started").withStyle(ChatFormatting.GOLD));
    }

    private static void decrementMedicineTimers(ServerPlayer p, PlayerState st) {
        if (st.bandageTicks > 0) {
            st.bandageTicks--;
        }
        if (st.sedativeTicks > 0) {
            st.sedativeTicks--;
        }
        if (st.allergyGuardTicks > 0) {
            st.allergyGuardTicks--;
        }
        if (st.inhalerTicks > 0) {
            st.inhalerTicks--;
        }
        if (st.splintTicks > 0 && --st.splintTicks == 0) {
            syncAttributes(p, st);
        }
        if (st.elixirTicks > 0) {
            st.elixirTicks--;
        }
        if (st.memoryTicks > 0) {
            st.memoryTicks--;
        }
        if (st.feverCoolTicks > 0) {
            st.feverCoolTicks--;
        }
    }

    // ===== Эффекты болезней (серверные) =====
    private static void applyEffects(ServerPlayer p, PlayerState st) {
        // Болезни не действуют в креативе и спектаторе: гасим панику, атрибуты и скрытые дебаффы.
        if (p.isCreative() || p.isSpectator()) {
            boolean wasPanicking = st.panicking;
            st.sprintTicks = 0;
            st.weakSprintTicks = 0;
            st.dropCooldown = 0;
            st.bleedCooldown = 0;
            st.bleedVisualTicks = 0;
            st.glucometerAlarmCooldown = 0;
            st.anemiaExertion = 0;
            st.anemiaCooldown = 0;
            st.anemiaLastJumps = -1;
            st.harshAir = false;
            st.feverHot = false;
            resetDiabetesTransients(st);
            resetPhobiaExposure(st);
            if (wasPanicking) {
                sync(p);
            }
            if (p.tickCount % 10 == 0) {
                syncAttributes(p, st);
                if (!st.diseases.isEmpty()) {
                    clearModHiddenEffects(p);
                }
            }
            return;
        }

        decrementMedicineTimers(p, st);
        if (st.remissionTicks > 0) {
            st.bleedVisualTicks = 0;
            st.glucometerAlarmCooldown = 0;
            st.lastGlucometerAlarmKind = 0;
            resetDiabetesTransients(st);
            st.sprintTicks = 0;
            st.weakSprintTicks = 0;
            st.anemiaExertion = 0;
            st.anemiaLastJumps = -1;
            st.feverHot = false;
            resetPhobiaExposure(st);
            if (--st.remissionTicks == 0) {
                MinecraftServer server = ((ServerLevel) p.level()).getServer();
                syncAttributes(p, st);
                sync(p);
                broadcastArmless(server);
                broadcastStutter(server);
                p.displayClientMessage(
                        Component.translatable("msg.diseases.remission_ended").withStyle(ChatFormatting.YELLOW), true);
            } else if (p.tickCount % 10 == 0) {
                syncAttributes(p, st);
                if (!st.diseases.isEmpty()) {
                    clearModHiddenEffects(p);
                }
            }
            return;
        }

        if (st.bleedVisualTicks > 0) {
            if (st.bleedVisualTicks % 5 == 0) {
                ((ServerLevel) p.level()).sendParticles(
                        Diseases.BLOOD_DROP_PARTICLE, p.getX(), p.getY() + 0.95, p.getZ(),
                        2, 0.22, 0.28, 0.22, 0.03);
            }
            st.bleedVisualTicks--;
        }
        if (st.bleedCooldown > 0) {
            st.bleedCooldown--;
        }
        if (st.anemiaCooldown > 0) {
            st.anemiaCooldown--;
        }

        boolean refresh = p.tickCount % 40 == 0;

        if (st.has(Disease.BLINDNESS) && refresh) {
            addModEffect(p, MobEffects.BLINDNESS, 400, 0);
        }
        if (st.has(Disease.DIABETES)) {
            tickDiabetes(p, st);
            if (!p.isAlive() || st.remissionTicks > 0) {
                return;
            }
            tickGlucometerAlarm(p, st);
        } else {
            st.glucometerAlarmCooldown = 0;
        }
        // Рост (карликовость/гигантизм), здоровье (анемия) и скорость (хромота) меняются через атрибуты
        if (p.tickCount % 10 == 0) {
            syncAttributes(p, st);
        }

        // Астма: при беге и в плохом воздухе (Незер, дым костра, под водой) приступ копится быстрее; в чистом воздухе быстрее проходит
        if (st.has(Disease.ASTHMA)) {
            if (p.tickCount % 10 == 0) {
                st.harshAir = isHarshAir(p);
            }
            if (st.inhalerTicks > 0) {
                if (st.sprintTicks > 0) {
                    st.sprintTicks = Math.max(0, st.sprintTicks - 2);
                }
            } else if (p.isSprinting()) {
                st.sprintTicks += st.harshAir ? 2 : 1;
                p.causeFoodExhaustion(st.harshAir ? 0.05f : 0.03f);
            } else if (st.harshAir) {
                if (p.tickCount % 12 == 0) {
                    st.sprintTicks++;
                }
            } else if (st.sprintTicks > 0 && p.tickCount % 2 == 0) {
                st.sprintTicks--;
            }
            if (st.inhalerTicks == 0 && st.sprintTicks >= ASTHMA_SPRINT_LIMIT) {
                st.sprintTicks = 0;
                addModEffect(p, MobEffects.BLINDNESS, 80, 0);
                p.displayClientMessage(
                        Component.translatable("msg.diseases.asthma_attack").withStyle(ChatFormatting.RED), true);
            }
        } else {
            st.harshAir = false;
        }

        // Лихорадка: в сильной жаре (Незер, пустыня днём, у огня/лавы) вызывает слабость, если нет эликсира или охлаждения водой
        if (st.has(Disease.FEVER)) {
            if (p.tickCount % 20 == 0) {
                st.feverHot = isNearHeatSource(p);
                if (st.feverHot && st.elixirTicks == 0 && st.feverCoolTicks == 0) {
                    addModEffect(p, MobEffects.WEAKNESS, 60, 0);
                }
            }
        } else {
            st.feverHot = false;
        }

        // Слабые руки: откат выпадения и шанс выронить предмет при затяжном беге
        if (st.dropCooldown > 0) {
            st.dropCooldown--;
        }
        if (st.has(Disease.WEAK_HANDS)) {
            if (p.isSprinting()) {
                st.weakSprintTicks++;
                if (st.weakSprintTicks >= 60 && p.tickCount % 20 == 0) {
                    tryWeakHandsDrop(p, 20);
                }
            } else if (st.weakSprintTicks > 0 && p.tickCount % 10 == 0) {
                st.weakSprintTicks--;
            }
        } else {
            st.weakSprintTicks = 0;
        }

        // Неуважение к пчёлам: раз в секунду пчёлы на виду агрятся на игрока
        if (st.has(Disease.BEE_DISRESPECT) && p.tickCount % 20 == 0) {
            tickBeeDisrespect(p);
        }

        if (st.has(Disease.NO_LEFT_HAND)) {
            ItemStack off = p.getOffhandItem();
            if (!off.isEmpty()) {
                if (p.isUsingItem() && p.getUsedItemHand() == InteractionHand.OFF_HAND) {
                    p.stopUsingItem();
                }
                ItemStack copy = off.copy();
                p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                p.getInventory().add(copy);
                if (!copy.isEmpty()) {
                    p.drop(copy, false, true);
                }
                p.displayClientMessage(
                        Component.translatable("msg.diseases.no_left_hand").withStyle(ChatFormatting.RED), true);
            }
        }

        // Куриная слепота: в темноте накатывает тьма
        if (st.has(Disease.NIGHT_BLINDNESS) && refresh) {
            int light = p.level().getMaxLocalRawBrightness(p.blockPosition());
            if (light < 7) {
                addModEffect(p, MobEffects.DARKNESS, 100, 0);
            }
        }

        // Бессонница: в кровати не уснуть (если не выпит травяной эликсир)
        if (st.has(Disease.INSOMNIA) && st.elixirTicks == 0 && p.isSleeping()) {
            p.stopSleeping();
            p.displayClientMessage(
                    Component.translatable("msg.diseases.cant_sleep").withStyle(ChatFormatting.GRAY), true);
        }

        // Фобии и аллергия (темнота, а при долгом пребывании - урон)
        applyFears(p, st);
        if (!p.isAlive() || st.remissionTicks > 0) {
            return;
        }

        // Гемофилия теперь срабатывает от реального физического урона (см. AFTER_DAMAGE), а не по таймеру.

        // Анемия: темнота в глазах от физической нагрузки (бег, прыжки, активное копание/удары), а не в покое
        if (st.has(Disease.ANEMIA)) {
            int jumps = p.tickCount % 10 == 0 ? jumpCount(p) : st.anemiaLastJumps;
            if (st.anemiaCooldown > 0) {
                if (st.anemiaExertion > 0 && p.tickCount % 5 == 0) {
                    st.anemiaExertion--;
                }
                st.anemiaLastJumps = jumps;
            } else {
                if (p.isSprinting()) {
                    st.anemiaExertion += 2;
                } else if (p.swinging) {
                    st.anemiaExertion += 1;
                } else if (st.anemiaExertion > 0 && p.tickCount % 5 == 0) {
                    st.anemiaExertion--;
                }
                if (p.tickCount % 10 == 0) {
                    if (st.anemiaLastJumps >= 0 && jumps > st.anemiaLastJumps) {
                        st.anemiaExertion += Math.min(3, jumps - st.anemiaLastJumps) * 25;
                    }
                    st.anemiaLastJumps = jumps;
                }
                if (st.anemiaExertion >= ANEMIA_EXERTION_LIMIT) {
                    st.anemiaExertion = 0;
                    st.anemiaCooldown = ANEMIA_COOLDOWN;
                    addModEffect(p, MobEffects.DARKNESS, 80, 0);
                    p.displayClientMessage(
                            Component.translatable("msg.diseases.anemia_darkness").withStyle(ChatFormatting.GRAY), true);
                }
            }
        } else {
            st.anemiaExertion = 0;
            st.anemiaLastJumps = -1;
        }

    }

    private static boolean isPhysicalTrauma(DamageSource source) {
        if (source.is(DamageTypeTags.IS_DROWNING)
                || source.is(DamageTypeTags.IS_FREEZING)
                || source.is(DamageTypes.STARVE)
                || source.is(DamageTypes.MAGIC)
                || source.is(DamageTypes.INDIRECT_MAGIC)
                || source.is(DamageTypes.WITHER)
                || source.is(DamageTypes.IN_WALL)
                || source.is(DamageTypes.IN_FIRE)
                || source.is(DamageTypes.ON_FIRE)
                || source.is(DamageTypes.CAMPFIRE)
                || source.is(DamageTypes.LAVA)
                || source.is(DamageTypes.HOT_FLOOR)
                || source.is(DamageTypes.LIGHTNING_BOLT)
                || source.is(DamageTypes.DRAGON_BREATH)
                || source.is(DamageTypes.SONIC_BOOM)
                || source.is(DamageTypes.CRAMMING)
                || source.is(DamageTypes.DRY_OUT)
                || source.is(DamageTypes.OUTSIDE_BORDER)
                || source.is(DamageTypes.FELL_OUT_OF_WORLD)
                || source.is(DamageTypes.GENERIC)
                || source.is(DamageTypes.GENERIC_KILL)
                || source.is(DamageTypes.ENDER_PEARL)) {
            return false;
        }
        return !source.typeHolder().unwrapKey()
                .map(k -> k.identifier().getNamespace().equals(Diseases.MOD_ID)
                        && !k.identifier().getPath().equals("osteoporosis"))
                .orElse(false);
    }

    private static boolean isHarshAir(ServerPlayer p) {
        Level lvl = p.level();
        if (lvl.dimension() == Level.NETHER
                || (p.isUnderWater() && !p.hasEffect(MobEffects.WATER_BREATHING))) {
            return true;
        }
        BlockPos c = p.blockPosition();
        for (int dx = -2; dx <= 2; dx++) {
            for (int dy = -3; dy <= 1; dy++) {
                for (int dz = -2; dz <= 2; dz++) {
                    BlockState bs = lvl.getBlockState(c.offset(dx, dy, dz));
                    if (CampfireBlock.isLitCampfire(bs)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static boolean isNearHeatSource(ServerPlayer p) {
        ServerLevel lvl = (ServerLevel) p.level();
        if (lvl.dimension() == Level.NETHER) {
            return true;
        }
        BlockPos feet = p.blockPosition();
        BlockPos eyePos = BlockPos.containing(p.getX(), p.getEyeY(), p.getZ());
        if (lvl.dimensionType().hasSkyLight()
                && lvl.isBrightOutside()
                && !lvl.isRaining()
                && lvl.getBiome(feet).value().getBaseTemperature() >= 1.5f
                && lvl.canSeeSky(eyePos)) {
            return true;
        }
        for (int dx = -3; dx <= 3; dx++) {
            for (int dy = -2; dy <= 2; dy++) {
                for (int dz = -3; dz <= 3; dz++) {
                    BlockState bs = lvl.getBlockState(feet.offset(dx, dy, dz));
                    if (bs.is(BlockTags.FIRE) || bs.is(Blocks.LAVA) || bs.is(Blocks.MAGMA_BLOCK)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    static int stepDiabetesSugar(PlayerState st, boolean sprintDrain, boolean stressed, int rolledPhase) {
        if (st.sugarDriftTicks <= 0) {
            boolean firstRoll = st.sugarDriftCooldown == 0;
            if (firstRoll) {
                st.sugarDrift = rolledPhase < 50 ? -1 : 1;
            } else {
                st.sugarDrift = rolledPhase < 45 ? -1 : (rolledPhase < 60 ? 0 : 1);
            }
            st.sugarDriftTicks = st.sugarDrift == 0 ? roll(12, 20) : roll(18, 35);
            st.sugarDriftCooldown = DIABETES_DRIFT_STEP_SEC;
        } else {
            st.sugarDriftTicks--;
        }

        int delta = 0;
        if (st.sugarDrift != 0 && --st.sugarDriftCooldown <= 0) {
            st.sugarDriftCooldown = DIABETES_DRIFT_STEP_SEC;
            delta += st.sugarDrift;
        }
        if (st.stressSugarTicks > 0) {
            st.stressSugarTicks--;
        }
        if (stressed) {
            if (++st.stressStepTicks >= DIABETES_STRESS_STEP_SEC) {
                st.stressStepTicks = 0;
                delta += 1;
            }
        } else if (st.stressStepTicks > 0) {
            st.stressStepTicks--;
        }
        if (sprintDrain) {
            delta -= 1;
        }
        int before = st.bloodSugar;
        st.bloodSugar = clampSugar(before + delta);
        int appliedDelta = st.bloodSugar - before;
        if (st.sugarTrendTicks > 0) {
            st.sugarTrendTicks--;
        }
        if (st.sugarTrendTicks == 0) {
            if (appliedDelta > 0) {
                st.sugarTrend = 1;
                st.sugarTrendTicks = 2;
            } else if (appliedDelta < 0) {
                st.sugarTrend = -1;
                st.sugarTrendTicks = 2;
            } else if (delta == 0) {
                st.sugarTrend = st.sugarDrift;
            } else {
                st.sugarTrend = 0;
            }
        }
        return delta;
    }

    /**
     * Реалистичный диабет: сахар в крови (норма 70–140 мг/дл) ощутимо колеблется волнами вверх/вниз (±1 каждые 2 с),
     * дополнительно растёт от еды и стресса (+1 каждые 2 с при низком HP / после физ. урона) и падает при спринте (-1 каждые 2 с).
     */
    private static void tickDiabetes(ServerPlayer p, PlayerState st) {
        if (p.isSprinting()) {
            st.sugarSprintTicks++;
        }
        if (p.tickCount % 20 != 0) {
            return;
        }
        boolean sprintDrain = st.sugarSprintTicks >= DIABETES_SPRINT_TICKS;
        if (sprintDrain) {
            st.sugarSprintTicks -= DIABETES_SPRINT_TICKS;
        }
        boolean stressed = p.getHealth() < p.getMaxHealth() * 0.5f || st.stressSugarTicks > 0;
        if (p.tickCount > 0) {
            stepDiabetesSugar(st, sprintDrain, stressed, ThreadLocalRandom.current().nextInt(100));
        }

        int sugar = st.bloodSugar;
        if (sugar < 55) {
            int amp = sugar < 40 ? 1 : 0;
            addModEffect(p, MobEffects.WEAKNESS, 60, amp);
            addModEffect(p, MobEffects.HUNGER, 60, 0);
            if (sugar < 40 && p.tickCount % 80 == 0) {
                addModEffect(p, MobEffects.DARKNESS, 40, 0);
            }
            if (p.tickCount % 100 == 0 && !hasGlucometerServer(p)) {
                p.displayClientMessage(
                        Component.translatable("msg.diseases.diabetes_hypo").withStyle(ChatFormatting.RED),
                        true);
            }
            if (sugar < 30) {
                p.hurtServer((ServerLevel) p.level(), diseaseSource(p, "diabetes_low"), DIABETES_CRIT_DAMAGE);
            }
        } else if (sugar < SUGAR_NORM_LOW) {
            addModEffect(p, MobEffects.WEAKNESS, 60, 0);
            if (p.tickCount % 300 == 0) {
                p.displayClientMessage(
                        Component.translatable("msg.diseases.diabetes_falling", String.valueOf(sugar))
                                .withStyle(ChatFormatting.YELLOW),
                        true);
            }
        } else if (sugar > SUGAR_NORM_HIGH && sugar < 180) {
            addModEffect(p, MobEffects.HUNGER, 60, 0);
            if (p.tickCount % 300 == 0) {
                p.displayClientMessage(
                        Component.translatable("msg.diseases.diabetes_high")
                                .withStyle(ChatFormatting.YELLOW),
                        true);
            }
        } else if (sugar >= 180) {
            addModEffect(p, MobEffects.NAUSEA, 100, 0);
            addModEffect(p, MobEffects.HUNGER, 60, 1);
            if (p.tickCount % 100 == 0 && !hasGlucometerServer(p)) {
                p.displayClientMessage(
                        Component.translatable("msg.diseases.diabetes_hyper").withStyle(ChatFormatting.RED),
                        true);
            }
            if (sugar >= 205) {
                p.hurtServer((ServerLevel) p.level(), diseaseSource(p, "diabetes_high"), DIABETES_CRIT_DAMAGE);
            }
        }
    }

    /** Обработка завершения использования предмета (зачарованное яблоко и еда при диабете). */
    public static void onItemFinishedUsing(ServerPlayer p, ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return;
        }
        if (stack.is(Items.ENCHANTED_GOLDEN_APPLE)) {
            cureOneDisease(p);
            PlayerState st = state(p);
            if (st.has(Disease.DIABETES)) {
                st.bloodSugar = clampSugar((st.bloodSugar + NORMAL_SUGAR) / 2);
                st.sugarTrend = 0;
                st.sugarTrendTicks = 0;
                clearDiabetesEffectsForSugar(p, st);
                sync(p);
            }
            return;
        }
        if (stack.is(ModItems.GLUCOSE_TABLET) || stack.is(ModItems.SEDATIVE)
                || stack.is(ModItems.HERBAL_ELIXIR) || stack.is(ModItems.MEMORY_TABLET)) {
            return;
        }
        if (p.isCreative() || p.isSpectator()) {
            return;
        }
        PlayerState st = state(p);
        if (stack.is(Items.POTION)) {
            PotionContents contents = stack.get(DataComponents.POTION_CONTENTS);
            if (contents != null && contents.is(Potions.WATER) && st.has(Disease.FEVER)) {
                st.feverCoolTicks = Math.max(st.feverCoolTicks, WATER_COOL_DURATION);
                if (!st.has(Disease.DIABETES) || st.bloodSugar >= SUGAR_NORM_LOW) {
                    removeIfHidden(p, MobEffects.WEAKNESS);
                }
                removeDiseaseEffects(p);
                sync(p);
                p.displayClientMessage(
                        Component.translatable("msg.diseases.fever_cooled").withStyle(ChatFormatting.AQUA), true);
            }
            return;
        }
        if (!st.has(Disease.DIABETES) || st.remissionTicks > 0) {
            return;
        }
        int delta = foodSugarDelta(stack);
        if (delta > 0) {
            adjustSugar(p, st, delta, null);
        }
    }

    /** Кусок торта со стола при диабете резко поднимает сахар. */
    public static void onCakeSliceEaten(ServerPlayer p) {
        if (p.isCreative() || p.isSpectator()) {
            return;
        }
        PlayerState st = state(p);
        if (st.has(Disease.DIABETES) && st.remissionTicks == 0) {
            adjustSugar(p, st, 32, "msg.diseases.cake_spike");
        }
    }

    private static void adjustSugar(ServerPlayer p, PlayerState st, int delta, String optionalHintKey) {
        int before = st.bloodSugar;
        st.bloodSugar = clampSugar(before + delta);
        if (st.bloodSugar > before) {
            st.sugarTrend = 1;
            st.sugarTrendTicks = 12;
        } else if (st.bloodSugar < before) {
            st.sugarTrend = -1;
            st.sugarTrendTicks = 12;
        }
        clearDiabetesEffectsForSugar(p, st);
        sync(p);
        if (optionalHintKey != null) {
            p.displayClientMessage(Component.translatable(optionalHintKey).withStyle(ChatFormatting.YELLOW), true);
        }
    }

    // ===== Медицинские предметы =====
    public static void useGlucometer(ServerPlayer p) {
        ServerLevel lvl = (ServerLevel) p.level();
        lvl.playSound(null, p.getX(), p.getY() + 1.0, p.getZ(),
                Diseases.GLUCOMETER_BEEP_SOUND, SoundSource.PLAYERS, 0.8f, 1.0f);
        PlayerState st = state(p);
        if (!st.has(Disease.DIABETES)) {
            p.displayClientMessage(
                    Component.translatable("msg.diseases.glucometer_healthy").withStyle(ChatFormatting.GREEN),
                    true);
            return;
        }
        String arrow = st.sugarTrend > 0 ? "↑" : (st.sugarTrend < 0 ? "↓" : "→");
        Component status = Component.translatable(sugarStatusKey(st.bloodSugar));
        ChatFormatting color = (st.bloodSugar >= SUGAR_NORM_LOW && st.bloodSugar <= SUGAR_NORM_HIGH)
                ? ChatFormatting.GREEN
                : (st.bloodSugar >= 55 && st.bloodSugar < 180 ? ChatFormatting.YELLOW : ChatFormatting.RED);
        p.displayClientMessage(
                Component.translatable("msg.diseases.glucometer_reading",
                        String.valueOf(st.bloodSugar), arrow, status).withStyle(color),
                true);
    }

    public static boolean useInsulinSyringe(ServerPlayer p, InteractionHand hand, ItemStack stack) {
        PlayerState st = state(p);
        if (!st.has(Disease.DIABETES)) {
            p.displayClientMessage(
                    Component.translatable("msg.diseases.insulin_not_needed").withStyle(ChatFormatting.GRAY),
                    true);
            return false;
        }
        ServerLevel lvl = (ServerLevel) p.level();
        lvl.playSound(null, p.getX(), p.getY() + 1.0, p.getZ(),
                Diseases.SYRINGE_INJECT_SOUND, SoundSource.PLAYERS, 0.9f, 1.0f);
        lvl.sendParticles(ParticleTypes.CLOUD, p.getX(), p.getY() + 1.0, p.getZ(), 5, 0.15, 0.15, 0.15, 0.01);

        adjustSugar(p, st, -55, null);
        ChatFormatting col = st.bloodSugar < 55 ? ChatFormatting.RED
                : (st.bloodSugar <= SUGAR_NORM_HIGH ? ChatFormatting.GREEN : ChatFormatting.YELLOW);
        p.displayClientMessage(
                Component.translatable("msg.diseases.insulin_used",
                        String.valueOf(st.bloodSugar),
                        Component.translatable(sugarStatusKey(st.bloodSugar)))
                        .withStyle(col),
                true);

        p.getCooldowns().addCooldown(stack, 30);
        if (!p.isCreative()) {
            stack.shrink(1);
            ItemStack empty = new ItemStack(ModItems.EMPTY_SYRINGE);
            if (stack.isEmpty()) {
                p.setItemInHand(hand, empty);
            } else if (!p.getInventory().add(empty)) {
                p.drop(empty, false);
            }
        }
        return true;
    }

    public static void useGlucoseTablet(ServerPlayer p) {
        ServerLevel lvl = (ServerLevel) p.level();
        lvl.playSound(null, p.getX(), p.getY() + 1.0, p.getZ(),
                Diseases.MEDICINE_USE_SOUND, SoundSource.PLAYERS, 0.7f, 1.2f);
        PlayerState st = state(p);
        if (st.has(Disease.DIABETES)) {
            adjustSugar(p, st, 35, null);
            p.displayClientMessage(
                    Component.translatable("msg.diseases.glucose_used", String.valueOf(st.bloodSugar))
                            .withStyle(st.bloodSugar >= 180 ? ChatFormatting.RED : ChatFormatting.AQUA),
                    true);
        } else {
            p.displayClientMessage(Component.translatable("msg.diseases.glucose_snack").withStyle(ChatFormatting.AQUA), true);
        }
    }

    public static boolean useBandage(ServerPlayer p, InteractionHand hand, ItemStack stack) {
        PlayerState st = state(p);
        boolean injured = p.getHealth() < p.getMaxHealth();
        boolean hasBleed = st.has(Disease.HEMOPHILIA);
        if (!injured && !hasBleed) {
            p.displayClientMessage(Component.translatable("msg.diseases.bandage_not_needed").withStyle(ChatFormatting.GRAY), true);
            return false;
        }
        if (injured) {
            p.heal(2.0f);
        }
        if (hasBleed) {
            st.bleedVisualTicks = 0;
            removeIfHidden(p, MobEffects.POISON);
        }
        st.bandageTicks = Math.max(st.bandageTicks, BANDAGE_DURATION);
        ServerLevel lvl = (ServerLevel) p.level();
        lvl.playSound(null, p.getX(), p.getY() + 1.0, p.getZ(),
                Diseases.BANDAGE_WRAP_SOUND, SoundSource.PLAYERS, 0.9f, 0.95f + ThreadLocalRandom.current().nextFloat() * 0.1f);
        p.getCooldowns().addCooldown(stack, 20);
        if (!p.isCreative()) {
            stack.shrink(1);
        }
        sync(p);
        p.displayClientMessage(
                Component.translatable("msg.diseases.bandage_used").withStyle(ChatFormatting.GREEN),
                true);
        return true;
    }

    public static void useSedative(ServerPlayer p) {
        PlayerState st = state(p);
        resetPhobiaExposure(st);
        st.sedativeTicks = Math.max(st.sedativeTicks, SEDATIVE_DURATION);
        if (!st.has(Disease.NIGHT_BLINDNESS) && !st.has(Disease.ANEMIA)
                && !(st.has(Disease.DIABETES) && st.bloodSugar < 40)) {
            removeIfHidden(p, MobEffects.DARKNESS);
        }
        if (!st.has(Disease.BLINDNESS) && (!st.has(Disease.ASTHMA) || st.inhalerTicks > 0)) {
            removeIfHidden(p, MobEffects.BLINDNESS);
        }
        removeDiseaseEffects(p);
        ServerLevel lvl = (ServerLevel) p.level();
        lvl.playSound(null, p.getX(), p.getY() + 1.0, p.getZ(),
                Diseases.MEDICINE_USE_SOUND, SoundSource.PLAYERS, 0.85f, 1.0f);
        sync(p);
        p.displayClientMessage(
                Component.translatable("msg.diseases.sedative_used").withStyle(ChatFormatting.AQUA),
                true);
    }

    public static boolean useNasalDrops(ServerPlayer p, InteractionHand hand, ItemStack stack) {
        PlayerState st = state(p);
        st.allergyGuardTicks = Math.max(st.allergyGuardTicks, NASAL_DROPS_DURATION);
        st.exposureFlowers = 0;
        if (!st.has(Disease.BLINDNESS) && (!st.has(Disease.ASTHMA) || st.inhalerTicks > 0)) {
            removeIfHidden(p, MobEffects.BLINDNESS);
        }
        st.panicking = isPanicActive(p, st);
        ServerLevel lvl = (ServerLevel) p.level();
        lvl.playSound(null, p.getX(), p.getY() + 1.0, p.getZ(),
                Diseases.NASAL_SPRAY_SOUND, SoundSource.PLAYERS, 0.85f, 0.95f + ThreadLocalRandom.current().nextFloat() * 0.1f);
        lvl.sendParticles(ParticleTypes.SPLASH, p.getX(), p.getY() + 1.35, p.getZ(), 4, 0.12, 0.1, 0.12, 0.01);
        p.getCooldowns().addCooldown(stack, 20);
        if (!p.isCreative()) {
            stack.shrink(1);
        }
        sync(p);
        p.displayClientMessage(
                Component.translatable("msg.diseases.nasal_used").withStyle(ChatFormatting.AQUA),
                true);
        return true;
    }

    public static boolean useInhaler(ServerPlayer p, InteractionHand hand, ItemStack stack) {
        PlayerState st = state(p);
        st.inhalerTicks = Math.max(st.inhalerTicks, INHALER_DURATION);
        st.sprintTicks = 0;
        if (!st.has(Disease.BLINDNESS) && (!st.has(Disease.ALLERGY) || st.allergyGuardTicks > 0 || st.sedativeTicks > 0)) {
            removeIfHidden(p, MobEffects.BLINDNESS);
        }
        ServerLevel lvl = (ServerLevel) p.level();
        lvl.playSound(null, p.getX(), p.getY() + 1.0, p.getZ(),
                Diseases.INHALER_PUFF_SOUND, SoundSource.PLAYERS, 0.9f, 0.95f + ThreadLocalRandom.current().nextFloat() * 0.1f);
        lvl.sendParticles(ParticleTypes.CLOUD, p.getX(), p.getY() + 1.35, p.getZ(), 4, 0.1, 0.08, 0.1, 0.01);
        p.getCooldowns().addCooldown(stack, 20);
        if (!p.isCreative()) {
            stack.hurtAndBreak(1, p, hand);
        }
        sync(p);
        p.displayClientMessage(
                Component.translatable("msg.diseases.inhaler_used").withStyle(ChatFormatting.GREEN),
                true);
        return true;
    }

    public static boolean useSplint(ServerPlayer p, InteractionHand hand, ItemStack stack) {
        PlayerState st = state(p);
        st.splintTicks = Math.max(st.splintTicks, SPLINT_DURATION);
        ServerLevel lvl = (ServerLevel) p.level();
        lvl.playSound(null, p.getX(), p.getY() + 1.0, p.getZ(),
                Diseases.SPLINT_APPLY_SOUND, SoundSource.PLAYERS, 0.9f, 0.95f + ThreadLocalRandom.current().nextFloat() * 0.1f);
        p.getCooldowns().addCooldown(stack, 20);
        if (!p.isCreative()) {
            stack.shrink(1);
        }
        syncAttributes(p, st);
        sync(p);
        p.displayClientMessage(
                Component.translatable("msg.diseases.splint_used").withStyle(ChatFormatting.GREEN),
                true);
        return true;
    }

    public static void useHerbalElixir(ServerPlayer p) {
        PlayerState st = state(p);
        st.elixirTicks = Math.max(st.elixirTicks, ELIXIR_DURATION);
        if (!st.has(Disease.DIABETES) || st.bloodSugar >= SUGAR_NORM_LOW) {
            removeIfHidden(p, MobEffects.WEAKNESS);
        }
        ServerLevel lvl = (ServerLevel) p.level();
        lvl.playSound(null, p.getX(), p.getY() + 1.0, p.getZ(),
                Diseases.MEDICINE_USE_SOUND, SoundSource.PLAYERS, 0.85f, 0.92f);
        sync(p);
        p.displayClientMessage(
                Component.translatable("msg.diseases.elixir_used").withStyle(ChatFormatting.GREEN),
                true);
    }

    public static void useMemoryTablet(ServerPlayer p) {
        PlayerState st = state(p);
        st.memoryTicks = Math.max(st.memoryTicks, MEMORY_DURATION);
        ServerLevel lvl = (ServerLevel) p.level();
        lvl.playSound(null, p.getX(), p.getY() + 1.0, p.getZ(),
                Diseases.MEDICINE_USE_SOUND, SoundSource.PLAYERS, 0.8f, 1.3f);
        sync(p);
        p.displayClientMessage(
                Component.translatable("msg.diseases.memory_used")
                        .withStyle(ChatFormatting.LIGHT_PURPLE),
                true);
    }

    static String resolvePanicCause(
            boolean water, boolean rainOnly, int exposureWater,
            boolean tight, int exposureTight,
            boolean height, int exposureHeight,
            boolean sun, int exposureSun,
            boolean flowers, int exposureFlowers) {
        if (water && exposureWater >= PANIC_AFTER) {
            return rainOnly ? "panic_rain" : "panic_water";
        }
        if (tight && exposureTight >= PANIC_AFTER) {
            return "panic_tight";
        }
        if (height && exposureHeight >= PANIC_AFTER) {
            return "panic_height";
        }
        if (sun && exposureSun >= PANIC_AFTER) {
            return "panic_sun";
        }
        if (flowers && exposureFlowers >= PANIC_AFTER) {
            return "panic_flowers";
        }
        return null;
    }

    private static boolean isPanicActive(ServerPlayer p, PlayerState st) {
        if (p.isCreative() || p.isSpectator() || st.sedativeTicks > 0 || st.remissionTicks > 0) {
            return false;
        }
        boolean water = st.has(Disease.AQUAPHOBIA) && st.exposureWater >= PANIC_AFTER && p.isInWaterOrRain();
        boolean rainOnly = water && !p.isInWater();
        boolean tight = st.has(Disease.CLAUSTROPHOBIA) && st.exposureTight >= PANIC_AFTER && !p.isInWater() && cramped(p);
        boolean height = st.has(Disease.ACROPHOBIA) && st.exposureHeight >= PANIC_AFTER
                && !p.getAbilities().flying && !p.isInWater() && !p.isFallFlying() && nearDrop(p);
        boolean sun = st.has(Disease.HELIOPHOBIA) && st.exposureSun >= PANIC_AFTER && inDirectSunlight(p);
        boolean flowers = st.has(Disease.ALLERGY) && st.allergyGuardTicks == 0
                && st.exposureFlowers >= PANIC_AFTER && (nearFlowers(p) || holdsFlower(p));
        return resolvePanicCause(water, rainOnly, st.exposureWater,
                tight, st.exposureTight,
                height, st.exposureHeight,
                sun, st.exposureSun,
                flowers, st.exposureFlowers) != null;
    }

    /**
     * Фобии и аллергия. Пока игрок в "опасном месте", копится паника: сначала темнеет в глазах,
     * а если остаться дольше PANIC_AFTER секунд - начинается паническая атака с уроном и сердцебиением.
     */
    private static void applyFears(ServerPlayer p, PlayerState st) {
        if (p.tickCount % 20 != 0) {
            return;
        }
        if (st.sedativeTicks > 0) {
            st.exposureWater = Math.max(0, st.exposureWater - 2);
            st.exposureTight = Math.max(0, st.exposureTight - 2);
            st.exposureHeight = Math.max(0, st.exposureHeight - 2);
            st.exposureFlowers = Math.max(0, st.exposureFlowers - 2);
            st.exposureSun = Math.max(0, st.exposureSun - 2);
            if (st.panicking) {
                st.panicking = false;
                sync(p);
            }
            return;
        }
        boolean water = st.has(Disease.AQUAPHOBIA) && p.isInWaterOrRain();
        boolean rainOnly = water && !p.isInWater();
        boolean tight = st.has(Disease.CLAUSTROPHOBIA) && !p.isInWater() && cramped(p);
        boolean height = st.has(Disease.ACROPHOBIA) && !p.getAbilities().flying && !p.isInWater() && !p.isFallFlying() && nearDrop(p);
        boolean flowers = st.has(Disease.ALLERGY) && st.allergyGuardTicks == 0 && (nearFlowers(p) || holdsFlower(p));
        boolean sun = st.has(Disease.HELIOPHOBIA) && inDirectSunlight(p);

        st.exposureWater = water ? Math.min(st.exposureWater + 1, 30) : Math.max(0, st.exposureWater - 2);
        st.exposureTight = tight ? Math.min(st.exposureTight + 1, 30) : Math.max(0, st.exposureTight - 2);
        st.exposureHeight = height ? Math.min(st.exposureHeight + 1, 30) : Math.max(0, st.exposureHeight - 2);
        st.exposureFlowers = flowers ? Math.min(st.exposureFlowers + 1, 30) : Math.max(0, st.exposureFlowers - 2);
        st.exposureSun = sun ? Math.min(st.exposureSun + 1, 30) : Math.max(0, st.exposureSun - 2);

        if (water) {
            addModEffect(p, MobEffects.DARKNESS, 80, 0);
            p.displayClientMessage(
                    Component.translatable(rainOnly ? "msg.diseases.fear_rain" : "msg.diseases.fear_water")
                            .withStyle(ChatFormatting.RED),
                    true);
        }
        if (tight) {
            addModEffect(p, MobEffects.DARKNESS, 80, 0);
            p.displayClientMessage(
                    Component.translatable("msg.diseases.fear_tight").withStyle(ChatFormatting.RED), true);
        }
        if (height) {
            addModEffect(p, MobEffects.DARKNESS, 80, 0);
            p.displayClientMessage(
                    Component.translatable("msg.diseases.fear_height").withStyle(ChatFormatting.RED), true);
        }
        if (flowers) {
            addModEffect(p, MobEffects.BLINDNESS, 60, 0);
            p.displayClientMessage(
                    Component.translatable("msg.diseases.fear_flowers").withStyle(ChatFormatting.YELLOW), true);
        }
        if (sun) {
            addModEffect(p, MobEffects.DARKNESS, 80, 0);
            p.displayClientMessage(
                    Component.translatable("msg.diseases.fear_sun").withStyle(ChatFormatting.RED), true);
        }

        String cause = resolvePanicCause(
                water, rainOnly, st.exposureWater,
                tight, st.exposureTight,
                height, st.exposureHeight,
                sun, st.exposureSun,
                flowers, st.exposureFlowers);
        boolean panicNow = cause != null;

        if (panicNow != st.panicking) {
            st.panicking = panicNow;
            sync(p);
        }

        if (cause != null) {
            p.displayClientMessage(
                    Component.translatable("msg.diseases.fear_panic").withStyle(ChatFormatting.DARK_RED), true);
            p.hurtServer((ServerLevel) p.level(), diseaseSource(p, cause), PANIC_DAMAGE);
        }
    }

    /** Находится ли игрок днём в ясную погоду под открытым небом. */
    private static boolean inDirectSunlight(ServerPlayer p) {
        ServerLevel lvl = (ServerLevel) p.level();
        if (!lvl.dimensionType().hasSkyLight() || !lvl.isBrightOutside()
                || lvl.isRaining() || lvl.isThundering() || p.isInWater()) {
            return false;
        }
        BlockPos eyePos = BlockPos.containing(p.getX(), p.getEyeY(), p.getZ());
        return lvl.canSeeSky(eyePos);
    }

    /** Шанс выронить предмет из главной руки при «Слабых руках» с откатом 15–20 секунд. */
    private static void tryWeakHandsDrop(ServerPlayer p, int chancePercent) {
        if (p.isCreative() || p.isSpectator() || !p.isAlive()) {
            return;
        }
        PlayerState st = state(p);
        if (!st.has(Disease.WEAK_HANDS) || st.dropCooldown > 0) {
            return;
        }
        ItemStack held = p.getMainHandItem();
        if (held.isEmpty() || ThreadLocalRandom.current().nextInt(100) >= chancePercent) {
            return;
        }
        st.dropCooldown = roll(300, 400);
        ItemStack dropped = held.copy();
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        p.drop(dropped, false, true);

        ServerLevel lvl = (ServerLevel) p.level();
        lvl.playSound(null, p.getX(), p.getY() + 1.0, p.getZ(),
                SoundEvents.BUNDLE_DROP_CONTENTS, SoundSource.PLAYERS, 0.9f, 0.9f);
        lvl.sendParticles(ParticleTypes.CLOUD, p.getX(), p.getY() + 1.0, p.getZ(), 6, 0.2, 0.15, 0.2, 0.02);
        p.displayClientMessage(
                Component.translatable("msg.diseases.weak_hands_drop").withStyle(ChatFormatting.RED), true);
    }

    /**
     * Неуважение к пчёлам: пчёлы в радиусе 16 блоков при прямой видимости
     * мгновенно злятся на игрока и летят жалить без удара (до 4 новых пчёл в секунду).
     */
    private static void tickBeeDisrespect(ServerPlayer p) {
        ServerLevel lvl = (ServerLevel) p.level();
        if (lvl.getDifficulty() == Difficulty.PEACEFUL) {
            return;
        }
        List<Bee> bees = lvl.getEntitiesOfClass(Bee.class, p.getBoundingBox().inflate(BEE_RADIUS),
                b -> b.isAlive() && !b.hasStung() && b.getTarget() != p);
        if (bees.isEmpty()) {
            return;
        }
        int provoked = 0;
        for (Bee bee : bees) {
            if (bee.hasLineOfSight(p)) {
                bee.setPersistentAngerTarget(EntityReference.of(p));
                bee.startPersistentAngerTimer();
                bee.setTarget(p);
                provoked++;
                if (provoked >= BEE_MAX_PER_SEC) {
                    break;
                }
            }
        }
    }

    /** Держит ли игрок цветок в любой руке. */
    private static boolean holdsFlower(ServerPlayer p) {
        return p.getMainHandItem().is(ItemTags.FLOWERS) || p.getOffhandItem().is(ItemTags.FLOWERS);
    }

    /** Зачарованное золотое яблоко вылечивает одну случайную болезнь. */
    public static void cureOneDisease(ServerPlayer p) {
        PlayerState st = state(p);
        if (st.diseases.isEmpty()) {
            return;
        }

        List<Disease> owned = new ArrayList<>(st.diseases);
        Disease cured = owned.get(ThreadLocalRandom.current().nextInt(owned.size()));
        st.diseases.remove(cured);
        afterDiseaseRemoved(p, st, cured);

        p.sendSystemMessage(Component.translatable("msg.diseases.apple_cured")
                .withStyle(ChatFormatting.GREEN)
                .append(Component.translatable(cured.titleKey()).withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD)));
    }

    /** Сообщает всем клиентам, у кого сейчас нет левой руки (для отрисовки модели). */
    public static void broadcastArmless(MinecraftServer server) {
        List<Integer> ids = collectArmlessIds(server);
        sendArmless(server, ids);
    }

    private static void broadcastArmlessIfChanged(MinecraftServer server) {
        List<Integer> ids = collectArmlessIds(server);
        Set<Integer> current = new HashSet<>(ids);
        if (lastBroadcastArmless != null && lastBroadcastArmless.equals(current)) {
            return;
        }
        sendArmless(server, ids);
    }

    private static List<Integer> collectArmlessIds(MinecraftServer server) {
        List<Integer> ids = new ArrayList<>();
        for (ServerPlayer q : server.getPlayerList().getPlayers()) {
            if (!q.isCreative() && !q.isSpectator() && state(q).remissionTicks == 0 && state(q).has(Disease.NO_LEFT_HAND)) {
                ids.add(q.getId());
            }
        }
        return ids;
    }

    private static void sendArmless(MinecraftServer server, List<Integer> ids) {
        lastBroadcastArmless = new HashSet<>(ids);
        ArmlessSyncPayload payload = new ArmlessSyncPayload(ids);
        for (ServerPlayer q : server.getPlayerList().getPlayers()) {
            if (ServerPlayNetworking.canSend(q, ArmlessSyncPayload.ID)) {
                ServerPlayNetworking.send(q, payload);
            }
        }
    }

    /** Сообщает всем клиентам список игроков, которые сейчас заикаются (в Креативе и Спектаторе отключено). */
    public static void broadcastStutter(MinecraftServer server) {
        List<UUID> ids = collectStutterIds(server);
        sendStutter(server, ids);
    }

    private static void broadcastStutterIfChanged(MinecraftServer server) {
        List<UUID> ids = collectStutterIds(server);
        Set<UUID> current = new HashSet<>(ids);
        if (lastBroadcastStutter != null && lastBroadcastStutter.equals(current)) {
            return;
        }
        sendStutter(server, ids);
    }

    private static List<UUID> collectStutterIds(MinecraftServer server) {
        List<UUID> ids = new ArrayList<>();
        for (ServerPlayer q : server.getPlayerList().getPlayers()) {
            if (!q.isCreative() && !q.isSpectator() && state(q).remissionTicks == 0 && state(q).has(Disease.STUTTER)) {
                ids.add(q.getUUID());
            }
        }
        return ids;
    }

    private static void sendStutter(MinecraftServer server, List<UUID> ids) {
        lastBroadcastStutter = new HashSet<>(ids);
        StutterSyncPayload payload = new StutterSyncPayload(ids);
        for (ServerPlayer q : server.getPlayerList().getPlayers()) {
            if (ServerPlayNetworking.canSend(q, StutterSyncPayload.ID)) {
                ServerPlayNetworking.send(q, payload);
            }
        }
    }

    /** Источник урона болезни: своё "тип урона" даёт нормальное сообщение о смерти (см. lang-файлы). */
    private static DamageSource diseaseSource(ServerPlayer p, String id) {
        var registry = ((ServerLevel) p.level()).registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE);
        return new DamageSource(registry.getOrThrow(ResourceKey.create(
                Registries.DAMAGE_TYPE, Identifier.fromNamespaceAndPath(Diseases.MOD_ID, id))));
    }

    /** Добавляет или убирает модификатор атрибута (рост, здоровье) в зависимости от болезни. */
    private static void syncModifier(ServerPlayer p, Holder<Attribute> attribute, Identifier id,
                                     double amount, AttributeModifier.Operation op, boolean wanted) {
        AttributeInstance inst = p.getAttribute(attribute);
        if (inst == null) {
            return;
        }
        boolean present = inst.getModifier(id) != null;
        if (wanted && !present) {
            inst.addTransientModifier(new AttributeModifier(id, amount, op));
        } else if (!wanted && present) {
            inst.removeModifier(id);
        }
    }

    /** Есть ли цветы в радиусе 2 блоков. */
    private static boolean nearFlowers(ServerPlayer p) {
        BlockPos c = p.blockPosition();
        for (int dx = -2; dx <= 2; dx++) {
            for (int dy = -1; dy <= 2; dy++) {
                for (int dz = -2; dz <= 2; dz++) {
                    if (p.level().getBlockState(c.offset(dx, dy, dz)).is(BlockTags.FLOWERS)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** Тесно ли игроку: от 5 твёрдых блоков вокруг ног/головы И низкий потолок над головой. */
    private static boolean cramped(ServerPlayer p) {
        BlockPos feet = p.blockPosition();
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        int filled = 0;
        for (int[] d : dirs) {
            for (int dy = 0; dy <= 1; dy++) {
                BlockPos pos = feet.offset(d[0], dy, d[1]);
                BlockState bs = p.level().getBlockState(pos);
                if (bs.blocksMotion() && !bs.getCollisionShape(p.level(), pos).isEmpty()) {
                    filled++;
                }
            }
        }
        if (filled < 5) {
            return false;
        }
        int maxCeil = state(p).has(Disease.GIGANTISM) ? 3 : 2;
        for (int dy = 1; dy <= maxCeil; dy++) {
            BlockPos ceiling = feet.above(dy);
            BlockState cs = p.level().getBlockState(ceiling);
            if (cs.blocksMotion() && !cs.getCollisionShape(p.level(), ceiling).isEmpty()) {
                return true;
            }
        }
        return false;
    }

    /** Заикание: к части слов добавляется повтор первой буквы. */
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

    private static boolean isOpenAt(Level lvl, BlockPos pos) {
        BlockState bs = lvl.getBlockState(pos);
        return bs.isAir() || !bs.blocksMotion() || bs.getCollisionShape(lvl, pos).isEmpty();
    }

    private static boolean isWallBlocking(Level lvl, BlockPos step) {
        return !isOpenAt(lvl, step) && !isOpenAt(lvl, step.above());
    }

    private static boolean hasDropAt(Level lvl, BlockPos pos) {
        if (!isOpenAt(lvl, pos)) {
            return false;
        }
        int air = 0;
        for (int i = 1; i <= 10; i++) {
            BlockState bs = lvl.getBlockState(pos.below(i));
            if (bs.isAir() || !bs.blocksMotion() || !bs.getFluidState().isEmpty()) {
                air++;
            } else {
                break;
            }
        }
        return air >= 9;
    }

    /** Есть ли рядом (1–2 блока без глухой стены между игроком и краем) обрыв глубиной 9+ блоков. Вода, лава и растения не считаются "полом". */
    private static boolean nearDrop(ServerPlayer p) {
        Level lvl = p.level();
        BlockPos base = p.blockPosition();
        int[][] cardinals = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int[] d : cardinals) {
            BlockPos step1 = base.offset(d[0], 0, d[1]);
            if (hasDropAt(lvl, step1)) {
                return true;
            }
            if (!isWallBlocking(lvl, step1) && hasDropAt(lvl, base.offset(d[0] * 2, 0, d[1] * 2))) {
                return true;
            }
        }
        int[][] diagonals = {{1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
        for (int[] d : diagonals) {
            if (isWallBlocking(lvl, base.offset(d[0], 0, 0)) && isWallBlocking(lvl, base.offset(0, 0, d[1]))) {
                continue;
            }
            if (hasDropAt(lvl, base.offset(d[0], 0, d[1]))) {
                return true;
            }
        }
        return false;
    }

    // ===== ОКР =====
    private static int jumpCount(ServerPlayer p) {
        return p.getStats().getValue(Stats.CUSTOM.get(Stats.JUMP));
    }

    private static void tickOcd(MinecraftServer server, ServerPlayer p, PlayerState st) {
        if (!st.has(Disease.OCD) || p.isCreative() || p.isSpectator() || st.remissionTicks > 0) {
            if (st.task != null) {
                st.task = null;
                st.ocdCooldown = roll(OCD_MIN, OCD_MAX);
            }
            return;
        }

        if (st.task == null) {
            if (--st.ocdCooldown <= 0) {
                OcdTask t = new OcdTask();
                t.jump = ThreadLocalRandom.current().nextBoolean();
                t.needed = roll(3, 6);
                t.lastJumps = jumpCount(p);
                t.lastSneak = p.isShiftKeyDown();
                st.task = t;
                p.sendSystemMessage(Component.translatable("msg.diseases.ocd.prompt", taskComponent(t))
                        .withStyle(ChatFormatting.DARK_RED));
            }
            return;
        }

        OcdTask t = st.task;
        if (t.jump) {
            int now = jumpCount(p);
            t.progress += Math.max(0, now - t.lastJumps);
            t.lastJumps = now;
        } else {
            boolean sneak = p.isShiftKeyDown();
            if (sneak && !t.lastSneak) {
                t.progress++;
            }
            t.lastSneak = sneak;
        }
        t.ticksLeft--;

        if (t.progress >= t.needed) {
            st.task = null;
            st.ocdCooldown = roll(OCD_MIN, OCD_MAX);
            p.displayClientMessage(Component.translatable("msg.diseases.ocd.relieved").withStyle(ChatFormatting.GREEN), true);
        } else if (t.ticksLeft <= 0) {
            st.task = null;
            st.ocdCooldown = roll(OCD_MIN, OCD_MAX);
            if (!p.hurtServer((ServerLevel) p.level(), diseaseSource(p, "ocd"), Float.MAX_VALUE)) {
                p.kill((ServerLevel) p.level());
            }
        } else if (t.ticksLeft % 10 == 0) {
            p.displayClientMessage(Component.translatable("msg.diseases.ocd.progress",
                    taskComponent(t),
                    String.valueOf(t.progress),
                    String.valueOf(t.needed),
                    String.valueOf((t.ticksLeft + 19) / 20)).withStyle(ChatFormatting.RED), true);
        }
    }

    private static Component taskComponent(OcdTask t) {
        int rem10 = t.needed % 10;
        int rem100 = t.needed % 100;
        boolean few = rem10 >= 2 && rem10 <= 4 && (rem100 < 12 || rem100 > 14);
        String key = (t.jump ? "ocd.diseases.task.jump." : "ocd.diseases.task.sneak.") + (few ? "few" : "many");
        return Component.translatable(key, String.valueOf(t.needed));
    }

    // ===== Команды =====
    /** Выдавать, снимать и очищать болезни может только оператор / хост с включёнными читами. */
    private static boolean isAdmin(CommandSourceStack source) {
        return source.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER);
    }

    private static List<String> diseaseNames() {
        List<String> names = new ArrayList<>();
        for (Disease d : Disease.values()) {
            names.add(d.title);
        }
        return names;
    }

    /** Ищет болезнь по id (blindness), английскому (Blindness) или русскому названию (Слепота). */
    private static Disease findDisease(String query) {
        String q = query.trim();
        for (Disease d : Disease.values()) {
            if (d.id.equalsIgnoreCase(q) || d.title.equalsIgnoreCase(q) || d.titleRu.equalsIgnoreCase(q)) {
                return d;
            }
        }
        return null;
    }

    private static List<String> giveNames() {
        List<String> names = diseaseNames();
        names.add("all");
        return names;
    }

    private static boolean isAllQuery(String s) {
        return s.equalsIgnoreCase("all") || s.equalsIgnoreCase("все");
    }

    private static String stripQuotes(String s) {
        if (s.length() >= 2 && s.startsWith("\"") && s.endsWith("\"")) {
            return s.substring(1, s.length() - 1).trim();
        }
        return s;
    }

    private static ServerPlayer findOnlinePlayer(MinecraftServer server, String name) {
        for (ServerPlayer sp : server.getPlayerList().getPlayers()) {
            if (sp.getScoreboardName().equalsIgnoreCase(name)) {
                return sp;
            }
        }
        return null;
    }

    private record ParsedTarget(ServerPlayer target, String query) {}

    /** Разбирает "<болезнь> [игрок]": если игрока в конце нет - выбирается сам отправитель команды. */
    private static ParsedTarget parseTargetAndQuery(CommandContext<CommandSourceStack> ctx, String raw, boolean allowAll)
            throws CommandSyntaxException {
        String trimmed = raw.trim();
        String unquoted = stripQuotes(trimmed);
        if (findDisease(unquoted) != null || (allowAll && isAllQuery(unquoted))) {
            return new ParsedTarget(ctx.getSource().getPlayerOrException(), unquoted);
        }
        int lastSpace = trimmed.lastIndexOf(' ');
        if (lastSpace > 0) {
            String head = stripQuotes(trimmed.substring(0, lastSpace).trim());
            String tail = trimmed.substring(lastSpace + 1).trim();
            if (findDisease(head) != null || (allowAll && isAllQuery(head))) {
                ServerPlayer target;
                if (tail.equalsIgnoreCase("@s")) {
                    target = ctx.getSource().getPlayerOrException();
                } else if (tail.startsWith("@")) {
                    Entity selected = new EntitySelectorParser(new StringReader(tail), true).parse().findSingleEntity(ctx.getSource());
                    if (!(selected instanceof ServerPlayer sp)) {
                        ctx.getSource().sendFailure(Component.translatable("cmd.diseases.player_not_found", tail));
                        return null;
                    }
                    target = sp;
                } else {
                    target = findOnlinePlayer(ctx.getSource().getServer(), tail);
                }
                if (target == null) {
                    ctx.getSource().sendFailure(Component.translatable("cmd.diseases.player_not_found", tail));
                    return null;
                }
                return new ParsedTarget(target, head);
            }
        }
        ctx.getSource().sendFailure(Component.translatable("cmd.diseases.unknown_disease"));
        return null;
    }

    private static CompletableFuture<Suggestions> suggestDiseaseOrPlayer(
            CommandContext<CommandSourceStack> ctx, SuggestionsBuilder builder, boolean allowAll) {
        String rem = builder.getRemaining();
        int lastSpace = rem.lastIndexOf(' ');
        if (lastSpace > 0) {
            String prefix = stripQuotes(rem.substring(0, lastSpace).trim());
            if (findDisease(prefix) != null || (allowAll && isAllQuery(prefix))) {
                SuggestionsBuilder playerBuilder = builder.createOffset(builder.getStart() + lastSpace + 1);
                List<String> players = new ArrayList<>();
                for (ServerPlayer sp : ctx.getSource().getServer().getPlayerList().getPlayers()) {
                    players.add(sp.getScoreboardName());
                }
                return SharedSuggestionProvider.suggest(players, playerBuilder);
            }
        }
        return SharedSuggestionProvider.suggest(allowAll ? giveNames() : diseaseNames(), builder);
    }

    private static boolean isSelf(CommandSourceStack source, ServerPlayer target) {
        return source.getEntity() == target;
    }

    /** Выдаёт все доступные болезни сразу (без спама в чат, с учётом взаимоисключений). Возвращает число новых. */
    private static int grantAll(ServerPlayer p) {
        PlayerState st = state(p);
        int count = 0;
        for (Disease d : Disease.values()) {
            if (isCompatible(st, d) && st.diseases.add(d)) {
                count++;
                if (d == Disease.OCD) {
                    st.ocdCooldown = roll(OCD_MIN, OCD_MAX);
                    st.task = null;
                }
                if (d == Disease.DIABETES) {
                    st.bloodSugar = NORMAL_SUGAR;
                    resetDiabetesTransients(st);
                }
            }
        }
        syncAttributes(p, st);
        sync(p);
        broadcastArmless(((ServerLevel) p.level()).getServer());
        broadcastStutter(((ServerLevel) p.level()).getServer());
        return count;
    }

    private static int executeClear(CommandSourceStack source, ServerPlayer target) {
        clearDiseases(target);
        if (isSelf(source, target)) {
            source.sendSuccess(() -> Component.translatable("cmd.diseases.clear_self"), false);
        } else {
            target.sendSystemMessage(Component.translatable("cmd.diseases.clear_target").withStyle(ChatFormatting.GREEN));
            source.sendSuccess(() -> Component.translatable("cmd.diseases.clear_other", target.getScoreboardName()), false);
        }
        return 1;
    }

    private static int executeRandom(CommandSourceStack source, ServerPlayer target) {
        if (!giveRandom(target)) {
            source.sendFailure(isSelf(source, target)
                    ? Component.translatable("cmd.diseases.all_already_self")
                    : Component.translatable("cmd.diseases.all_already_other", target.getScoreboardName()));
            return 0;
        }
        if (!isSelf(source, target)) {
            source.sendSuccess(() -> Component.translatable("cmd.diseases.random_other", target.getScoreboardName()), false);
        }
        return 1;
    }

    private static int executeSetSugar(CommandSourceStack source, ServerPlayer target, int value) {
        PlayerState st = state(target);
        if (!st.has(Disease.DIABETES)) {
            source.sendFailure(isSelf(source, target)
                    ? Component.translatable("cmd.diseases.no_diabetes_self")
                    : Component.translatable("cmd.diseases.no_diabetes_other", target.getScoreboardName()));
            return 0;
        }
        st.bloodSugar = clampSugar(value);
        st.sugarTrend = 0;
        st.sugarTrendTicks = 0;
        clearDiabetesEffectsForSugar(target, st);
        sync(target);
        Component status = Component.translatable(sugarStatusKey(st.bloodSugar));
        if (isSelf(source, target)) {
            source.sendSuccess(() -> Component.translatable("cmd.diseases.sugar_set_self",
                    String.valueOf(st.bloodSugar), status), false);
        } else {
            source.sendSuccess(() -> Component.translatable("cmd.diseases.sugar_set_other",
                    target.getScoreboardName(), String.valueOf(st.bloodSugar), status), false);
        }
        return 1;
    }

    private static void registerCommands() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                dispatcher.register(Commands.literal("disease")
                        // /disease list - список ВСЕХ болезней мода ([+] = у тебя есть)
                        .then(Commands.literal("list").executes(ctx -> {
                            ServerPlayer p = ctx.getSource().getPlayerOrException();
                            PlayerState st = state(p);
                            ctx.getSource().sendSuccess(() -> Component
                                    .translatable("cmd.diseases.list_header", String.valueOf(Disease.values().length))
                                    .withStyle(ChatFormatting.YELLOW), false);
                            for (Disease d : Disease.values()) {
                                boolean has = st.has(d);
                                Component line = Component.literal(has ? "[+] " : "[ ] ")
                                        .withStyle(has ? ChatFormatting.RED : ChatFormatting.DARK_GRAY)
                                        .append(Component.translatable(d.titleKey()).withStyle(ChatFormatting.WHITE))
                                        .append(Component.literal(" - ").withStyle(ChatFormatting.GRAY))
                                        .append(Component.translatable(d.descriptionKey()).withStyle(ChatFormatting.GRAY));
                                ctx.getSource().sendSuccess(() -> line, false);
                            }
                            return 1;
                        }))
                        // /disease info <название> - как именно работает болезнь (доступно всем)
                        .then(Commands.literal("info")
                                .then(Commands.argument("name", StringArgumentType.greedyString())
                                        .suggests((ctx, builder) ->
                                                SharedSuggestionProvider.suggest(diseaseNames(), builder))
                                        .executes(ctx -> {
                                            Disease d = findDisease(stripQuotes(StringArgumentType.getString(ctx, "name")));
                                            if (d == null) {
                                                ctx.getSource().sendFailure(
                                                        Component.translatable("cmd.diseases.unknown_disease"));
                                                return 0;
                                            }
                                            ctx.getSource().sendSuccess(() -> Component
                                                    .translatable("cmd.diseases.info_title",
                                                            Component.translatable(d.titleKey()), d.id)
                                                    .withStyle(ChatFormatting.YELLOW), false);
                                            ctx.getSource().sendSuccess(() -> Component
                                                    .translatable(d.descriptionKey()).withStyle(ChatFormatting.GRAY), false);
                                            ctx.getSource().sendSuccess(() -> Component
                                                    .translatable("cmd.diseases.info_details",
                                                            Component.translatable(d.detailKey()))
                                                    .withStyle(ChatFormatting.WHITE), false);
                                            return 1;
                                        })))
                        // /disease give <название | all> [игрок] - выдать болезнь или все сразу (оператор)
                        .then(Commands.literal("give").requires(DiseaseManager::isAdmin)
                                .then(Commands.argument("args", StringArgumentType.greedyString())
                                        .suggests((ctx, builder) -> suggestDiseaseOrPlayer(ctx, builder, true))
                                        .executes(ctx -> {
                                            ParsedTarget parsed = parseTargetAndQuery(
                                                    ctx, StringArgumentType.getString(ctx, "args"), true);
                                            if (parsed == null) {
                                                return 0;
                                            }
                                            ServerPlayer target = parsed.target();
                                            String query = parsed.query();
                                            boolean self = isSelf(ctx.getSource(), target);
                                            if (isAllQuery(query)) {
                                                int given = grantAll(target);
                                                ctx.getSource().sendSuccess(() -> self
                                                        ? Component.translatable("cmd.diseases.give_all_self", String.valueOf(given))
                                                        : Component.translatable("cmd.diseases.give_all_other", target.getScoreboardName(), String.valueOf(given)), false);
                                                return 1;
                                            }
                                            Disease d = findDisease(query);
                                            if (d == null) {
                                                ctx.getSource().sendFailure(
                                                        Component.translatable("cmd.diseases.unknown_disease"));
                                                return 0;
                                            }
                                            PlayerState st = state(target);
                                            if (!isCompatible(st, d)) {
                                                Component reason = Component.translatable(incompatibleReasonKey(st, d));
                                                ctx.getSource().sendFailure(self
                                                        ? Component.translatable("cmd.diseases.incompat_self", reason)
                                                        : Component.translatable("cmd.diseases.incompat_other", target.getScoreboardName(), reason));
                                                return 0;
                                            }
                                            if (!grant(target, d)) {
                                                ctx.getSource().sendFailure(self
                                                        ? Component.translatable("cmd.diseases.already_self")
                                                        : Component.translatable("cmd.diseases.already_other", target.getScoreboardName()));
                                                return 0;
                                            }
                                            if (!self) {
                                                ctx.getSource().sendSuccess(() -> Component.translatable(
                                                        "cmd.diseases.give_other", target.getScoreboardName(), Component.translatable(d.titleKey())), false);
                                            }
                                            return 1;
                                        })))
                        // /disease take <название> [игрок] - снять одну болезнь (оператор)
                        .then(Commands.literal("take").requires(DiseaseManager::isAdmin)
                                .then(Commands.argument("args", StringArgumentType.greedyString())
                                        .suggests((ctx, builder) -> suggestDiseaseOrPlayer(ctx, builder, false))
                                        .executes(ctx -> {
                                            ParsedTarget parsed = parseTargetAndQuery(
                                                    ctx, StringArgumentType.getString(ctx, "args"), false);
                                            if (parsed == null) {
                                                return 0;
                                            }
                                            ServerPlayer target = parsed.target();
                                            boolean self = isSelf(ctx.getSource(), target);
                                            Disease d = findDisease(parsed.query());
                                            if (d == null) {
                                                ctx.getSource().sendFailure(
                                                        Component.translatable("cmd.diseases.unknown_disease"));
                                                return 0;
                                            }
                                            PlayerState st = state(target);
                                            if (!st.diseases.remove(d)) {
                                                ctx.getSource().sendFailure(self
                                                        ? Component.translatable("cmd.diseases.not_having_self")
                                                        : Component.translatable("cmd.diseases.not_having_other", target.getScoreboardName()));
                                                return 0;
                                            }
                                            afterDiseaseRemoved(target, st, d);
                                            if (self) {
                                                ctx.getSource().sendSuccess(
                                                        () -> Component.translatable("cmd.diseases.take_self", Component.translatable(d.titleKey())), false);
                                            } else {
                                                target.sendSystemMessage(Component.translatable("cmd.diseases.take_target", Component.translatable(d.titleKey()))
                                                        .withStyle(ChatFormatting.GREEN));
                                                ctx.getSource().sendSuccess(() -> Component.translatable(
                                                        "cmd.diseases.take_other", target.getScoreboardName(), Component.translatable(d.titleKey())), false);
                                            }
                                            return 1;
                                        })))
                        // /disease clear [игрок] - снять все болезни (оператор)
                        .then(Commands.literal("clear").requires(DiseaseManager::isAdmin)
                                .executes(ctx -> executeClear(ctx.getSource(), ctx.getSource().getPlayerOrException()))
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(ctx -> executeClear(ctx.getSource(), EntityArgument.getPlayer(ctx, "player")))))
                        // /disease random [игрок] - выдать случайную болезнь (оператор)
                        .then(Commands.literal("random").requires(DiseaseManager::isAdmin)
                                .executes(ctx -> executeRandom(ctx.getSource(), ctx.getSource().getPlayerOrException()))
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(ctx -> executeRandom(ctx.getSource(), EntityArgument.getPlayer(ctx, "player")))))
                        // /disease sugar <значение> [игрок] - задать уровень сахара при диабете (оператор)
                        .then(Commands.literal("sugar").requires(DiseaseManager::isAdmin)
                                .then(Commands.argument("value", IntegerArgumentType.integer(MIN_SUGAR, MAX_SUGAR))
                                        .executes(ctx -> executeSetSugar(
                                                ctx.getSource(),
                                                ctx.getSource().getPlayerOrException(),
                                                IntegerArgumentType.getInteger(ctx, "value")))
                                        .then(Commands.argument("player", EntityArgument.player())
                                                .executes(ctx -> executeSetSugar(
                                                        ctx.getSource(),
                                                        EntityArgument.getPlayer(ctx, "player"),
                                                        IntegerArgumentType.getInteger(ctx, "value"))))))));
    }

    // ===== Сохранение в файл мира (world/diseases.json) =====
    private static Path file(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("diseases.json");
    }

    private static boolean hasActiveMedicineTimers(PlayerState st) {
        return st.bandageTicks > 0 || st.sedativeTicks > 0 || st.allergyGuardTicks > 0
                || st.inhalerTicks > 0 || st.splintTicks > 0 || st.elixirTicks > 0
                || st.memoryTicks > 0 || st.feverCoolTicks > 0 || st.remissionTicks > 0;
    }

    static JsonObject encodeMedicineTimers(PlayerState st) {
        JsonObject obj = new JsonObject();
        if (st.bandageTicks > 0) obj.addProperty("bandage", st.bandageTicks);
        if (st.sedativeTicks > 0) obj.addProperty("sedative", st.sedativeTicks);
        if (st.allergyGuardTicks > 0) obj.addProperty("allergyGuard", st.allergyGuardTicks);
        if (st.inhalerTicks > 0) obj.addProperty("inhaler", st.inhalerTicks);
        if (st.splintTicks > 0) obj.addProperty("splint", st.splintTicks);
        if (st.elixirTicks > 0) obj.addProperty("elixir", st.elixirTicks);
        if (st.memoryTicks > 0) obj.addProperty("memory", st.memoryTicks);
        if (st.feverCoolTicks > 0) obj.addProperty("feverCool", st.feverCoolTicks);
        if (st.remissionTicks > 0) obj.addProperty("remission", st.remissionTicks);
        return obj;
    }

    static boolean decodeMedicineTimers(PlayerState st, JsonObject obj) {
        if (obj == null) return false;
        boolean partial = false;
        try { if (obj.has("bandage")) st.bandageTicks = Math.max(0, obj.get("bandage").getAsInt()); } catch (Exception ex) { partial = true; }
        try { if (obj.has("sedative")) st.sedativeTicks = Math.max(0, obj.get("sedative").getAsInt()); } catch (Exception ex) { partial = true; }
        try { if (obj.has("allergyGuard")) st.allergyGuardTicks = Math.max(0, obj.get("allergyGuard").getAsInt()); } catch (Exception ex) { partial = true; }
        try { if (obj.has("inhaler")) st.inhalerTicks = Math.max(0, obj.get("inhaler").getAsInt()); } catch (Exception ex) { partial = true; }
        try { if (obj.has("splint")) st.splintTicks = Math.max(0, obj.get("splint").getAsInt()); } catch (Exception ex) { partial = true; }
        try { if (obj.has("elixir")) st.elixirTicks = Math.max(0, obj.get("elixir").getAsInt()); } catch (Exception ex) { partial = true; }
        try { if (obj.has("memory")) st.memoryTicks = Math.max(0, obj.get("memory").getAsInt()); } catch (Exception ex) { partial = true; }
        try { if (obj.has("feverCool")) st.feverCoolTicks = Math.max(0, obj.get("feverCool").getAsInt()); } catch (Exception ex) { partial = true; }
        try { if (obj.has("remission")) st.remissionTicks = Math.max(0, obj.get("remission").getAsInt()); } catch (Exception ex) { partial = true; }
        return partial;
    }

    enum LoadStatus {
        MISSING, OK, PARTIAL_CORRUPT, FAILED
    }

    private static Path backupCorruptFile(Path file) {
        long stamp = System.currentTimeMillis();
        Path backup = file.resolveSibling(file.getFileName().toString() + ".corrupt-" + stamp);
        int idx = 1;
        while (Files.exists(backup)) {
            backup = file.resolveSibling(file.getFileName().toString() + ".corrupt-" + stamp + "-" + idx++);
        }
        try {
            Files.copy(file, backup);
            Diseases.LOGGER.warn("Резервная копия повреждённого файла сохранена: {}", backup.getFileName());
            return backup;
        } catch (Exception ex) {
            Diseases.LOGGER.error("Не удалось создать резервную копию {}", file.getFileName(), ex);
            return null;
        }
    }

    static LoadStatus loadFromFile(Path file) {
        lastBroadcastArmless = null;
        lastBroadcastStutter = null;
        if (!Files.exists(file)) {
            STATES.clear();
            sinceReset = 0;
            tickCounter = 0;
            globalTimer = roll(MIN_INTERVAL, MAX_INTERVAL);
            saveBlocked = false;
            return LoadStatus.MISSING;
        }
        Map<UUID, PlayerState> loadedStates = new HashMap<>();
        int loadedSinceReset = 0;
        int loadedGlobalTimer = roll(MIN_INTERVAL, MAX_INTERVAL);
        boolean partialCorruption = false;
        try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            JsonElement parsed = JsonParser.parseReader(r);
            if (!parsed.isJsonObject()) {
                throw new IllegalStateException("Root element is not a JSON object");
            }
            JsonObject root = parsed.getAsJsonObject();
            if (root.has("sinceReset")) {
                loadedSinceReset = Math.min(RESET_TICKS, Math.max(0, root.get("sinceReset").getAsInt()));
            }
            if (root.has("nextIn")) {
                loadedGlobalTimer = Math.max(20, root.get("nextIn").getAsInt());
            }
            if (root.has("players") && !root.get("players").isJsonObject()) {
                throw new IllegalStateException("'players' is not a JSON object");
            }
            if (root.has("diabetesSugar") && !root.get("diabetesSugar").isJsonObject()) {
                throw new IllegalStateException("'diabetesSugar' is not a JSON object");
            }
            if (root.has("medicineTimers") && !root.get("medicineTimers").isJsonObject()) {
                throw new IllegalStateException("'medicineTimers' is not a JSON object");
            }
            JsonObject players = root.has("players") ? root.getAsJsonObject("players") : new JsonObject();
            JsonObject sugars = root.has("diabetesSugar") ? root.getAsJsonObject("diabetesSugar") : new JsonObject();
            JsonObject timers = root.has("medicineTimers") ? root.getAsJsonObject("medicineTimers") : new JsonObject();
            for (Map.Entry<String, JsonElement> e : players.entrySet()) {
                try {
                    UUID uuid = UUID.fromString(e.getKey());
                    PlayerState st = new PlayerState();
                    for (JsonElement el : e.getValue().getAsJsonArray()) {
                        Disease d = Disease.byId(el.getAsString());
                        if (d != null) {
                            if (isCompatible(st, d)) {
                                st.diseases.add(d);
                            } else {
                                partialCorruption = true;
                                Diseases.LOGGER.warn("Несовместимая болезнь пропущена в diseases.json: {} ({})", d.id, e.getKey());
                            }
                        }
                    }
                    if (sugars.has(e.getKey())) {
                        try {
                            st.bloodSugar = clampSugar(sugars.get(e.getKey()).getAsInt());
                        } catch (Exception ex) {
                            partialCorruption = true;
                            Diseases.LOGGER.warn("Битый сахар в diseases.json, сброшен к норме: {}", e.getKey());
                        }
                    }
                    if (timers.has(e.getKey())) {
                        if (timers.get(e.getKey()).isJsonObject()) {
                            if (decodeMedicineTimers(st, timers.getAsJsonObject(e.getKey()))) {
                                partialCorruption = true;
                                Diseases.LOGGER.warn("Битый таймер лекарства в diseases.json: {}", e.getKey());
                            }
                        } else {
                            partialCorruption = true;
                            Diseases.LOGGER.warn("Некорректный блок medicineTimers в diseases.json: {}", e.getKey());
                        }
                    }
                    loadedStates.put(uuid, st);
                } catch (Exception ex) {
                    partialCorruption = true;
                    Diseases.LOGGER.warn("Битая запись в diseases.json, пропущена: {}", e.getKey());
                }
            }
        } catch (Exception ex) {
            backupCorruptFile(file);
            STATES.clear();
            sinceReset = 0;
            tickCounter = 0;
            globalTimer = roll(MIN_INTERVAL, MAX_INTERVAL);
            saveBlocked = true;
            Diseases.LOGGER.error("Не удалось загрузить diseases.json — автосохранение отключено, чтобы не перезаписать файл", ex);
            return LoadStatus.FAILED;
        }
        if (partialCorruption) {
            backupCorruptFile(file);
        }
        STATES.clear();
        STATES.putAll(loadedStates);
        sinceReset = loadedSinceReset;
        tickCounter = 0;
        globalTimer = loadedGlobalTimer;
        saveBlocked = false;
        return partialCorruption ? LoadStatus.PARTIAL_CORRUPT : LoadStatus.OK;
    }

    private static void load(MinecraftServer server) {
        loadFromFile(file(server));
    }

    static boolean saveToFile(Path file) {
        if (saveBlocked) {
            Diseases.LOGGER.warn("Сохранение diseases.json пропущено: предыдущая загрузка завершилась ошибкой");
            return false;
        }
        STATES.values().removeIf(st -> st.diseases.isEmpty() && !hasActiveMedicineTimers(st));
        try {
            JsonObject root = new JsonObject();
            root.addProperty("sinceReset", sinceReset);
            root.addProperty("nextIn", globalTimer);
            JsonObject players = new JsonObject();
            JsonObject sugars = new JsonObject();
            JsonObject timers = new JsonObject();
            for (Map.Entry<UUID, PlayerState> e : STATES.entrySet()) {
                JsonArray arr = new JsonArray();
                for (Disease d : e.getValue().diseases) {
                    arr.add(d.id);
                }
                String uuidStr = e.getKey().toString();
                players.add(uuidStr, arr);
                if (e.getValue().has(Disease.DIABETES)) {
                    sugars.addProperty(uuidStr, e.getValue().bloodSugar);
                }
                JsonObject playerTimers = encodeMedicineTimers(e.getValue());
                if (!playerTimers.isEmpty()) {
                    timers.add(uuidStr, playerTimers);
                }
            }
            root.add("players", players);
            if (!sugars.isEmpty()) {
                root.add("diabetesSugar", sugars);
            }
            if (!timers.isEmpty()) {
                root.add("medicineTimers", timers);
            }
            Path parent = file.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Path tmp = file.resolveSibling(file.getFileName().toString() + ".tmp");
            Files.writeString(tmp, new Gson().toJson(root), StandardCharsets.UTF_8);
            try {
                try {
                    Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                } catch (AtomicMoveNotSupportedException ex) {
                    Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
                }
            } catch (Exception ex) {
                Files.deleteIfExists(tmp);
                throw ex;
            }
            return true;
        } catch (Exception ex) {
            Diseases.LOGGER.error("Не удалось сохранить diseases.json", ex);
            return false;
        }
    }

    private static void save(MinecraftServer server) {
        saveToFile(file(server));
    }
}
