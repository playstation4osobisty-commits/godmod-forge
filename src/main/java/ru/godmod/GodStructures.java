package ru.godmod;

import com.mojang.datafixers.util.Pair;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;

final class GodStructures {
    record Target(String id, boolean underground) {}
    private GodStructures() {}

    static Target find(String l, String[] w) {
        boolean temple = GodChatHandler.has(l, "храм", "пирамид");
        if (GodChatHandler.has(l, "древний город", "древнем городе", "ancient city")) return new Target("ancient_city", true);
        if (GodChatHandler.has(l, "деревн")) return new Target("village", false);
        if (GodChatHandler.has(l, "крепост") && GodChatHandler.has(l, "незер", "адск")) return new Target("fortress", true);
        if (GodChatHandler.has(l, "крепост", "stronghold") || GodChatHandler.is(w, "энд")) return new Target("stronghold", true);
        if (GodChatHandler.has(l, "особняк")) return new Target("mansion", false);
        if (GodChatHandler.has(l, "аванпост", "outpost")) return new Target("pillager_outpost", false);
        if (temple && GodChatHandler.has(l, "пустын")) return new Target("desert_pyramid", false);
        if (temple && GodChatHandler.has(l, "джунгл")) return new Target("jungle_pyramid", false);
        if (GodChatHandler.has(l, "монумент", "океанский храм")) return new Target("monument", false);
        if (GodChatHandler.has(l, "шахт")) return new Target("mineshaft", true);
        if (GodChatHandler.has(l, "бастион")) return new Target("bastion_remnant", true);
        if (GodChatHandler.has(l, "руины троп", "trail ruins")) return new Target("trail_ruins", true);
        if (GodChatHandler.has(l, "руины океана", "океанские руины")) return new Target("ocean_ruin", false);
        return null;
    }

    static void teleport(ServerPlayer player, Target target) {
        ServerLevel level = player.serverLevel();
        boolean nether = target.id().equals("fortress") || target.id().equals("bastion_remnant");
        if (level.dimension() != (nether ? Level.NETHER : Level.OVERWORLD)) {
            GodChatHandler.tell(player, nether ? "Это есть только в Незере. Сначала отправляйся туда."
                    : "Это есть только в обычном мире.");
            return;
        }

        Registry<Structure> registry = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        HolderSet<Structure> set = switch (target.id()) {
            case "village" -> registry.getTag(StructureTags.VILLAGE).orElseThrow();
            case "mineshaft" -> registry.getTag(StructureTags.MINESHAFT).orElseThrow();
            case "ocean_ruin" -> registry.getTag(StructureTags.OCEAN_RUIN).orElseThrow();
            default -> HolderSet.direct(registry.getHolderOrThrow(
                    ResourceKey.create(Registries.STRUCTURE, new ResourceLocation(target.id()))));
        };

        Pair<BlockPos, Holder<Structure>> found = level.getChunkSource().getGenerator()
                .findNearestMapStructure(level, set, player.blockPosition(), 100, false);
        if (found == null) {
            GodChatHandler.tell(player, "Не удалось найти структуру поблизости.");
            return;
        }

        BlockPos at = found.getFirst();
        BlockPos spot = target.underground() ? insideStructure(level, at, found.getSecond().value()) : surface(level, at);
        player.teleportTo(level, spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, player.getYRot(), player.getXRot());
        player.fallDistance = 0;
        GodChatHandler.tell(player, "Готово.");
    }

    private static BlockPos surface(ServerLevel level, BlockPos p) {
        level.getChunk(p.getX() >> 4, p.getZ() >> 4); // generate before asking for the height
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p.getX(), p.getZ());
        return new BlockPos(p.getX(), y, p.getZ());
    }

    /** The located position has no useful height, so look for a safe floor inside the structure. */
    private static BlockPos insideStructure(ServerLevel level, BlockPos at, Structure structure) {
        StructureStart start = level.getChunk(at.getX() >> 4, at.getZ() >> 4, ChunkStatus.STRUCTURE_STARTS)
                .getStartForStructure(structure);
        if (start == null || !start.isValid()) return surface(level, at);

        BoundingBox box = start.getBoundingBox();
        BlockPos center = box.getCenter();
        for (int r = 0; r <= 32; r += 4) {
            for (int dx = -r; dx <= r; dx += 4) {
                for (int dz = -r; dz <= r; dz += 4) {
                    if (r != 0 && Math.abs(dx) != r && Math.abs(dz) != r) continue;
                    for (int y = box.minY() + 1; y < box.maxY(); y++) {
                        BlockPos p = new BlockPos(center.getX() + dx, y, center.getZ() + dz);
                        if (level.getBlockState(p.below()).isFaceSturdy(level, p.below(), Direction.UP)
                                && free(level, p) && free(level, p.above())) return p;
                    }
                }
            }
        }
        // Nothing safe: carve a small pocket so the player does not suffocate
        level.setBlockAndUpdate(center.below(), Blocks.OBSIDIAN.defaultBlockState());
        level.setBlockAndUpdate(center, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(center.above(), Blocks.AIR.defaultBlockState());
        return center;
    }

    private static boolean free(ServerLevel level, BlockPos p) {
        BlockState s = level.getBlockState(p);
        return s.getCollisionShape(level, p).isEmpty() && s.getFluidState().isEmpty();
    }
}
