package com.example.prey;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.network.protocol.game.ClientboundStopSoundPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

class Chase {
    private enum Phase { RHYTHM, BREAKDOWN, HUNGER }
    private enum Move { LEFT, MIDDLE, RIGHT, JUMP }

    // Beat times in ticks (20 per second), detected from the song. Breakdown at 145 s.
    private static final int SONG_END = 2900;
    public static final int[] BEATS = {206,246,286,328,369,411,451,492,529,574,615,656,697,737,778,819,860,901,942,983,1024,1065,1106,1147,1187,1228,1249,1269,1290,1310,1331,1351,1371,1390,1409,1429,1450,1470,1491,1511,1532,1552,1572,1593,1614,1634,1655,1675,1696,1716,1736,1757,1777,1798,1818,1839,1859,1879,1897,1917,1937,1958,1978,1999,2019,2040,2060,2081,2101,2121,2142,2162,2183,2203,2224,2241,2261,2282,2302,2322,2342,2360,2381,2401,2421,2442,2463,2483,2503,2524,2544,2565,2585,2606,2626,2646,2667,2687,2708,2728,2749,2769,2790,2810,2831,2851};
    private static final Move[] CHART = {
        Move.LEFT, Move.MIDDLE, Move.RIGHT, Move.JUMP, Move.RIGHT, Move.LEFT, Move.JUMP, Move.MIDDLE
    };
    private static final ResourceLocation SONG = ResourceLocation.fromNamespaceAndPath("prey", "prey");

    private final ServerPlayer player;
    private final ServerLevel level;
    private final double x, startZ;
    private final int y;
    private final Random random = new Random();

    private Phase phase = Phase.RHYTHM;
    private Entity hunter;
    private final List<RingMarker> ringsList = new ArrayList<>();

    private int cue, judged;
    private int ticks, lastJump = -100;
    private int ringCount = 5;
    private int combo = 0;
    private int hitCooldown = 0;
    private double gap = 10, hunterZ, checkpoint, goal;

    private record RingMarker(Entity entity, double rx, double rz) {}

    Chase(ServerPlayer player) {
        this.player = player;
        this.level = player.serverLevel();
        this.x = player.blockPosition().getX() + 0.5;
        this.startZ = player.blockPosition().getZ() + 0.5;
        this.y = Math.min(player.blockPosition().getY() + 40, 250);

        buildRoad();
        spawnRingsAlongRoad(startZ + 18, startZ + 1600, 14);
        moveTo(startZ);
        hunter = spawn(7301, startZ - gap, 3f);
        playSong();

        PreyHudClient.ACTIVE = true;
        PreyHudClient.CURRENT_TICK = 0;

        // Intro voiceline
        say("§c[Furnace] §7Target locked. Preparing to roast...");
        title("§b§lSTARDUST SPEEDWAY", "§eCollect Rings • Follow the Beats!", 50);
    }

    private void buildRoad() {
        for (int dz = -20; dz < 1700; dz++) {
            double z = startZ + dz;

            // Main highway deck
            for (int dx = -4; dx <= 4; dx++) {
                Block block;
                if (dx == -4 || dx == 4) {
                    block = (Math.floorMod(dz, 4) < 2) ? Blocks.GOLD_BLOCK : Blocks.LIGHT_BLUE_CONCRETE;
                } else if (dx == -2 || dx == 2) {
                    block = (Math.floorMod(dz, 4) < 2) ? Blocks.CYAN_CONCRETE : Blocks.DEEPSLATE_TILES;
                } else {
                    block = (Math.floorMod(dz, 6) == 0) ? Blocks.POLISHED_BLACKSTONE : Blocks.POLISHED_DEEPSLATE;
                }
                level.setBlockAndUpdate(BlockPos.containing(x + dx, y, z), block.defaultBlockState());
            }

            // Elevated purple glass side rails
            if (Math.floorMod(dz, 2) == 0) {
                level.setBlockAndUpdate(BlockPos.containing(x - 5, y + 1, z), Blocks.PURPLE_STAINED_GLASS_PANE.defaultBlockState());
                level.setBlockAndUpdate(BlockPos.containing(x + 5, y + 1, z), Blocks.PURPLE_STAINED_GLASS_PANE.defaultBlockState());
            }

            // Streetlamp pillars every 12 blocks
            if (Math.floorMod(dz, 12) == 0) {
                for (int h = 1; h <= 4; h++) {
                    level.setBlockAndUpdate(BlockPos.containing(x - 5, y + h, z), Blocks.IRON_BARS.defaultBlockState());
                    level.setBlockAndUpdate(BlockPos.containing(x + 5, y + h, z), Blocks.IRON_BARS.defaultBlockState());
                }
                Block light = (Math.floorMod(dz, 24) == 0) ? Blocks.SEA_LANTERN : Blocks.REDSTONE_LAMP;
                level.setBlockAndUpdate(BlockPos.containing(x - 4, y + 4, z), light.defaultBlockState());
                level.setBlockAndUpdate(BlockPos.containing(x + 4, y + 4, z), light.defaultBlockState());
            }

            // Overhead Stardust Speedway neon arches every 24 blocks
            if (Math.floorMod(dz, 24) == 0 && dz > 0) {
                for (int dx = -5; dx <= 5; dx++) {
                    Block arch = (Math.abs(dx) <= 1) ? Blocks.SEA_LANTERN : Blocks.PURPUR_BLOCK;
                    level.setBlockAndUpdate(BlockPos.containing(x + dx, y + 5, z), arch.defaultBlockState());
                }
            }
        }
    }

