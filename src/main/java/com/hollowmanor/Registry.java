package com.hollowmanor;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Everything the mod adds to the game, in one place. */
public final class Registry {
    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, HollowManor.MODID);
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, HollowManor.MODID);
    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, HollowManor.MODID);
    public static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(ForgeRegistries.MOB_EFFECTS, HollowManor.MODID);
    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, HollowManor.MODID);

    // blocks and items
    public static final RegistryObject<Block> CLOSET = BLOCKS.register("closet", () -> new ClosetBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(2.0F, 3.0F).sound(SoundType.WOOD).noOcclusion()
                    .isSuffocating((s, l, p) -> false).isViewBlocking((s, l, p) -> false)));
    public static final RegistryObject<Block> MARKER = BLOCKS.register("manor_marker", () -> new ManorMarkerBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(2.0F, 3.0F).sound(SoundType.WOOD)));
    public static final RegistryObject<Item> CLOSET_ITEM = ITEMS.register("closet",
            () -> new ClosetItem(CLOSET.get(), new Item.Properties()));
    public static final RegistryObject<Item> DEAD_RAT = ITEMS.register("dead_rat", () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> WINDOW_SPIDER = ITEMS.register("window_spider", () -> new Item(new Item.Properties()));

    // entities
    public static final RegistryObject<EntityType<LongMan>> LONG_MAN = ENTITIES.register("long_man",
            () -> EntityType.Builder.<LongMan>of(LongMan::new, MobCategory.MISC)
                    .sized(0.8F, 7.0F).clientTrackingRange(12).updateInterval(2).fireImmune()
                    .build("long_man"));
    public static final RegistryObject<EntityType<HideSeat>> HIDE_SEAT = ENTITIES.register("hide_seat",
            () -> EntityType.Builder.<HideSeat>of(HideSeat::new, MobCategory.MISC)
                    .sized(0.2F, 0.2F).clientTrackingRange(8).updateInterval(2).fireImmune()
                    .build("hide_seat"));

    // effects
    public static final RegistryObject<MobEffect> HAUNTED = EFFECTS.register("haunted",
            () -> new SimpleEffect(MobEffectCategory.HARMFUL, 0x3A1F4A));
    public static final RegistryObject<MobEffect> HANGING = EFFECTS.register("hanging",
            () -> new SimpleEffect(MobEffectCategory.HARMFUL, 0x222222));
    public static final RegistryObject<MobEffect> COLLAPSED = EFFECTS.register("collapsed",
            () -> new SimpleEffect(MobEffectCategory.HARMFUL, 0x111111));

    // sounds (files in assets/hollowmanor/sounds)
    public static final RegistryObject<SoundEvent> CREAK = sound("creak");
    public static final RegistryObject<SoundEvent> WHISPER = sound("whisper");
    public static final RegistryObject<SoundEvent> CRY = sound("cry");
    public static final RegistryObject<SoundEvent> DRONE = sound("drone");
    public static final RegistryObject<SoundEvent> SCRATCH = sound("scratch");
    public static final RegistryObject<SoundEvent> HEARTBEAT = sound("heartbeat");
    public static final RegistryObject<SoundEvent> STEP = sound("step");
    public static final RegistryObject<SoundEvent> GROAN = sound("groan");
    public static final RegistryObject<SoundEvent> KNOCK = sound("knock");
    public static final RegistryObject<SoundEvent> SCREECH = sound("screech");

    private static RegistryObject<SoundEvent> sound(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(new ResourceLocation(HollowManor.MODID, name)));
    }

    private Registry() {
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        EFFECTS.register(bus);
        SOUNDS.register(bus);
        bus.register(Registry.class);
    }

    @SubscribeEvent
    public static void attributes(EntityAttributeCreationEvent event) {
        event.put(LONG_MAN.get(), LongMan.createAttributes().build());
    }

    @SubscribeEvent
    public static void tabs(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) {
            event.accept(CLOSET_ITEM);
        }
    }

    /** An effect that does nothing by itself: the mod reads it. */
    public static final class SimpleEffect extends MobEffect {
        public SimpleEffect(MobEffectCategory category, int color) {
            super(category, color);
        }

        // nothing cures it: no milk
        public java.util.List<net.minecraft.world.item.ItemStack> getCurativeItems() {
            return new java.util.ArrayList<>();
        }
    }
}
