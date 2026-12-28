package com.example.prey;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.nbt.TagParser;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

class Chase {
    private enum Phase { RHYTHM, BREAKDOWN, HUNGER }
    private enum Move { LEFT, MIDDLE, RIGHT, JUMP }

    // Beat times in ticks (20 per second), detected from the song. Breakdown at 145 s.
    private static final int SONG_END = 2900;
    private static final int[] BEATS = {206,246,286,328,369,411,451,492,529,574,615,656,697,737,778,819,860,901,942,983,1024,1065,1106,1147,1187,1228,1249,1269,1290,1310,1331,1351,1371,1390,1409,1429,1450,1470,1491,1511,1532,1552,1572,1593,1614,1634,1655,1675,1696,1716,1736,1757,1777,1798,1818,1839,1859,1879,1897,1917,1937,1958,1978,1999,2019,2040,2060,2081,2101,2121,2142,2162,2183,2203,2224,2241,2261,2282,2302,2322,2342,2360,2381,2401,2421,2442,2463,2483,2503,2524,2544,2565,2585,2606,2626,2646,2667,2687,2708,2728,2749,2769,2790,2810,2831,2851};
    private static final Move[] CHART = {
        Move.LEFT, Move.MIDDLE, Move.RIGHT, Move.JUMP, Move.RIGHT, Move.LEFT, Move.JUMP, Move.MIDDLE };
    private static final ResourceLocation SONG = ResourceLocation.fromNamespaceAndPath("prey", "prey");

    private final ServerPlayer player;
    private final ServerLevel level;
    private final double x, startZ;
    private final int y;
    private Phase phase = Phase.RHYTHM;
    private Entity hunter;
    private int cue, judged;
    private int ticks, lastJump = -100;
    private double gap = 10, hunterZ, checkpoint, goal;

    Chase(ServerPlayer player) {
        this.player = player;
        this.level = player.serverLevel();
        this.x = player.blockPosition().getX() + 0.5;
        this.startZ = player.blockPosition().getZ() + 0.5;
        this.y = Math.min(player.blockPosition().getY() + 40, 250);
        buildRoad();
        moveTo(startZ);
        hunter = spawn(7301, startZ - gap, 3f);
        playSong();
    }

    private void buildRoad() {
        Block[] rainbow = { Blocks.RED_CONCRETE, Blocks.ORANGE_CONCRETE, Blocks.YELLOW_CONCRETE,
            Blocks.LIME_CONCRETE, Blocks.LIGHT_BLUE_CONCRETE, Blocks.BLUE_CONCRETE, Blocks.PURPLE_CONCRETE };
        for (int dz = -20; dz < 1700; dz++)
            for (int dx = -4; dx <= 4; dx++)
                level.setBlockAndUpdate(BlockPos.containing(x + dx, y, startZ + dz),
                    rainbow[Math.floorMod(dz / 2, rainbow.length)].defaultBlockState());
    }

    boolean tick() {
        if (!player.isAlive() || player.serverLevel() != level) return false;
        ticks++;
        player.fallDistance = 0;
        if (player.getY() > y + 1.3) lastJump = ticks;
        if (player.getY() < y - 3) { caught(); return true; }

        if (phase == Phase.RHYTHM) {
            rhythm();
            follow(player.getZ() - gap);
            if (gap <= 2) caught();
            else if (ticks >= SONG_END) breakdown();
        } else if (phase == Phase.BREAKDOWN) {
            if (ticks >= 100) hunger();
        } else {
            boolean lunge = ticks % 80 > 65;
            if (ticks > 40) follow(hunterZ + (lunge ? 0.45 : 0.23));
            if (player.getZ() - hunterZ < 1.8) caught();
            else if (player.getZ() >= goal) {
                title("You escaped!", "");
                return false;
            }
        }
        return true;
    }

    private void rhythm() {
        // Cue appears 1 second early, judged a few ticks after the beat
        if (cue < BEATS.length && ticks >= BEATS[cue] - 20) title(move(cue++).name(), "");
        if (judged >= BEATS.length || ticks < BEATS[judged] + 5) return;
        double side = player.getX() - x; // facing +Z, so left is +X
        boolean hit = switch (move(judged++)) {
            case LEFT -> side > 1.5;
            case RIGHT -> side < -1.5;
            case MIDDLE -> Math.abs(side) <= 1.5;
            case JUMP -> ticks - lastJump <= 12;
        };
        gap = hit ? Math.min(10, gap + 1) : gap - 3;
        player.displayClientMessage(Component.literal(hit ? "Good!" : "Miss!"), true);
    }

    private Move move(int beat) { return CHART[beat % CHART.length]; }

    private void breakdown() {
        phase = Phase.BREAKDOWN;
        ticks = 0;
        player.playNotifySound(SoundEvents.FIRE_EXTINGUISH, SoundSource.HOSTILE, 1, 0.6f);
        title("", "Wow, that bucket of bolts really needs a repair!", 80);
    }

    private void hunger() {
        phase = Phase.HUNGER;
        ticks = 0;
        checkpoint = player.getZ();
        goal = checkpoint + 500;
        // bite gaps out of the road
        for (int dz = 24; dz < 490; dz += 22)
            for (int len = 0; len < 2; len++)
                for (int dx = -4; dx <= 4; dx++)
                    level.setBlockAndUpdate(BlockPos.containing(x + dx, y, checkpoint + dz + len),
                        Blocks.AIR.defaultBlockState());
        startHunger();
    }

    private void startHunger() {
        ticks = 0;
        hunter.discard();
        hunter = spawn(7302, checkpoint - 12, 4f);
        title("RUN!", "");
    }

    private void caught() {
        player.playNotifySound(SoundEvents.GENERIC_EAT, SoundSource.HOSTILE, 1, 0.5f);
        title("CAUGHT!", "");
        if (phase == Phase.HUNGER) {
            moveTo(checkpoint);
            startHunger();
        } else {
            phase = Phase.RHYTHM;
            ticks = 0;
            gap = 10;
            cue = judged = 0;
            lastJump = -100;
            moveTo(startZ);
            follow(startZ - gap);
            player.connection.send(new ClientboundStopSoundPacket(SONG, SoundSource.RECORDS));
            playSong();
        }
    }

    // A flat sprite that always turns to face the player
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

    private void follow(double z) {
        hunterZ = z;
        hunter.teleportTo(x, y + 1, z);
        if (phase == Phase.RHYTHM)
            level.sendParticles(ParticleTypes.FLAME, x, y + 2.5, z + 0.8, 4, 0.3, 0.3, 0.1, 0.01);
    }

    private void moveTo(double z) { player.teleportTo(level, x, y + 1, z, 0, 0); }

    private void playSong() {
        player.playNotifySound(SoundEvent.createVariableRangeEvent(SONG), SoundSource.RECORDS, 1, 1);
    }

    private void title(String big, String small) { title(big, small, 14); }

    private void title(String big, String small, int stay) {
        player.connection.send(new ClientboundSetTitlesAnimationPacket(0, stay, 4));
        player.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal(small)));
        player.connection.send(new ClientboundSetTitleTextPacket(Component.literal(big)));
    }

    void end() {
        hunter.discard();
        player.connection.send(new ClientboundStopSoundPacket(SONG, SoundSource.RECORDS));
    }
}
