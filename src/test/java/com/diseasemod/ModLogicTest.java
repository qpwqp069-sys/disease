package com.diseasemod;

import com.diseasemod.client.AlexiaScrambler;
import com.diseasemod.client.AmnesiaTracker;
import com.diseasemod.client.StutterTracker;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.diseasemod.client.mixin.ChatComponentMixin;
import com.diseasemod.client.mixin.ChatListenerMixin;
import com.diseasemod.mixin.EnchantedAppleCureMixin;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import com.diseasemod.client.DiseasesClient;
import org.junit.jupiter.api.io.TempDir;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.junit.jupiter.api.Test;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import static org.junit.jupiter.api.Assertions.*;

public class ModLogicTest {

    @Test
    public void testStutterTrackerBasic() {
        assertEquals("", StutterTracker.stutter(null), "Null text stutter");
        assertEquals("", StutterTracker.stutter(""), "Empty text stutter");
        assertEquals("a", StutterTracker.stutter("a"), "Single char stutter");
        assertEquals("123", StutterTracker.stutter("123"), "Numbers stutter");
        assertEquals("!@#$", StutterTracker.stutter("!@#$"), "Punctuation stutter");

        String whitespaceInput = "Hello   world  ";
        String stutteredWhitespace = StutterTracker.stutter(whitespaceInput);
        assertTrue(stutteredWhitespace.endsWith("  "), "Trailing whitespace must be preserved: '" + stutteredWhitespace + "'");

        String original = "This is a comprehensive test sentence with several words that should be affected by stuttering logic";
        boolean sawStutter = false;
        for (int i = 0; i < 20; i++) {
            String res = StutterTracker.stutter(original);
            assertTrue(res.length() >= original.length(), "Stuttered text length must be >= original length");
            if (res.contains("-")) {
                sawStutter = true;
            }
        }
        assertTrue(sawStutter, "Stutter should produce hyphenated prefixes over 20 iterations");

        UUID u1 = UUID.randomUUID();
        UUID u2 = UUID.randomUUID();

        assertFalse(StutterTracker.isStuttering(null), "Null UUID is not stuttering");
        assertFalse(StutterTracker.isStuttering(u1), "Unregistered UUID is not stuttering");

        StutterTracker.ids = Set.of(u1);
        assertTrue(StutterTracker.isStuttering(u1), "Registered UUID is stuttering");
        assertFalse(StutterTracker.isStuttering(u2), "Unregistered UUID is not stuttering");

        StutterTracker.ids = Set.of();
    }

    @Test
    public void testDiseaseManagerStutterParity() {
        assertEquals("", DiseaseManager.stutter(null), "Null text in DiseaseManager.stutter");
        assertEquals("", DiseaseManager.stutter(""), "Empty text in DiseaseManager.stutter");
        assertEquals("123", DiseaseManager.stutter("123"));

        String input = "testing trailing spaces   ";
        String out = DiseaseManager.stutter(input);
        assertTrue(out.endsWith("   "), "DiseaseManager.stutter must preserve trailing whitespace");
    }

    @Test
    public void testStutterTrackerComponentProcessing() {
        UUID u1 = UUID.randomUUID();
        UUID u2 = UUID.randomUUID();

        Component normalMsg = Component.literal("<Player> Hello world");

        StutterTracker.ids = Set.of();
        StutterTracker.currentSender = u1;
        Component out = StutterTracker.processComponent(normalMsg);
        assertEquals(normalMsg.getString(), out.getString(), "Empty ids tracker returns same string");

        StutterTracker.ids = Set.of(u1);
        StutterTracker.currentSender = u1;
        Component stuttered = StutterTracker.processComponent(normalMsg);
        assertTrue(stuttered.getString().startsWith("<Player> "), "Prefix <Player> must be preserved: " + stuttered.getString());

        Component colonMsg = Component.literal("Player: Hello world");
        Component stutteredColon = StutterTracker.processComponent(colonMsg);
        assertTrue(stutteredColon.getString().startsWith("Player: "), "Prefix Player: must be preserved: " + stutteredColon.getString());

        StutterTracker.currentSender = u2;
        Component untouched = StutterTracker.processComponent(normalMsg);
        assertEquals(normalMsg.getString(), untouched.getString(), "Non-stuttering player message should not be modified");

        StutterTracker.ids = Set.of();
        StutterTracker.currentSender = null;
    }

    @Test
    public void testStutterTrackerTranslatableContentsPreservation() {
        UUID u1 = UUID.randomUUID();
        StutterTracker.ids = Set.of(u1);
        StutterTracker.currentSender = u1;

        Style senderStyle = Style.EMPTY
                .withColor(ChatFormatting.GOLD)
                .withClickEvent(new ClickEvent.SuggestCommand("/tell Player "))
                .withHoverEvent(new HoverEvent.ShowText(Component.literal("Click to whisper")));

        Component senderComp = Component.literal("Player").withStyle(senderStyle);
        Component bodyComp = Component.literal("This is a long test message designed to verify that chat body stutters properly");

        MutableComponent chatMessage = Component.translatable("chat.type.text", senderComp, bodyComp);

        Component result = StutterTracker.processComponent(chatMessage);
        assertNotNull(result);
        assertTrue(result.getContents() instanceof TranslatableContents, "Processed component must retain TranslatableContents");

        TranslatableContents resultTc = (TranslatableContents) result.getContents();
        assertEquals("chat.type.text", resultTc.getKey());
        assertEquals(2, resultTc.getArgs().length);

        // Sender component in arg 0 must have intact style, click event, and hover event!
        Object arg0 = resultTc.getArgs()[0];
        assertTrue(arg0 instanceof Component, "Arg 0 must be Component");
        Component resSender = (Component) arg0;
        assertEquals("Player", resSender.getString());
        assertEquals(TextColor.fromLegacyFormat(ChatFormatting.GOLD), resSender.getStyle().getColor());
        assertNotNull(resSender.getStyle().getClickEvent(), "ClickEvent must be preserved on sender");
        assertTrue(resSender.getStyle().getClickEvent() instanceof ClickEvent.SuggestCommand);
        assertEquals("/tell Player ", ((ClickEvent.SuggestCommand) resSender.getStyle().getClickEvent()).command());
        assertNotNull(resSender.getStyle().getHoverEvent(), "HoverEvent must be preserved on sender");

        // Arg 1 must be stuttered body
        Object arg1 = resultTc.getArgs()[1];
        assertTrue(arg1 instanceof Component, "Arg 1 must be Component");
        Component resBody = (Component) arg1;
        assertTrue(resBody.getString().length() >= bodyComp.getString().length(), "Body must be stuttered");

        StutterTracker.ids = Set.of();
        StutterTracker.currentSender = null;
    }