    private void spawnRingsAlongRoad(double fromZ, double toZ, int spacing) {
        double[] lanes = { x + 2.5, x, x - 2.5 };
        for (double rz = fromZ; rz < toZ; rz += spacing) {
            double rx = lanes[random.nextInt(lanes.length)];
            Entity ring = spawnRingSprite(rx, rz);
            ringsList.add(new RingMarker(ring, rx, rz));
        }
    }

    boolean tick() {
        if (!player.isAlive() || player.serverLevel() != level) return false;
        ticks++;
        PreyHudClient.ACTIVE = (phase == Phase.RHYTHM);
        PreyHudClient.CURRENT_TICK = ticks;

        if (hitCooldown > 0) hitCooldown--;
        player.fallDistance = 0;

        // Keep fast-paced Speed effect active
        int speedAmp = (phase == Phase.HUNGER) ? 1 : 0; // Speed I in Rhythm, Speed II in Hunger
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 40, speedAmp, false, false, true));

        if (player.getY() > y + 1.3) lastJump = ticks;
        if (player.getY() < y - 3) { caught(); return true; }

        collectRings();

        if (phase == Phase.RHYTHM) {
            rhythm();
            follow(player.getZ() - gap);
            if (gap <= 2.2) {
                onHit(4.0f, "§cFurnace caught you!");
                gap = Math.min(6, gap + 3);
            } else if (ticks >= SONG_END) {
                breakdown();
            }
        } else if (phase == Phase.BREAKDOWN) {
            if (ticks >= 100) hunger();
        } else {
            boolean lunge = ticks % 80 > 62;
            double speed = lunge ? 0.42 : 0.28;
            if (ticks > 40) follow(hunterZ + speed);
            if (player.getZ() - hunterZ < 2.0) {
                onHit(6.0f, "§4§lSTARVED got you!");
            } else if (player.getZ() >= goal) {
                win();
                return false;
            }
        }

        // Update Action Bar HUD
        String hud = "§eRings: §f" + ringCount + "   §7|   §bCombo: §f" + combo + "   §7|   §cGap: §f" + String.format("%.1f", Math.max(0, gap));
        player.displayClientMessage(Component.literal(hud), true);
        return true;
    }

    private void collectRings() {
        Iterator<RingMarker> it = ringsList.iterator();
        while (it.hasNext()) {
            RingMarker rm = it.next();
            if (rm.entity.isRemoved()) {
                it.remove();
                continue;
            }
            if (Math.abs(player.getX() - rm.rx) < 1.3 && Math.abs(player.getZ() - rm.rz) < 1.4 && Math.abs(player.getY() - (y + 1)) < 2.0) {
                ringCount++;
                level.sendParticles(ParticleTypes.WAX_ON, rm.rx, y + 1.6, rm.rz, 6, 0.2, 0.2, 0.2, 0.05);
                player.playNotifySound(SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.8f, 1.8f);
                rm.entity.discard();
                it.remove();
            }
        }
    }

    private void onHit(float damage, String msg) {
        if (hitCooldown > 0) return;
        hitCooldown = 35; // brief invulnerability
        combo = 0;

        player.setDeltaMovement(player.getDeltaMovement().add(0, 0.25, 0.6));
        player.hurtMarked = true;

        if (ringCount > 0) {
            int lost = Math.min(ringCount, 5);
            ringCount -= lost;
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, player.getX(), player.getY() + 1, player.getZ(), 18, 0.5, 0.5, 0.5, 0.1);
            player.playNotifySound(SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0f, 0.5f);
            say(msg + " §e(Dropped " + lost + " Rings!)");
        } else {
            player.hurt(level.damageSources().magic(), damage);
            player.playNotifySound(SoundEvents.GENERIC_EAT, SoundSource.HOSTILE, 1.0f, 0.5f);
            say(msg + " §c(-" + (int)(damage / 2) + " Hearts!)");
            if (!player.isAlive()) {
                caught();
            }
        }
    }

    private void rhythm() {
        // Cue appears 1 second early, judged a few ticks after the beat
        if (cue < BEATS.length && ticks >= BEATS[cue] - 20) {
            Move m = move(cue++);
            String cueText = switch (m) {
                case LEFT -> "§b§l◀ LEFT";
                case MIDDLE -> "§e§l▲ MIDDLE";
                case RIGHT -> "§d§l▶ RIGHT";
                case JUMP -> "§a§l⬆ JUMP";
            };
            title(cueText, "", 16);
        }

        if (judged >= BEATS.length || ticks < BEATS[judged] + 5) return;
        double side = player.getX() - x; // facing +Z, so left is +X
        boolean hit = switch (move(judged++)) {
            case LEFT -> side > 1.5;
            case RIGHT -> side < -1.5;
            case MIDDLE -> Math.abs(side) <= 1.5;
            case JUMP -> ticks - lastJump <= 14;
        };

        if (hit) {
            combo++;
            gap = Math.min(11, gap + 1.0);
            player.playNotifySound(SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.PLAYERS, 0.6f, 1.4f);
        } else {
            combo = 0;
            gap -= 2.5;
            player.playNotifySound(SoundEvents.NOTE_BLOCK_BASS.value(), SoundSource.HOSTILE, 0.8f, 0.6f);
        }
    }

    private Move move(int beat) { return CHART[beat % CHART.length]; }

    private void breakdown() {
        phase = Phase.BREAKDOWN;
        ticks = 0;
        PreyHudClient.ACTIVE = false;
        player.playNotifySound(SoundEvents.FIRE_EXTINGUISH, SoundSource.HOSTILE, 1, 0.6f);
        say("§4[Starved] §o\"Wow, that bucket of bolts really needs a repair...\"");
        title("§4§lHE IS COMING...", "§7\"I love that hedgehog!\"", 80);
    }

    private void hunger() {
        phase = Phase.HUNGER;
        ticks = 0;
        checkpoint = player.getZ();
        goal = checkpoint + 500;

        for (int dz = 24; dz < 490; dz += 22) {
            for (int len = 0; len < 2; len++) {
                for (int dx = -4; dx <= 4; dx++) {
                    level.setBlockAndUpdate(BlockPos.containing(x + dx, y, checkpoint + dz + len),
                        Blocks.AIR.defaultBlockState());
                }
            }
            if (dz % 44 == 24) {
                int obsX = random.nextInt(3) - 1;
                int center = obsX * 2;
                level.setBlockAndUpdate(BlockPos.containing(x + center, y + 1, checkpoint + dz + 10), Blocks.MAGMA_BLOCK.defaultBlockState());
                level.setBlockAndUpdate(BlockPos.containing(x + center, y + 2, checkpoint + dz + 10), Blocks.REDSTONE_BLOCK.defaultBlockState());
            }
        }
        startHunger();
    }

    private void startHunger() {
        ticks = 0;
        hunter.discard();
        hunter = spawn(7302, checkpoint - 12, 4f);
        say("§4[Starved] §c\"FIGHT OR FLIGHT! RUN!\"");
        title("§4§lRUN!", "§eDodge the gaps & magma!", 30);
    }

    private void win() {
        PreyHudClient.ACTIVE = false;
        player.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0f, 1.0f);
        title("§e§lYOU ESCAPED!", "§aStardust Speedway Cleared!", 80);
        say("§e★ Victory! §aYou outran Starved and Furnace! Reward added to inventory.");
        player.getInventory().add(new ItemStack(Items.EMERALD, 7));
        player.getInventory().add(new ItemStack(Items.GOLDEN_APPLE, 3));
    }

    private void caught() {
        player.playNotifySound(SoundEvents.GENERIC_EAT, SoundSource.HOSTILE, 1, 0.5f);
        title("§4§lCAUGHT!", "", 30);
        if (phase == Phase.HUNGER) {
            moveTo(checkpoint);
            startHunger();
        } else {
            phase = Phase.RHYTHM;
            ticks = 0;
            gap = 10;
            ringCount = 5;
            combo = 0;
            cue = judged = 0;
            lastJump = -100;
            PreyHudClient.ACTIVE = true;
            PreyHudClient.CURRENT_TICK = 0;
            moveTo(startZ);
            follow(startZ - gap);
            player.connection.send(new ClientboundStopSoundPacket(SONG, SoundSource.RECORDS));
            playSong();
        }
    }

    // A flat sprite that always turns to face the player (keeps your working Furnace & Starved sprites)
    private Entity spawn(int model, double z, float size) {
        String nbt = "{id:'minecraft:item_display',billboard:'vertical',teleport_duration:2,"
            + "item:{id:'minecraft:paper',count:1,components:{'minecraft:custom_model_data':" + model + "}},"
            + "transformation:{translation:[0f," + size / 2 + "f,0f],scale:[" + size + "f," + size + "f," + size + "f],"
            + "left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f]}}";
        Entity sprite;
        try {
            sprite = EntityType.loadEntityRecursive(TagParser.parseTag(nbt), level, e -> e);
        } catch (CommandSyntaxException e) {
            throw new IllegalStateException(e);
        }
        sprite.moveTo(x, y + 1, z, 0, 0);
        level.addFreshEntity(sprite);
        hunterZ = z;
        return sprite;
    }

    private Entity spawnRingSprite(double rx, double rz) {
        String nbt = "{id:'minecraft:item_display',billboard:'vertical',"
            + "item:{id:'minecraft:gold_nugget',count:1},"
            + "transformation:{translation:[0f,0.9f,0f],scale:[1.1f,1.1f,1.1f],"
            + "left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f]}}";
        Entity sprite;
        try {
            sprite = EntityType.loadEntityRecursive(TagParser.parseTag(nbt), level, e -> e);
        } catch (CommandSyntaxException e) {
            throw new IllegalStateException(e);
        }
        sprite.moveTo(rx, y + 1, rz, 0, 0);
        level.addFreshEntity(sprite);
        return sprite;
    }

    private void follow(double z) {
        hunterZ = z;
        hunter.teleportTo(x, y + 1, z);
        if (phase == Phase.RHYTHM)
            level.sendParticles(ParticleTypes.FLAME, x, y + 2.5, z + 0.8, 5, 0.3, 0.3, 0.1, 0.01);
        else
            level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, x, y + 2.5, z + 0.8, 6, 0.4, 0.4, 0.1, 0.02);
    }

    private void moveTo(double z) { player.teleportTo(level, x, y + 1, z, 0, 0); }

    private void playSong() {
        player.playNotifySound(SoundEvent.createVariableRangeEvent(SONG), SoundSource.RECORDS, 1, 1);
    }

    private void say(String text) {
        player.sendSystemMessage(Component.literal(text));
    }

    private void title(String big, String small, int stay) {
        player.connection.send(new ClientboundSetTitlesAnimationPacket(0, stay, 4));
        player.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal(small)));
        player.connection.send(new ClientboundSetTitleTextPacket(Component.literal(big)));
    }

    void end() {
        PreyHudClient.ACTIVE = false;
        hunter.discard();
        for (RingMarker rm : ringsList) {
            if (!rm.entity.isRemoved()) rm.entity.discard();
        }
        ringsList.clear();
        player.connection.send(new ClientboundStopSoundPacket(SONG, SoundSource.RECORDS));
    }
}
