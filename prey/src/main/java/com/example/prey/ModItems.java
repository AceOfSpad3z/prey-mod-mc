package com.example.prey;

import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.SmallFireball;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterials;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.*;

public class ModItems {
    public static final String MOD_ID = "prey";

    private static final Set<UUID> SUPER_PLAYERS = new HashSet<>();
    private static final Map<UUID, Deque<Vec3>> POS_HISTORY = new HashMap<>();

    // 7 Chaos Emeralds
    public static final Item RED_EMERALD = register("chaos_emerald_red", new ChaosEmeraldItem("red"));
    public static final Item BLUE_EMERALD = register("chaos_emerald_blue", new ChaosEmeraldItem("blue"));
    public static final Item YELLOW_EMERALD = register("chaos_emerald_yellow", new ChaosEmeraldItem("yellow"));
    public static final Item GREEN_EMERALD = register("chaos_emerald_green", new ChaosEmeraldItem("green"));
    public static final Item CYAN_EMERALD = register("chaos_emerald_cyan", new ChaosEmeraldItem("cyan"));
    public static final Item PURPLE_EMERALD = register("chaos_emerald_purple", new ChaosEmeraldItem("purple"));
    public static final Item WHITE_EMERALD = register("chaos_emerald_white", new ChaosEmeraldItem("white"));

    public static final List<Item> ALL_EMERALDS = List.of(
        RED_EMERALD, BLUE_EMERALD, YELLOW_EMERALD, GREEN_EMERALD, CYAN_EMERALD, PURPLE_EMERALD, WHITE_EMERALD
    );

    // 7 Time Stones
    public static final Item TS_RED = register("time_stone_red", new TimeStoneItem());
    public static final Item TS_BLUE = register("time_stone_blue", new TimeStoneItem());
    public static final Item TS_YELLOW = register("time_stone_yellow", new TimeStoneItem());
    public static final Item TS_GREEN = register("time_stone_green", new TimeStoneItem());
    public static final Item TS_CYAN = register("time_stone_cyan", new TimeStoneItem());
    public static final Item TS_PURPLE = register("time_stone_purple", new TimeStoneItem());
    public static final Item TS_WHITE = register("time_stone_white", new TimeStoneItem());

    public static final List<Item> ALL_TIME_STONES = List.of(
        TS_RED, TS_BLUE, TS_YELLOW, TS_GREEN, TS_CYAN, TS_PURPLE, TS_WHITE
    );

    // Fun Gear
    public static final Item SHADOW_GUN = register("shadow_gun", new ShadowGunItem());
    public static final Item AMY_HAMMER = register("amy_hammer", new AmyHammerItem());
    public static final Item SHADOW_SHOES = register("shadow_shoes", new SpeedBootsItem(1));
    public static final Item SONIC_SHOES = register("sonic_shoes", new SpeedBootsItem(2));

    private static Item register(String name, Item item) {
        return Registry.register(BuiltInRegistries.ITEM, ResourceLocation.fromNamespaceAndPath(MOD_ID, name), item);
    }