    @Test
    public void testStutterPreservesNestedBodyLinksAndIgnoresDeathMessages() {
        UUID u1 = UUID.randomUUID();
        StutterTracker.ids = Set.of(u1);
        StutterTracker.currentSender = u1;

        Component senderComp = Component.literal("Player");
        Style linkStyle = Style.EMPTY
                .withColor(ChatFormatting.AQUA)
                .withClickEvent(new ClickEvent.OpenUrl(java.net.URI.create("https://example.com")));
        MutableComponent bodyWithLink = Component.literal("Check this link: ")
                .append(Component.literal("open site").withStyle(linkStyle));

        Component chatResult = StutterTracker.processComponent(
                Component.translatable("chat.type.text", senderComp, bodyWithLink));
        assertTrue(chatResult.getContents() instanceof TranslatableContents);
        Component resultBody = (Component) ((TranslatableContents) chatResult.getContents()).getArgs()[1];
        assertEquals(1, resultBody.getSiblings().size(), "Nested body sibling must be preserved");
        Component resultLink = resultBody.getSiblings().get(0);
        assertTrue(resultLink.getStyle().getClickEvent() instanceof ClickEvent.OpenUrl,
                "OpenUrl ClickEvent inside chat body must be preserved");
        assertEquals("https://example.com",
                ((ClickEvent.OpenUrl) resultLink.getStyle().getClickEvent()).uri().toString());
        assertEquals(TextColor.fromLegacyFormat(ChatFormatting.AQUA), resultLink.getStyle().getColor());

        // Emote (/me) and Team chat must stutter
        Component emoteResult = StutterTracker.processComponent(
                Component.translatable("chat.type.emote", senderComp, Component.literal("waves loudly at everyone")));
        assertTrue(emoteResult.getContents() instanceof TranslatableContents);

        // Death message must NEVER be stuttered even if sender is stuttering
        Component deathMsg = Component.translatable("death.attack.player", senderComp, Component.literal("ZombieKiller"));
        Component deathResult = StutterTracker.processComponent(deathMsg);
        assertSame(deathMsg, deathResult, "Death messages must never be modified by stutter");

        StutterTracker.ids = Set.of();
        StutterTracker.currentSender = null;
    }

    @Test
    public void testStutterSyncPayload() {
        UUID u1 = UUID.randomUUID();
        UUID u2 = UUID.randomUUID();
        List<UUID> list = List.of(u1, u2);
        StutterSyncPayload payload = new StutterSyncPayload(list);

        assertEquals(list, payload.ids(), "Payload ids must match");
        assertEquals(StutterSyncPayload.ID, payload.type(), "Payload type must match ID");
        assertEquals("diseases", StutterSyncPayload.PAYLOAD_ID.getNamespace(), "Namespace");
        assertEquals("stutter", StutterSyncPayload.PAYLOAD_ID.getPath(), "Path");
        assertNotNull(StutterSyncPayload.CODEC, "Codec must not be null");

        // Null safe constructor test
        StutterSyncPayload nullPayload = new StutterSyncPayload(null);
        assertNotNull(nullPayload.ids(), "Null ids should normalize to empty list");
        assertTrue(nullPayload.ids().isEmpty(), "Empty list for null ids");
    }

    @Test
    public void testPlayerStateFields() throws Exception {
        Class<?>[] declaredClasses = DiseaseManager.class.getDeclaredClasses();
        Class<?> playerStateClass = null;
        for (Class<?> c : declaredClasses) {
            if (c.getSimpleName().equals("PlayerState")) {
                playerStateClass = c;
                break;
            }
        }
        assertNotNull(playerStateClass, "PlayerState class must exist");

        boolean oldExposureFound = false;
        try {
            playerStateClass.getDeclaredField("exposure");
            oldExposureFound = true;
        } catch (NoSuchFieldException e) {
            // expected
        }
        assertFalse(oldExposureFound, "Old 'exposure' field must not exist in PlayerState");

        String[] requiredFields = {
                "exposureWater", "exposureTight", "exposureHeight", "exposureFlowers", "exposureSun"
        };
        for (String fName : requiredFields) {
            Field f = playerStateClass.getDeclaredField(fName);
            assertEquals(int.class, f.getType(), "Field " + fName + " must be int");
        }

        boolean oldCureCooldown = false;
        try {
            playerStateClass.getDeclaredField("cureCooldown");
            oldCureCooldown = true;
        } catch (NoSuchFieldException e) {
            // expected
        }
        assertFalse(oldCureCooldown, "Old 'cureCooldown' field should be removed");
    }

