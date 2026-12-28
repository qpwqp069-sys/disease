package com.diseasemod;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.particle.v1.FabricParticleTypes;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class Diseases implements ModInitializer {
    public static final String MOD_ID = "diseases";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    public static final Identifier HICCUP_SOUND_ID = Identifier.fromNamespaceAndPath(MOD_ID, "hiccup");
    public static final SoundEvent HICCUP_SOUND = SoundEvent.createVariableRangeEvent(HICCUP_SOUND_ID);
    public static final Identifier HEARTBEAT_SOUND_ID = Identifier.fromNamespaceAndPath(MOD_ID, "heartbeat");
    public static final SoundEvent HEARTBEAT_SOUND = SoundEvent.createVariableRangeEvent(HEARTBEAT_SOUND_ID);
    public static final Identifier GLUCOMETER_BEEP_ID = Identifier.fromNamespaceAndPath(MOD_ID, "glucometer_beep");
    public static final SoundEvent GLUCOMETER_BEEP_SOUND = SoundEvent.createVariableRangeEvent(GLUCOMETER_BEEP_ID);
    public static final Identifier GLUCOMETER_ALARM_ID = Identifier.fromNamespaceAndPath(MOD_ID, "glucometer_alarm");
    public static final SoundEvent GLUCOMETER_ALARM_SOUND = SoundEvent.createVariableRangeEvent(GLUCOMETER_ALARM_ID);
    public static final Identifier SYRINGE_INJECT_ID = Identifier.fromNamespaceAndPath(MOD_ID, "syringe_inject");
    public static final SoundEvent SYRINGE_INJECT_SOUND = SoundEvent.createVariableRangeEvent(SYRINGE_INJECT_ID);
    public static final Identifier BANDAGE_WRAP_ID = Identifier.fromNamespaceAndPath(MOD_ID, "bandage_wrap");
    public static final SoundEvent BANDAGE_WRAP_SOUND = SoundEvent.createVariableRangeEvent(BANDAGE_WRAP_ID);
    public static final Identifier MEDICINE_USE_ID = Identifier.fromNamespaceAndPath(MOD_ID, "medicine_use");
    public static final SoundEvent MEDICINE_USE_SOUND = SoundEvent.createVariableRangeEvent(MEDICINE_USE_ID);
    public static final Identifier NASAL_SPRAY_ID = Identifier.fromNamespaceAndPath(MOD_ID, "nasal_spray");
    public static final SoundEvent NASAL_SPRAY_SOUND = SoundEvent.createVariableRangeEvent(NASAL_SPRAY_ID);
    public static final Identifier INHALER_PUFF_ID = Identifier.fromNamespaceAndPath(MOD_ID, "inhaler_puff");
    public static final SoundEvent INHALER_PUFF_SOUND = SoundEvent.createVariableRangeEvent(INHALER_PUFF_ID);
    public static final Identifier SPLINT_APPLY_ID = Identifier.fromNamespaceAndPath(MOD_ID, "splint_apply");
    public static final SoundEvent SPLINT_APPLY_SOUND = SoundEvent.createVariableRangeEvent(SPLINT_APPLY_ID);
    public static final Identifier BONE_CRACK_ID = Identifier.fromNamespaceAndPath(MOD_ID, "bone_crack");
    public static final SoundEvent BONE_CRACK_SOUND = SoundEvent.createVariableRangeEvent(BONE_CRACK_ID);
    public static final Identifier BLOOD_DROP_PARTICLE_ID = Identifier.fromNamespaceAndPath(MOD_ID, "blood_drop");
    public static final SimpleParticleType BLOOD_DROP_PARTICLE = FabricParticleTypes.simple();
    public static final Identifier COLD_BREATH_PARTICLE_ID = Identifier.fromNamespaceAndPath(MOD_ID, "cold_breath");
    public static final SimpleParticleType COLD_BREATH_PARTICLE = FabricParticleTypes.simple();

    @Override
    public void onInitialize() {
        Registry.register(BuiltInRegistries.SOUND_EVENT, HICCUP_SOUND_ID, HICCUP_SOUND);
        Registry.register(BuiltInRegistries.SOUND_EVENT, HEARTBEAT_SOUND_ID, HEARTBEAT_SOUND);
        Registry.register(BuiltInRegistries.SOUND_EVENT, GLUCOMETER_BEEP_ID, GLUCOMETER_BEEP_SOUND);
        Registry.register(BuiltInRegistries.SOUND_EVENT, GLUCOMETER_ALARM_ID, GLUCOMETER_ALARM_SOUND);
        Registry.register(BuiltInRegistries.SOUND_EVENT, SYRINGE_INJECT_ID, SYRINGE_INJECT_SOUND);
        Registry.register(BuiltInRegistries.SOUND_EVENT, BANDAGE_WRAP_ID, BANDAGE_WRAP_SOUND);
        Registry.register(BuiltInRegistries.SOUND_EVENT, MEDICINE_USE_ID, MEDICINE_USE_SOUND);
        Registry.register(BuiltInRegistries.SOUND_EVENT, NASAL_SPRAY_ID, NASAL_SPRAY_SOUND);
        Registry.register(BuiltInRegistries.SOUND_EVENT, INHALER_PUFF_ID, INHALER_PUFF_SOUND);
        Registry.register(BuiltInRegistries.SOUND_EVENT, SPLINT_APPLY_ID, SPLINT_APPLY_SOUND);
        Registry.register(BuiltInRegistries.SOUND_EVENT, BONE_CRACK_ID, BONE_CRACK_SOUND);
        Registry.register(BuiltInRegistries.PARTICLE_TYPE, BLOOD_DROP_PARTICLE_ID, BLOOD_DROP_PARTICLE);
        Registry.register(BuiltInRegistries.PARTICLE_TYPE, COLD_BREATH_PARTICLE_ID, COLD_BREATH_PARTICLE);
        ModItems.register();
        PayloadTypeRegistry.playS2C().register(DiseaseSyncPayload.ID, DiseaseSyncPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(ArmlessSyncPayload.ID, ArmlessSyncPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(StutterSyncPayload.ID, StutterSyncPayload.CODEC);
        DiseaseManager.init();
        LOGGER.info("Diseases mod loaded");
    }
}