    public static void init() {
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.COMBAT).register(entries -> {
            entries.accept(SHADOW_GUN);
            entries.accept(AMY_HAMMER);
            entries.accept(SHADOW_SHOES);
            entries.accept(SONIC_SHOES);
        });
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(entries -> {
            ALL_EMERALDS.forEach(entries::accept);
            ALL_TIME_STONES.forEach(entries::accept);
        });
    }

    public static void tickPlayer(ServerPlayer player, int serverTick) {
        UUID id = player.getUUID();

        // Record position every 5 ticks (4x/sec) for ~10s rewind trail
        if (serverTick % 5 == 0) {
            Deque<Vec3> hist = POS_HISTORY.computeIfAbsent(id, k -> new ArrayDeque<>());
            hist.addLast(player.position());
            while (hist.size() > 40) hist.removeFirst();
        }

        // Super Form XP drain, Flight, Buffs & Golden Aura
        if (SUPER_PLAYERS.contains(id)) {
            if (player.totalExperience <= 0 && player.experienceLevel <= 0) {
                disableSuper(player, "§cOut of XP! Super Form faded.");
            } else {
                if (serverTick % 12 == 0) player.giveExperiencePoints(-2);

                if (!player.getAbilities().mayfly) {
                    player.getAbilities().mayfly = true;
                    player.onUpdateAbilities();
                }

                player.fallDistance = 0f;
                player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 40, 4, false, false, true));
                player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 40, 3, false, false, true));
                player.addEffect(new MobEffectInstance(MobEffects.JUMP, 40, 2, false, false, true));
                player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 40, 3, false, false, true));
                player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 40, 2, false, false, true));
                player.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 40, 0, false, false, true));
                player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 260, 0, false, false, true));
                player.addEffect(new MobEffectInstance(MobEffects.GLOWING, 40, 0, false, false, true));

                if (serverTick % 2 == 0) {
                    ServerLevel sl = player.serverLevel();
                    sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, player.getX(), player.getY() + 1.0, player.getZ(), 4, 0.45, 0.7, 0.45, 0.04);
                    sl.sendParticles(ParticleTypes.WAX_ON, player.getX(), player.getY() + 0.9, player.getZ(), 2, 0.4, 0.5, 0.4, 0.02);
                }
            }
        }
    }

    private static void disableSuper(ServerPlayer player, String msg) {
        SUPER_PLAYERS.remove(player.getUUID());
        if (!player.isCreative() && !player.isSpectator()) {
            player.getAbilities().mayfly = false;
            player.getAbilities().flying = false;
            player.onUpdateAbilities();
        }
        player.displayClientMessage(Component.literal(msg), true);
    }

    private static void sendTitle(ServerPlayer player, String big, String small) {
        player.connection.send(new ClientboundSetTitlesAnimationPacket(5, 45, 10));
        player.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal(small)));
        player.connection.send(new ClientboundSetTitleTextPacket(Component.literal(big)));
    }

    private static void spawnRing(ServerLevel sl, double cx, double cy, double cz, double radius, int count, net.minecraft.core.particles.ParticleOptions particle) {
        for (int i = 0; i < count; i++) {
            double angle = (2 * Math.PI * i) / count;
            double px = cx + Math.cos(angle) * radius;
            double pz = cz + Math.sin(angle) * radius;
            sl.sendParticles(particle, px, cy, pz, 1, 0, 0, 0, 0);
        }
    }

    public static boolean hasAll(Player player, List<Item> list) {
        for (Item item : list) {
            if (!player.getInventory().contains(new ItemStack(item))) return false;
        }
        return true;
    }

    // --- 7 Chaos Emeralds ---
    public static class ChaosEmeraldItem extends Item {
        private final String color;

        public ChaosEmeraldItem(String color) {
            super(new Item.Properties().stacksTo(1));
            this.color = color;
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            if (!level.isClientSide && player instanceof ServerPlayer sp) {
                ServerLevel sl = sp.serverLevel();

                if (player.isShiftKeyDown() && hasAll(player, ALL_EMERALDS)) {
                    if (SUPER_PLAYERS.contains(player.getUUID())) {
                        disableSuper(sp, "§7Super Form deactivated.");
                    } else if (sp.totalExperience > 0 || sp.experienceLevel > 0) {
                        SUPER_PLAYERS.add(player.getUUID());
                        sp.getAbilities().mayfly = true;
                        sp.onUpdateAbilities();

                        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(sl);
                        if (bolt != null) {
                            bolt.moveTo(player.getX(), player.getY(), player.getZ());
                            bolt.setVisualOnly(true);
                            sl.addFreshEntity(bolt);
                        }

                        for (double h = 0; h <= 6.0; h += 0.5) {
                            sl.sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + h, player.getZ(), 6, 0.3, 0.1, 0.3, 0.05);
                        }
                        spawnRing(sl, player.getX(), player.getY() + 0.5, player.getZ(), 2.5, 28, ParticleTypes.FLAME);
                        spawnRing(sl, player.getX(), player.getY() + 1.2, player.getZ(), 4.5, 36, ParticleTypes.ELECTRIC_SPARK);
                        spawnRing(sl, player.getX(), player.getY() + 2.0, player.getZ(), 6.0, 40, ParticleTypes.WAX_ON);

                        AABB box = player.getBoundingBox().inflate(8);
                        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box, en -> en != player)) {
                            Vec3 push = e.position().subtract(player.position()).normalize().scale(1.8);
                            e.setDeltaMovement(push.x, 0.7, push.z);
                            e.hurtMarked = true;
                        }

                        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.WITHER_SPAWN, SoundSource.PLAYERS, 0.8f, 1.3f);
                        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 1.0f, 1.1f);
                        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.0f, 1.5f);

                        sendTitle(sp, "§e§l⚡ SUPER FORM ⚡", "§6Flight • Power • Golden Aura (Draining XP)");
                    } else {
                        sp.displayClientMessage(Component.literal("§cYou need XP to go Super!"), true);
                    }
                    player.getCooldowns().addCooldown(this, 20);
                    return InteractionResultHolder.success(stack);
                }

                switch (color) {
                    case "red" -> {
                        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 160, 2));
                        player.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 200, 0));
                        AABB box = player.getBoundingBox().inflate(5);
                        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box, en -> en != player)) {
                            Vec3 push = e.position().subtract(player.position()).normalize().scale(1.4);
                            e.setDeltaMovement(push.x, 0.5, push.z);
                            e.hurtMarked = true;
                        }
                    }
                    case "blue" -> {
                        Vec3 look = player.getLookAngle().normalize();
                        Vec3 target = player.position().add(look.scale(10));
                        player.teleportTo(target.x, Math.max(player.getY(), target.y + 0.5), target.z);
                        player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 60, 0));
                        sp.displayClientMessage(Component.literal("§bChaos Control!"), true);
                    }
                    case "yellow" -> {
                        Vec3 strike = player.position().add(player.getLookAngle().scale(10));
                        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
                        if (bolt != null) {
                            bolt.moveTo(strike.x, strike.y, strike.z);
                            level.addFreshEntity(bolt);
                        }
                    }
                    case "green" -> {
                        player.heal(8f);
                        player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 100, 1));
                    }
                    case "cyan" -> {
                        AABB box = player.getBoundingBox().inflate(10);
                        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box, en -> en != player)) {
                            e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 100, 9));
                        }
                    }
                    case "purple" -> {
                        player.setDeltaMovement(player.getDeltaMovement().add(0, 1.0, 0));
                        player.hurtMarked = true;
                        player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 80, 0));
                    }
                    case "white" -> {
                        player.removeAllEffects();
                        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 120, 3));
                    }
                }
                level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.8f, 1.3f);
                player.getCooldowns().addCooldown(this, 60);
            }
            return InteractionResultHolder.success(stack);
        }
    }

    // --- 7 Time Stones (Rewind Trail + Dramatic Time Stop) ---
    public static class TimeStoneItem extends Item {
        public TimeStoneItem() {
            super(new Item.Properties().stacksTo(1));
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            if (!level.isClientSide && player instanceof ServerPlayer sp) {
                ServerLevel sl = sp.serverLevel();

                if (player.isShiftKeyDown() && hasAll(player, ALL_TIME_STONES)) {
                    spawnRing(sl, player.getX(), player.getY() + 0.5, player.getZ(), 3.0, 30, ParticleTypes.PORTAL);
                    spawnRing(sl, player.getX(), player.getY() + 1.5, player.getZ(), 6.0, 44, ParticleTypes.REVERSE_PORTAL);
                    spawnRing(sl, player.getX(), player.getY() + 2.5, player.getZ(), 9.0, 52, ParticleTypes.SOUL_FIRE_FLAME);
                    sl.sendParticles(ParticleTypes.ENCHANT, player.getX(), player.getY() + 1.5, player.getZ(), 90, 5.0, 2.5, 5.0, 0.2);

                    AABB box = player.getBoundingBox().inflate(18);
                    for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box, en -> en != player)) {
                        e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 160, 254));
                        e.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 160, 9));
                        e.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, 160, 9));
                        e.addEffect(new MobEffectInstance(MobEffects.GLOWING, 160, 0));
                    }

                    player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 160, 3));
                    player.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, 160, 2));

                    level.playSound(null, player.getX(), player.getY(), player.getZ(),
                        SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(), SoundSource.PLAYERS, 1.0f, 0.5f);
                    level.playSound(null, player.getX(), player.getY(), player.getZ(),
                        SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.0f, 1.8f);

                    sendTitle(sp, "§d§l⌛ CHRONO OVERDRIVE ⌛", "§bTime Stopped • 8 Seconds");
                    player.getCooldowns().addCooldown(this, 160);
                } else {
                    Deque<Vec3> hist = POS_HISTORY.get(player.getUUID());
                    if (hist != null && !hist.isEmpty()) {
                        Vec3 back = hist.peekFirst();
                        sl.sendParticles(ParticleTypes.PORTAL, player.getX(), player.getY() + 1, player.getZ(), 20, 0.4, 0.6, 0.4, 0.1);
                        player.fallDistance = 0;
                        player.teleportTo(back.x, back.y, back.z);
                        level.playSound(null, back.x, back.y, back.z,
                            SoundEvents.CHORUS_FRUIT_TELEPORT, SoundSource.PLAYERS, 1f, 1.4f);
                        sp.displayClientMessage(Component.literal("§d⏪ Time Rewound!"), true);
                        player.getCooldowns().addCooldown(this, 80);
                    }
                }
            }
            return InteractionResultHolder.success(stack);
        }
    }

    // --- Shadow's Chaos Blaster ---
    public static class ShadowGunItem extends Item {
        public ShadowGunItem() {
            super(new Item.Properties().stacksTo(1));
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            if (!level.isClientSide) {
                Vec3 look = player.getLookAngle().normalize();
                SmallFireball bolt = new SmallFireball(level, player, look.scale(2.4));
                bolt.setPos(player.getX() + look.x * 1.2, player.getEyeY() - 0.1 + look.y * 1.2, player.getZ() + look.z * 1.2);
                level.addFreshEntity(bolt);
                level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 0.9f, 1.5f);
                player.getCooldowns().addCooldown(this, 8);
            }
            return InteractionResultHolder.success(stack);
        }
    }

    // --- Amy's Piko Piko Hammer ---
    public static class AmyHammerItem extends SwordItem {
        public AmyHammerItem() {
            super(Tiers.IRON, new Item.Properties().attributes(SwordItem.createAttributes(Tiers.IRON, 7, -2.8f)));
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            if (!level.isClientSide) {
                AABB box = player.getBoundingBox().inflate(5);
                for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box, en -> en != player)) {
                    e.hurt(level.damageSources().playerAttack(player), 6f);
                    Vec3 push = e.position().subtract(player.position()).normalize().scale(1.2);
                    e.setDeltaMovement(push.x, 0.9, push.z);
                    e.hurtMarked = true;
                }
                level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.7f, 1.2f);
                player.getCooldowns().addCooldown(this, 30);
            }
            return InteractionResultHolder.success(stack);
        }
    }

    // --- Shadow's Hover Shoes & Sonic's Speed Shoes ---
    public static class SpeedBootsItem extends ArmorItem {
        private final int speedAmp;

        public SpeedBootsItem(int speedAmp) {
            super(ArmorMaterials.NETHERITE, Type.BOOTS, new Item.Properties().stacksTo(1));
            this.speedAmp = speedAmp;
        }

        @Override
        public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
            if (!level.isClientSide && entity instanceof Player player) {
                if (player.getItemBySlot(EquipmentSlot.FEET) == stack) {
                    player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 40, speedAmp, false, false, true));
                    player.addEffect(new MobEffectInstance(MobEffects.JUMP, 40, 0, false, false, true));
                    player.fallDistance = 0f;
                }
            }
            super.inventoryTick(stack, level, entity, slot, selected);
        }
    }
}