    @Test
    public void testStatesCleanup() throws Exception {
        Field statesField = DiseaseManager.class.getDeclaredField("STATES");
        statesField.setAccessible(true);
        @SuppressWarnings("unchecked")
        java.util.Map<UUID, Object> states = (java.util.Map<UUID, Object>) statesField.get(null);

        Class<?>[] declaredClasses = DiseaseManager.class.getDeclaredClasses();
        Class<?> playerStateClass = null;
        for (Class<?> c : declaredClasses) {
            if (c.getSimpleName().equals("PlayerState")) {
                playerStateClass = c;
                break;
            }
        }
        var ctor = playerStateClass.getDeclaredConstructor();
        ctor.setAccessible(true);

        Object stateEmpty = ctor.newInstance();
        Object stateWithDisease = ctor.newInstance();

        Field diseasesField = playerStateClass.getDeclaredField("diseases");
        diseasesField.setAccessible(true);
        @SuppressWarnings("unchecked")
        java.util.Set<Disease> diseasesSet = (java.util.Set<Disease>) diseasesField.get(stateWithDisease);
        diseasesSet.add(Disease.MUTENESS);

        UUID emptyId = UUID.randomUUID();
        UUID nonEmptyId = UUID.randomUUID();

        states.put(emptyId, stateEmpty);
        states.put(nonEmptyId, stateWithDisease);

        assertTrue(states.containsKey(emptyId), "Before cleanup: contains empty");
        assertTrue(states.containsKey(nonEmptyId), "Before cleanup: contains non-empty");

        // Execute cleanup line:
        states.values().removeIf(st -> {
            try {
                java.util.Set<?> d = (java.util.Set<?>) diseasesField.get(st);
                return d.isEmpty();
            } catch (Exception e) {
                return false;
            }
        });

        assertFalse(states.containsKey(emptyId), "After cleanup: empty state must be removed");
        assertTrue(states.containsKey(nonEmptyId), "After cleanup: non-empty state must be preserved");

        states.remove(nonEmptyId);
    }

    @Test
    public void testCureOneDiseaseMethodSignature() throws Exception {
        Method m = DiseaseManager.class.getMethod("cureOneDisease", net.minecraft.server.level.ServerPlayer.class);
        assertTrue(Modifier.isPublic(m.getModifiers()), "cureOneDisease must be public");
        assertTrue(Modifier.isStatic(m.getModifiers()), "cureOneDisease must be static");
        assertEquals(void.class, m.getReturnType(), "cureOneDisease returns void");

        boolean checkCureExists = false;
        for (Method method : DiseaseManager.class.getDeclaredMethods()) {
            if (method.getName().equals("checkCure")) {
                checkCureExists = true;
                break;
            }
        }
        assertFalse(checkCureExists, "checkCure must be removed from DiseaseManager");
    }

    @Test
    public void testEnchantedAppleCureMixinSafety() throws Exception {
        Class<?> mixinClass = EnchantedAppleCureMixin.class;

        // Verify there is no state field like diseases$wasEnchantedApple on LivingEntity
        for (Field f : mixinClass.getDeclaredFields()) {
            assertFalse(f.getName().contains("wasEnchantedApple"),
                    "Mixin should not use stateful wasEnchantedApple field to avoid early-return leaks");
        }

        // Verify method diseases$cureOnApple exists and targets finishUsingItem
        Method cureMethod = null;
        for (Method m : mixinClass.getDeclaredMethods()) {
            if (m.getName().equals("diseases$cureOnApple")) {
                cureMethod = m;
                break;
            }
        }
        assertNotNull(cureMethod, "diseases$cureOnApple method must exist");
        Inject injectAnn = cureMethod.getAnnotation(Inject.class);
        assertNotNull(injectAnn, "@Inject annotation must be present");
        assertEquals("completeUsingItem", injectAnn.method()[0]);
        At atAnn = injectAnn.at()[0];
        assertEquals("INVOKE", atAnn.value());
        assertTrue(atAnn.target().contains("finishUsingItem"), "Must target finishUsingItem invocation");
    }

    @Test
    public void testMixinsStructure() throws Exception {
        assertNotNull(Class.forName("com.diseasemod.mixin.EnchantedAppleCureMixin"),
                "EnchantedAppleCureMixin class must be loadable");

        assertNotNull(Class.forName("com.diseasemod.client.mixin.ChatComponentMixin"),
                "ChatComponentMixin class must be loadable");
        assertNotNull(StutterTracker.stutter("test text"));

        assertNotNull(Class.forName("com.diseasemod.client.mixin.ChatListenerMixin"),
                "ChatListenerMixin class must be loadable");

        // Verify mixin JSON files
        String mainMixins = new String(ModLogicTest.class.getResourceAsStream("/diseases.mixins.json").readAllBytes());
        assertTrue(mainMixins.contains("EnchantedAppleCureMixin"), "diseases.mixins.json must contain EnchantedAppleCureMixin");
        assertTrue(mainMixins.contains("CakeSugarMixin"), "diseases.mixins.json must contain CakeSugarMixin");
        assertNotNull(Class.forName("com.diseasemod.mixin.CakeSugarMixin"), "CakeSugarMixin must be loadable");

        String clientMixins = new String(ModLogicTest.class.getResourceAsStream("/diseases.client.mixins.json").readAllBytes());
        assertTrue(clientMixins.contains("ChatComponentMixin"), "diseases.client.mixins.json must contain ChatComponentMixin");
        assertTrue(clientMixins.contains("ChatListenerMixin"), "diseases.client.mixins.json must contain ChatListenerMixin");
        String[] amnesiaMixins = {
                "DebugScreenOverlayMixin",
                "CompassAngleStateMixin",
                "MapRendererMixin",
                "ClientWaypointManagerMixin"
        };
        for (String m : amnesiaMixins) {
            assertTrue(clientMixins.contains(m), "diseases.client.mixins.json must contain " + m);
            Class<?> cls = Class.forName("com.diseasemod.client.mixin." + m);
            for (Method method : cls.getDeclaredMethods()) {
                int mod = method.getModifiers();
                if (Modifier.isStatic(mod) && !Modifier.isPrivate(mod)) {
                    fail("Mixin " + m + " has non-private static method: " + method.getName());
                }
            }
        }
    }

