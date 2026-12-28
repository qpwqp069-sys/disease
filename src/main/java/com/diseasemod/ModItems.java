package com.diseasemod;

import java.util.function.Consumer;
import java.util.function.Function;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

/** Регистрация медицинских предметов мода и вкладки творческого режима. */
public final class ModItems {
    public static final Item GLUCOMETER = registerItem("glucometer",
            props -> new MedicalUseItem(props, (sp, hand, stack) -> {
                DiseaseManager.useGlucometer(sp);
                sp.getCooldowns().addCooldown(stack, 15);
                return true;
            }, "item.diseases.glucometer.tooltip1", "item.diseases.glucometer.tooltip2"),
            new Item.Properties().stacksTo(1));

    public static final Item EMPTY_SYRINGE = registerItem("empty_syringe",
            props -> new TooltipItem(props,
                    "item.diseases.empty_syringe.tooltip1", "item.diseases.empty_syringe.tooltip2"),
            new Item.Properties().stacksTo(16));

    public static final Item INSULIN_SYRINGE = registerItem("insulin_syringe",
            props -> new MedicalUseItem(props, DiseaseManager::useInsulinSyringe,
                    "item.diseases.insulin_syringe.tooltip1", "item.diseases.insulin_syringe.tooltip2"),
            new Item.Properties().stacksTo(16));

    public static final Item GLUCOSE_TABLET = registerItem("glucose_tablet",
            props -> new ConsumeEffectItem(props, DiseaseManager::useGlucoseTablet,
                    "item.diseases.glucose_tablet.tooltip1", "item.diseases.glucose_tablet.tooltip2"),
            new Item.Properties().stacksTo(16).food(
                    new FoodProperties(1, 0.2f, true),
                    Consumable.builder()
                            .consumeSeconds(0.8f)
                            .animation(ItemUseAnimation.EAT)
                            .hasConsumeParticles(false)
                            .build()));

    public static final Item BANDAGE = registerItem("bandage",
            props -> new MedicalUseItem(props, DiseaseManager::useBandage,
                    "item.diseases.bandage.tooltip1", "item.diseases.bandage.tooltip2"),
            new Item.Properties().stacksTo(16));

    public static final Item SEDATIVE = registerItem("sedative",
            props -> new ConsumeEffectItem(props, DiseaseManager::useSedative,
                    "item.diseases.sedative.tooltip1", "item.diseases.sedative.tooltip2"),
            new Item.Properties().stacksTo(16)
                    .usingConvertsTo(Items.GLASS_BOTTLE)
                    .component(DataComponents.CONSUMABLE, Consumable.builder()
                            .consumeSeconds(1.2f)
                            .animation(ItemUseAnimation.DRINK)
                            .sound(SoundEvents.GENERIC_DRINK)
                            .hasConsumeParticles(false)
                            .build()));

    public static final Item NASAL_DROPS = registerItem("nasal_drops",
            props -> new MedicalUseItem(props, DiseaseManager::useNasalDrops,
                    "item.diseases.nasal_drops.tooltip1", "item.diseases.nasal_drops.tooltip2"),
            new Item.Properties().stacksTo(16));

    public static final Item INHALER = registerItem("inhaler",
            props -> new MedicalUseItem(props, DiseaseManager::useInhaler,
                    "item.diseases.inhaler.tooltip1", "item.diseases.inhaler.tooltip2"),
            new Item.Properties().durability(16));

    public static final Item SPLINT = registerItem("splint",
            props -> new MedicalUseItem(props, DiseaseManager::useSplint,
                    "item.diseases.splint.tooltip1", "item.diseases.splint.tooltip2"),
            new Item.Properties().stacksTo(16));

    public static final Item HERBAL_ELIXIR = registerItem("herbal_elixir",
            props -> new ConsumeEffectItem(props, DiseaseManager::useHerbalElixir,
                    "item.diseases.herbal_elixir.tooltip1", "item.diseases.herbal_elixir.tooltip2"),
            new Item.Properties().stacksTo(16)
                    .usingConvertsTo(Items.GLASS_BOTTLE)
                    .component(DataComponents.CONSUMABLE, Consumable.builder()
                            .consumeSeconds(1.2f)
                            .animation(ItemUseAnimation.DRINK)
                            .sound(SoundEvents.GENERIC_DRINK)
                            .hasConsumeParticles(false)
                            .build()));

    public static final Item MEMORY_TABLET = registerItem("memory_tablet",
            props -> new ConsumeEffectItem(props, DiseaseManager::useMemoryTablet,
                    "item.diseases.memory_tablet.tooltip1", "item.diseases.memory_tablet.tooltip2"),
            new Item.Properties().stacksTo(16).food(
                    new FoodProperties(1, 0.2f, true),
                    Consumable.builder()
                            .consumeSeconds(0.8f)
                            .animation(ItemUseAnimation.EAT)
                            .hasConsumeParticles(false)
                            .build()));