    @Test
    public void testAmnesiaDiseaseAndF3Masking() {
        assertEquals(39, Disease.values().length);
        assertEquals(Disease.AMNESIA, Disease.byId("amnesia"));
        assertFalse(AmnesiaTracker.isActive(), "AmnesiaTracker must default inactive without Minecraft client");

        List<String> input = List.of(
                "Minecraft 1.21.11",
                "XYZ: 123.456 / 64.00000 / -789.123",
                "Block: 123 64 -789",
                "Chunk: 7 4 -50 [7 14 in r.0.-2.mca]",
                "Section-relative: 11 00 13",
                "Facing: north (Towards negative Z) (179.4 / 12.3)",
                "Biome: minecraft:plains",
                "\u00A7nTargeted Block: 123, 63, -788",
                "\u00A7nTargeted Fluid: 120, 62, -790",
                "CH S: 64 M: 64"
        );
        List<String> masked = AmnesiaTracker.filterDebugLines(input);
        assertEquals("Minecraft 1.21.11", masked.get(0));
        assertEquals("XYZ: ??? / ??? / ???", masked.get(1));
        assertEquals("Block: ??? ??? ???", masked.get(2));
        assertEquals("Chunk: ??? ??? ???", masked.get(3));
        assertEquals("Section-relative: ??? ??? ???", masked.get(4));
        assertEquals("Facing: ??? (??? / ???)", masked.get(5));
        assertEquals("Biome: minecraft:plains", masked.get(6));
        assertEquals("\u00A7nTargeted Block: ???, ???, ???", masked.get(7));
        assertEquals("\u00A7nTargeted Fluid: ???, ???, ???", masked.get(8));
        assertEquals("CH: ???", masked.get(9));
    }

    @Test
    public void testDiabetesSugarLogicAndPayload() throws Exception {
        assertEquals(0, DiseaseManager.clampSugar(-25));
        assertEquals(100, DiseaseManager.clampSugar(100));
        assertEquals(250, DiseaseManager.clampSugar(400));

        assertEquals("Hypoglycemia!", DiseaseManager.sugarStatusLabel(40));
        assertEquals("Low", DiseaseManager.sugarStatusLabel(62));
        assertEquals("Normal", DiseaseManager.sugarStatusLabel(100));
        assertEquals("High", DiseaseManager.sugarStatusLabel(160));
        assertEquals("Hyperglycemia!", DiseaseManager.sugarStatusLabel(190));

        assertEquals("status.diseases.sugar.hypo", DiseaseManager.sugarStatusKey(40));
        assertEquals("status.diseases.sugar.low", DiseaseManager.sugarStatusKey(62));
        assertEquals("status.diseases.sugar.normal", DiseaseManager.sugarStatusKey(100));
        assertEquals("status.diseases.sugar.high", DiseaseManager.sugarStatusKey(160));
        assertEquals("status.diseases.sugar.hyper", DiseaseManager.sugarStatusKey(190));

        Field critDmgField = DiseaseManager.class.getDeclaredField("DIABETES_CRIT_DAMAGE");
        critDmgField.setAccessible(true);
        assertEquals(2.0f, critDmgField.getFloat(null), 0.001f);

        DiseaseSyncPayload payload = new DiseaseSyncPayload(
                List.of("diabetes", "amnesia"), 1200, 90000, false,
                135, 1, 3000, 1800, 5000, 4000, 3600, 2400, 1200, 600);
        assertEquals(135, payload.bloodSugar());
        assertEquals(1, payload.sugarTrend());
        assertEquals(3000, payload.bandageTicks());
        assertEquals(1800, payload.sedativeTicks());
        assertEquals(5000, payload.allergyGuardTicks());
        assertEquals(4000, payload.inhalerTicks());
        assertEquals(3600, payload.splintTicks());
        assertEquals(2400, payload.elixirTicks());
        assertEquals(1200, payload.memoryTicks());
        assertEquals(600, payload.feverCoolTicks());
        assertNotNull(DiseaseSyncPayload.CODEC);
    }

    @Test
    public void testMedicineAssetsAndResourcesPresent() throws Exception {
        String[] itemNames = {
                "glucometer", "empty_syringe", "insulin_syringe", "glucose_tablet", "bandage", "sedative",
                "nasal_drops", "inhaler", "splint", "herbal_elixir", "memory_tablet"
        };
        for (String name : itemNames) {
            assertNotNull(ModLogicTest.class.getResourceAsStream("/assets/diseases/items/" + name + ".json"),
                    "Missing client item def: " + name);
            assertNotNull(ModLogicTest.class.getResourceAsStream("/assets/diseases/models/item/" + name + ".json"),
                    "Missing item model: " + name);
            assertNotNull(ModLogicTest.class.getResourceAsStream("/assets/diseases/textures/item/" + name + ".png"),
                    "Missing item texture: " + name);
        }
        String[] sounds = {
                "glucometer_beep.ogg", "syringe_inject.ogg", "bandage_wrap1.ogg", "bandage_wrap2.ogg", "medicine_use.ogg",
                "nasal_spray.ogg", "inhaler_puff.ogg", "splint_apply1.ogg", "splint_apply2.ogg",
                "bone_crack1.ogg", "bone_crack2.ogg"
        };
        for (String s : sounds) {
            assertNotNull(ModLogicTest.class.getResourceAsStream("/assets/diseases/sounds/" + s),
                    "Missing OGG sound: " + s);
        }
        String soundsJson = new String(ModLogicTest.class.getResourceAsStream("/assets/diseases/sounds.json").readAllBytes(), StandardCharsets.UTF_8);
        assertTrue(soundsJson.contains("\"bone_crack\""), "sounds.json must declare bone_crack");
        String[] recipes = {
                "glucometer", "empty_syringe", "insulin_syringe_brown", "insulin_syringe_red",
                "glucose_tablet", "bandage", "sedative",
                "nasal_drops", "inhaler", "splint", "herbal_elixir", "memory_tablet"
        };
        for (String r : recipes) {
            assertNotNull(ModLogicTest.class.getResourceAsStream("/data/diseases/recipe/" + r + ".json"),
                    "Missing recipe: " + r);
        }
        assertNotNull(ModLogicTest.class.getResourceAsStream("/data/diseases/damage_type/diabetes_low.json"));
        assertNotNull(ModLogicTest.class.getResourceAsStream("/data/diseases/damage_type/diabetes_high.json"));
    }

    @Test
    public void testMedicineTimersPersistenceAndCreativeSuppression() throws Exception {
        Class<?> playerStateClass = null;
        for (Class<?> c : DiseaseManager.class.getDeclaredClasses()) {
            if (c.getSimpleName().equals("PlayerState")) {
                playerStateClass = c;
                break;
            }
        }
        assertNotNull(playerStateClass);
        var ctor = playerStateClass.getDeclaredConstructor();
        ctor.setAccessible(true);
        Object st = ctor.newInstance();

        Method hasActive = DiseaseManager.class.getDeclaredMethod("hasActiveMedicineTimers", playerStateClass);
        hasActive.setAccessible(true);
        Method encode = DiseaseManager.class.getDeclaredMethod("encodeMedicineTimers", playerStateClass);
        encode.setAccessible(true);
        Method decode = DiseaseManager.class.getDeclaredMethod("decodeMedicineTimers", playerStateClass, JsonObject.class);
        decode.setAccessible(true);

        assertFalse((boolean) hasActive.invoke(null, st));
        assertTrue(((JsonObject) encode.invoke(null, st)).isEmpty());

        String[] fields = {"bandageTicks", "sedativeTicks", "allergyGuardTicks", "inhalerTicks", "splintTicks", "elixirTicks", "memoryTicks"};
        int[] vals = {3600, 2400, 6000, 4800, 4800, 3600, 3600};
        for (int i = 0; i < fields.length; i++) {
            Field f = playerStateClass.getDeclaredField(fields[i]);
            f.setAccessible(true);
            f.setInt(st, vals[i]);
        }

        assertTrue((boolean) hasActive.invoke(null, st));
        JsonObject encoded = (JsonObject) encode.invoke(null, st);
        assertEquals(7, encoded.size());

        Object restored = ctor.newInstance();
        decode.invoke(null, restored, encoded);
        for (int i = 0; i < fields.length; i++) {
            Field f = playerStateClass.getDeclaredField(fields[i]);
            f.setAccessible(true);
            assertEquals(vals[i], f.getInt(restored), "Restored timer mismatch for " + fields[i]);
        }

        JsonObject negative = new JsonObject();
        negative.addProperty("bandage", -42);
        Object clamped = ctor.newInstance();
        decode.invoke(null, clamped, negative);
        Field bandageField = playerStateClass.getDeclaredField("bandageTicks");
        bandageField.setAccessible(true);
        assertEquals(0, bandageField.getInt(clamped));

        // Verify AlexiaScrambler Creative/Spectator suppression flag without Minecraft singleton
        boolean prevActive = AlexiaScrambler.active;
        boolean prevSuspended = AlexiaScrambler.suspended;
        try {
            AlexiaScrambler.active = true;
            AlexiaScrambler.suspended = true;
            assertEquals('A', AlexiaScrambler.scramble('A'));
            assertEquals('б', AlexiaScrambler.scramble('б'));
        } finally {
            AlexiaScrambler.active = prevActive;
            AlexiaScrambler.suspended = prevSuspended;
        }
    }