    public static final ResourceKey<CreativeModeTab> MEDICINE_TAB_KEY = ResourceKey.create(
            Registries.CREATIVE_MODE_TAB, Identifier.fromNamespaceAndPath(Diseases.MOD_ID, "medicine"));

    private ModItems() {}

    public static void register() {
        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, MEDICINE_TAB_KEY,
                FabricItemGroup.builder()
                        .title(Component.translatable("itemGroup.diseases.medicine"))
                        .icon(() -> {
                            ItemStack icon = new ItemStack(Items.PAPER);
                            icon.set(DataComponents.ITEM_MODEL,
                                    Identifier.fromNamespaceAndPath(Diseases.MOD_ID, "medicine_tab_icon"));
                            return icon;
                        })
                        .displayItems((params, output) -> {
                            output.accept(GLUCOMETER);
                            output.accept(EMPTY_SYRINGE);
                            output.accept(INSULIN_SYRINGE);
                            output.accept(GLUCOSE_TABLET);
                            output.accept(BANDAGE);
                            output.accept(SEDATIVE);
                            output.accept(NASAL_DROPS);
                            output.accept(INHALER);
                            output.accept(SPLINT);
                            output.accept(HERBAL_ELIXIR);
                            output.accept(MEMORY_TABLET);
                            output.accept(Items.ENCHANTED_GOLDEN_APPLE);
                        })
                        .build());

        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(entries -> {
            entries.accept(GLUCOMETER);
            entries.accept(EMPTY_SYRINGE);
            entries.accept(INSULIN_SYRINGE);
            entries.accept(BANDAGE);
            entries.accept(NASAL_DROPS);
            entries.accept(INHALER);
            entries.accept(SPLINT);
        });

        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.FOOD_AND_DRINKS).register(entries -> {
            entries.accept(GLUCOSE_TABLET);
            entries.accept(SEDATIVE);
            entries.accept(HERBAL_ELIXIR);
            entries.accept(MEMORY_TABLET);
        });
    }

    private static <T extends Item> T registerItem(String name, Function<Item.Properties, T> factory, Item.Properties props) {
        Identifier id = Identifier.fromNamespaceAndPath(Diseases.MOD_ID, name);
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id);
        T item = factory.apply(props.setId(key));
        return Registry.register(BuiltInRegistries.ITEM, key, item);
    }

    @FunctionalInterface
    private interface ServerUseHandler {
        boolean handle(ServerPlayer player, InteractionHand hand, ItemStack stack);
    }

    private static class TooltipItem extends Item {
        private final String line1Key;
        private final String line2Key;

        TooltipItem(Properties props, String line1Key, String line2Key) {
            super(props);
            this.line1Key = line1Key;
            this.line2Key = line2Key;
        }

        @Override
        @SuppressWarnings("deprecation")
        public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display,
                                    Consumer<Component> tooltip, TooltipFlag flag) {
            if (line1Key != null) {
                tooltip.accept(Component.translatable(line1Key).withStyle(ChatFormatting.GRAY));
            }
            if (line2Key != null) {
                tooltip.accept(Component.translatable(line2Key).withStyle(ChatFormatting.DARK_GRAY));
            }
        }
    }

    private static final class MedicalUseItem extends TooltipItem {
        private final ServerUseHandler handler;

        MedicalUseItem(Properties props, ServerUseHandler handler, String line1Key, String line2Key) {
            super(props, line1Key, line2Key);
            this.handler = handler;
        }

        @Override
        public InteractionResult use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            if (player.getCooldowns().isOnCooldown(stack)) {
                return InteractionResult.PASS;
            }
            if (!level.isClientSide() && player instanceof ServerPlayer sp) {
                return handler.handle(sp, hand, stack) ? InteractionResult.SUCCESS_SERVER : InteractionResult.FAIL;
            }
            return InteractionResult.SUCCESS;
        }
    }

    private static final class ConsumeEffectItem extends TooltipItem {
        private final Consumer<ServerPlayer> onFinish;

        ConsumeEffectItem(Properties props, Consumer<ServerPlayer> onFinish, String line1Key, String line2Key) {
            super(props, line1Key, line2Key);
            this.onFinish = onFinish;
        }

        @Override
        public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
            ItemStack result = super.finishUsingItem(stack, level, entity);
            if (!level.isClientSide() && entity instanceof ServerPlayer sp) {
                onFinish.accept(sp);
            }
            return result;
        }
    }
}