    @Test
    public void testLocalizationCompletenessAndSafety() throws Exception {
        JsonObject enUs;
        JsonObject ruRu;
        try (InputStream isEn = ModLogicTest.class.getResourceAsStream("/assets/diseases/lang/en_us.json");
             InputStream isRu = ModLogicTest.class.getResourceAsStream("/assets/diseases/lang/ru_ru.json")) {
            assertNotNull(isEn, "Missing en_us.json on classpath");
            assertNotNull(isRu, "Missing ru_ru.json on classpath");
            enUs = JsonParser.parseReader(new InputStreamReader(isEn, StandardCharsets.UTF_8)).getAsJsonObject();
            ruRu = JsonParser.parseReader(new InputStreamReader(isRu, StandardCharsets.UTF_8)).getAsJsonObject();
        }

        assertEquals(enUs.keySet(), ruRu.keySet(), "en_us.json and ru_ru.json must have identical keys");
        assertTrue(enUs.size() >= 250, "Expected full translation dictionary, got size=" + enUs.size());

        // Verify all 39 diseases have title, description, detail keys in both languages
        assertEquals(39, Disease.values().length, "Expected 39 diseases");
        Method findDisease = DiseaseManager.class.getDeclaredMethod("findDisease", String.class);
        findDisease.setAccessible(true);
        for (Disease d : Disease.values()) {
            assertTrue(enUs.has(d.titleKey()), "Missing titleKey in en_us: " + d.titleKey());
            assertTrue(enUs.has(d.descriptionKey()), "Missing descKey in en_us: " + d.descriptionKey());
            assertTrue(enUs.has(d.detailKey()), "Missing detailKey in en_us: " + d.detailKey());
            assertSame(d, findDisease.invoke(null, d.id), "findDisease by id failed for " + d.id);
            assertSame(d, findDisease.invoke(null, d.title), "findDisease by EN title failed for " + d.title);
            assertSame(d, findDisease.invoke(null, d.titleRu), "findDisease by RU title failed for " + d.titleRu);
        }

        // Verify all 11 medical items have name + 2 tooltip keys
        String[] itemIds = {
                "glucometer", "empty_syringe", "insulin_syringe", "glucose_tablet", "bandage",
                "sedative", "nasal_drops", "inhaler", "splint", "herbal_elixir", "memory_tablet"
        };
        for (String id : itemIds) {
            assertTrue(enUs.has("item.diseases." + id), "Missing item key: " + id);
            assertTrue(enUs.has("item.diseases." + id + ".tooltip1"), "Missing tooltip1: " + id);
            assertTrue(enUs.has("item.diseases." + id + ".tooltip2"), "Missing tooltip2: " + id);
        }

        // Verify no Cyrillic in en_us.json and safe TranslatableContents format placeholders in both files
        Pattern cyrillic = Pattern.compile("[\\u0400-\\u04FF]");
        Pattern formatToken = Pattern.compile("%(?:(\\d+)\\$)?([A-Za-z%]|$)");
        Set<String> allKeys = new HashSet<>(enUs.keySet());
        for (String key : allKeys) {
            String enVal = enUs.get(key).getAsString();
            String ruVal = ruRu.get(key).getAsString();
            assertFalse(enVal.isBlank(), "Blank en_us value for " + key);
            assertFalse(ruVal.isBlank(), "Blank ru_ru value for " + key);
            assertFalse(cyrillic.matcher(enVal).find(), "Cyrillic leaked into en_us for " + key + ": " + enVal);

            List<Integer> enPlaceholders = extractPlaceholders(key, enVal, formatToken);
            List<Integer> ruPlaceholders = extractPlaceholders(key, ruVal, formatToken);
            assertEquals(enPlaceholders, ruPlaceholders,
                    "Placeholder count/indices differ for key '" + key + "': en=" + enPlaceholders + " ru=" + ruPlaceholders);
        }

        // Verify AlexiaScrambler scrambles both Latin and Cyrillic letters
        boolean prevActive = AlexiaScrambler.active;
        boolean prevSuspended = AlexiaScrambler.suspended;
        boolean prevPartial = AlexiaScrambler.partial;
        try {
            AlexiaScrambler.active = true;
            AlexiaScrambler.suspended = false;
            AlexiaScrambler.partial = false;
            int latinCount = 0;
            for (char c = 'a'; c <= 'z'; c++) {
                int out = AlexiaScrambler.scramble(c);
                assertTrue(Character.isLetter(out), "Expected letter output for Latin '" + c + "'");
                if (out != c) latinCount++;
            }
            assertTrue(latinCount > 15, "Latin text must be scrambled by Alexia");
        } finally {
            AlexiaScrambler.active = prevActive;
            AlexiaScrambler.suspended = prevSuspended;
            AlexiaScrambler.partial = prevPartial;
        }
    }

    @Test
    public void testPanicCauseResolutionAndSelectiveExposureReset() throws Exception {
        // Cross-phobia switch: lingering water exposure (10) while stepping into sun (1) must NOT deal panic or blame flowers
        assertNull(DiseaseManager.resolvePanicCause(
                false, false, 10,
                false, 0,
                false, 0,
                true, 1,
                false, 0));

        assertEquals("panic_water", DiseaseManager.resolvePanicCause(
                true, false, 8, false, 0, false, 0, false, 0, false, 0));
        assertEquals("panic_rain", DiseaseManager.resolvePanicCause(
                true, true, 8, false, 0, false, 0, false, 0, false, 0));
        assertEquals("panic_tight", DiseaseManager.resolvePanicCause(
                false, false, 12, true, 8, false, 0, false, 0, false, 0));
        assertEquals("panic_height", DiseaseManager.resolvePanicCause(
                false, false, 0, false, 0, true, 8, false, 0, false, 0));
        assertEquals("panic_sun", DiseaseManager.resolvePanicCause(
                false, false, 12, false, 0, false, 0, true, 8, false, 0));
        assertEquals("panic_flowers", DiseaseManager.resolvePanicCause(
                false, false, 0, false, 0, false, 0, false, 0, true, 8));
        assertNull(DiseaseManager.resolvePanicCause(
                true, false, 7, true, 7, true, 7, true, 7, true, 7));

        Class<?> playerStateClass = null;
        for (Class<?> c : DiseaseManager.class.getDeclaredClasses()) {
            if (c.getSimpleName().equals("PlayerState")) {
                playerStateClass = c;
                break;
            }
        }
        assertNotNull(playerStateClass);
        var ctor = playerStateClass.getDeclaredConstructor();
        ctor.setAccessible(true);
        Object st = ctor.newInstance();
        Field fWater = playerStateClass.getDeclaredField("exposureWater");
        Field fTight = playerStateClass.getDeclaredField("exposureTight");
        Field fHeight = playerStateClass.getDeclaredField("exposureHeight");
        Field fFlowers = playerStateClass.getDeclaredField("exposureFlowers");
        Field fSun = playerStateClass.getDeclaredField("exposureSun");
        for (Field f : new Field[]{fWater, fTight, fHeight, fFlowers, fSun}) {
            f.setAccessible(true);
            f.setInt(st, 10);
        }

        Method resetExposure = DiseaseManager.class.getDeclaredMethod("resetExposureForDisease", playerStateClass, Disease.class);
        resetExposure.setAccessible(true);
        resetExposure.invoke(null, st, Disease.LIMP);
        assertEquals(10, fWater.getInt(st));
        assertEquals(10, fTight.getInt(st));
        assertEquals(10, fHeight.getInt(st));
        assertEquals(10, fFlowers.getInt(st));
        assertEquals(10, fSun.getInt(st));

        resetExposure.invoke(null, st, Disease.AQUAPHOBIA);
        assertEquals(0, fWater.getInt(st));
        assertEquals(10, fTight.getInt(st));
        assertEquals(10, fHeight.getInt(st));
        assertEquals(10, fFlowers.getInt(st));
        assertEquals(10, fSun.getInt(st));
    }

    @Test
    public void testSaveLoadCorruptionProtection(@TempDir Path dir) throws Exception {
        Field statesField = DiseaseManager.class.getDeclaredField("STATES");
        statesField.setAccessible(true);
        @SuppressWarnings("unchecked")
        Map<UUID, Object> states = (Map<UUID, Object>) statesField.get(null);

        try {
            // 1. Missing file starts fresh and permits save
            Path missing = dir.resolve("missing.json");
            assertEquals(DiseaseManager.LoadStatus.MISSING, DiseaseManager.loadFromFile(missing));
            assertTrue(DiseaseManager.saveToFile(missing));
            assertTrue(Files.exists(missing));

            // 2. Valid round-trip preserves player, sugar and timers
            UUID playerId = UUID.randomUUID();
            Path valid = dir.resolve("diseases.json");
            String validJson = """
                    {
                      "sinceReset": 1234,
                      "nextIn": 5678,
                      "players": { "%s": ["diabetes", "amnesia"] },
                      "diabetesSugar": { "%s": 142 },
                      "medicineTimers": { "%s": { "memory": 900 } }
                    }
                    """.formatted(playerId, playerId, playerId);
            Files.writeString(valid, validJson, StandardCharsets.UTF_8);
            assertEquals(DiseaseManager.LoadStatus.OK, DiseaseManager.loadFromFile(valid));
            assertTrue(states.containsKey(playerId));
            assertTrue(DiseaseManager.saveToFile(valid));
            assertTrue(Files.readString(valid, StandardCharsets.UTF_8).contains("\"memory\":900"));

            // 3. Corrupt JSON creates backup, blocks overwrite, leaves original intact
            Path corruptDir = dir.resolve("corrupt");
            Files.createDirectories(corruptDir);
            Path corruptFile = corruptDir.resolve("diseases.json");
            String broken = "{ not valid json";
            Files.writeString(corruptFile, broken, StandardCharsets.UTF_8);
            assertEquals(DiseaseManager.LoadStatus.FAILED, DiseaseManager.loadFromFile(corruptFile));
            assertFalse(DiseaseManager.saveToFile(corruptFile), "save must be blocked after FAILED load");
            assertEquals(broken, Files.readString(corruptFile, StandardCharsets.UTF_8), "original corrupt file must stay untouched");
            try (Stream<Path> files = Files.list(corruptDir)) {
                assertTrue(files.anyMatch(p -> p.getFileName().toString().startsWith("diseases.json.corrupt-")),
                        "expected corrupt backup file");
            }

            // 4. Non-object root also fails safely
            Path arrayFile = dir.resolve("array-root").resolve("diseases.json");
            Files.createDirectories(arrayFile.getParent());
            Files.writeString(arrayFile, "[]", StandardCharsets.UTF_8);
            assertEquals(DiseaseManager.LoadStatus.FAILED, DiseaseManager.loadFromFile(arrayFile));
            assertFalse(DiseaseManager.saveToFile(arrayFile));

            // 5. Partial corruption skips bad player, backs up original, keeps valid player and permits save
            Path partialDir = dir.resolve("partial");
            Files.createDirectories(partialDir);
            Path partialFile = partialDir.resolve("diseases.json");
            UUID validId = UUID.randomUUID();
            String partialJson = """
                    {
                      "sinceReset": 100,
                      "nextIn": 2000,
                      "players": {
                        "not-a-uuid": ["asthma"],
                        "%s": ["limp"]
                      }
                    }
                    """.formatted(validId);
            Files.writeString(partialFile, partialJson, StandardCharsets.UTF_8);
            assertEquals(DiseaseManager.LoadStatus.PARTIAL_CORRUPT, DiseaseManager.loadFromFile(partialFile));
            assertEquals(1, states.size());
            assertTrue(states.containsKey(validId));
            assertTrue(DiseaseManager.saveToFile(partialFile));
            try (Stream<Path> files = Files.list(partialDir)) {
                assertTrue(files.anyMatch(p -> p.getFileName().toString().startsWith("diseases.json.corrupt-")),
                        "expected backup for partial corruption");
            }
        } finally {
            DiseaseManager.loadFromFile(dir.resolve("reset-clean.json"));
        }
    }

    @Test
    public void testRealisticDiabetesWaveStressAndSprint() throws Exception {
        Class<?> playerStateClass = null;
        for (Class<?> c : DiseaseManager.class.getDeclaredClasses()) {
            if (c.getSimpleName().equals("PlayerState")) {
                playerStateClass = c;
                break;
            }
        }
        assertNotNull(playerStateClass);
        var ctor = playerStateClass.getDeclaredConstructor();
        ctor.setAccessible(true);
        Object st = ctor.newInstance();
        Method stepSugar = DiseaseManager.class.getDeclaredMethod("stepDiabetesSugar", playerStateClass, boolean.class, boolean.class, int.class);
        stepSugar.setAccessible(true);
        Field fSugar = playerStateClass.getDeclaredField("bloodSugar");
        Field fDrift = playerStateClass.getDeclaredField("sugarDrift");
        Field fDriftTicks = playerStateClass.getDeclaredField("sugarDriftTicks");
        Field fDriftCd = playerStateClass.getDeclaredField("sugarDriftCooldown");
        Field fTrend = playerStateClass.getDeclaredField("sugarTrend");
        Field fTrendTicks = playerStateClass.getDeclaredField("sugarTrendTicks");
        for (Field f : new Field[]{fSugar, fDrift, fDriftTicks, fDriftCd, fTrend, fTrendTicks}) {
            f.setAccessible(true);
        }

        // First roll never picks flat 0; falling wave (rolledPhase = 10 -> drift -1) drops sugar by 1 every 2 seconds
        fSugar.setInt(st, 100);
        for (int i = 0; i < 4; i++) {
            stepSugar.invoke(null, st, false, false, 10);
        }
        assertEquals(-1, fDrift.getInt(st));
        assertEquals(98, fSugar.getInt(st));
        assertEquals(-1, fTrend.getInt(st));

        // Rising natural wave (rolledPhase = 80 -> drift +1) raises sugar by 1 every 2 seconds
        fDriftTicks.setInt(st, 0);
        fTrendTicks.setInt(st, 0);
        for (int i = 0; i < 4; i++) {
            stepSugar.invoke(null, st, false, false, 80);
        }
        assertEquals(1, fDrift.getInt(st));
        assertEquals(100, fSugar.getInt(st));
        assertEquals(1, fTrend.getInt(st));

        // Subsequent steady wave (rolledPhase = 50 -> drift 0): stress raises by +1 every 2 steps, sprint drops by -1 immediately
        fDriftTicks.setInt(st, 0);
        fTrendTicks.setInt(st, 0);
        stepSugar.invoke(null, st, false, false, 50);
        assertEquals(0, fDrift.getInt(st));
        assertEquals(0, fTrend.getInt(st));
        for (int i = 0; i < 2; i++) {
            stepSugar.invoke(null, st, false, true, 50);
        }
        assertEquals(101, fSugar.getInt(st), "Stress/pain should gently nudge blood sugar up");

        fTrendTicks.setInt(st, 0);
        stepSugar.invoke(null, st, true, false, 50);
        assertEquals(100, fSugar.getInt(st), "Sprint drain should pull blood sugar down");
        assertEquals(-1, fTrend.getInt(st));
    }

    @Test
    public void testPhobiaClassificationAndVertigoMultiplier() throws Exception {
        int phobias = 0;
        for (Disease d : Disease.values()) {
            if (d.isPhobia()) {
                phobias++;
            }
        }
        assertEquals(4, phobias, "Expected exactly 4 phobias");
        assertTrue(Disease.ACROPHOBIA.isPhobia());
        assertTrue(Disease.AQUAPHOBIA.isPhobia());
        assertTrue(Disease.CLAUSTROPHOBIA.isPhobia());
        assertTrue(Disease.HELIOPHOBIA.isPhobia());
        assertFalse(Disease.DIABETES.isPhobia());
        assertFalse(Disease.ALLERGY.isPhobia());
        assertFalse(Disease.OCD.isPhobia());

        Method mult = DiseasesClient.class.getDeclaredMethod("vertigoMultiplier", boolean.class, double.class, boolean.class, boolean.class, float.class);
        mult.setAccessible(true);
        float sneak = (float) mult.invoke(null, true, 0.05, false, false, 0.0f);
        float still = (float) mult.invoke(null, false, 0.0, false, false, 0.0f);
        float walk = (float) mult.invoke(null, false, 0.12, false, false, 0.0f);
        float sprint = (float) mult.invoke(null, false, 0.25, true, false, 0.0f);
        float cap = (float) mult.invoke(null, false, 0.25, true, true, 0.8f);
        assertTrue(sneak <= still && still < walk && walk < sprint);
        assertEquals(1.9f, cap, 0.001f);
    }

    @Test
    public void testClientInactiveEffectTimersReset() throws Exception {
        Field seizure = DiseasesClient.class.getDeclaredField("seizureTicks");
        Field sleep = DiseasesClient.class.getDeclaredField("sleepTicks");
        Field fever = DiseasesClient.class.getDeclaredField("feverTicks");
        Field epCd = DiseasesClient.class.getDeclaredField("epilepsyCooldown");
        Field naCd = DiseasesClient.class.getDeclaredField("narcoCooldown");
        Field feCd = DiseasesClient.class.getDeclaredField("feverCooldown");
        for (Field f : new Field[]{seizure, sleep, fever, epCd, naCd, feCd}) {
            f.setAccessible(true);
        }

        seizure.setInt(null, 50);
        sleep.setInt(null, 70);
        fever.setInt(null, 90);
        epCd.setInt(null, 10);
        naCd.setInt(null, 10);
        feCd.setInt(null, 10);

        Method reset = DiseasesClient.class.getDeclaredMethod("resetInactiveEffectTimers", List.class);
        reset.setAccessible(true);
        reset.invoke(null, List.of(Disease.EPILEPSY));
        assertEquals(50, seizure.getInt(null));
        assertEquals(10, epCd.getInt(null));
        assertEquals(0, sleep.getInt(null));
        assertEquals(2400, naCd.getInt(null));
        assertEquals(0, fever.getInt(null));
        assertEquals(900, feCd.getInt(null));

        reset.invoke(null, List.of());
        assertEquals(0, seizure.getInt(null));
        assertEquals(2400, epCd.getInt(null));
    }

    private static List<Integer> extractPlaceholders(String key, String val, Pattern formatToken) {
        List<Integer> slots = new ArrayList<>();
        int nextImplicit = 1;
        Matcher m = formatToken.matcher(val);
        while (m.find()) {
            String conv = m.group(2);
            assertTrue("s".equals(conv) || "%".equals(conv),
                    "Unsafe % placeholder in key '" + key + "': '" + val + "'");
            if ("s".equals(conv)) {
                String explicit = m.group(1);
                slots.add(explicit != null ? Integer.parseInt(explicit) : nextImplicit++);
            }
        }
        Collections.sort(slots);
        return slots;
    }
}
