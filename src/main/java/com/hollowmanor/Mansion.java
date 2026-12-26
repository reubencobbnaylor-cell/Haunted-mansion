package com.hollowmanor;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;

/** Finds the mansion around a position and works out where its front door and crying room are. */
public final class Mansion {
    public static final ResourceLocation ID = new ResourceLocation(HollowManor.MODID, "mansion");

    public static final class Info {
        public BlockPos frontDoor;      // the lower half of the front door
        public Direction doorFacing;    // the way the door faces: outside
        public Vec3 cryPos;             // where the crying man sits (on the bed)
        public int cryFloorY;
        public float cryYaw;            // the way he faces while sitting: along the bed, towards the foot
    }

    private static final Map<String, Info> CACHE = new HashMap<>();

    private Mansion() {
    }

    public static StructureStart startAt(ServerLevel level, BlockPos pos) {
        Structure s = level.registryAccess().registryOrThrow(Registries.STRUCTURE).get(ID);
        if (s == null) {
            return null;
        }
        StructureStart st = level.structureManager().getStructureAt(pos, s);
        return st != null && st.isValid() ? st : null;
    }

    public static Info info(ServerLevel level, StructureStart start) {
        BoundingBox bb = start.getBoundingBox();
        String key = level.dimension().location() + "@" + bb.minX() + "," + bb.minZ();
        Info cached = CACHE.get(key);
        if (cached != null) {
            return cached;
        }
        Info info = new Info();
        boolean complete = true;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int x = bb.minX(); x <= bb.maxX(); x++) {
            for (int z = bb.minZ(); z <= bb.maxZ(); z++) {
                if (!level.isLoaded(m.set(x, bb.minY(), z))) {
                    complete = false;
                    continue;
                }
                for (int y = bb.minY(); y <= bb.maxY(); y++) {
                    m.set(x, y, z);
                    BlockState st = level.getBlockState(m);
                    if (st.is(Registry.MARKER.get())) {
                        if (st.getValue(ManorMarkerBlock.KIND) == 0) {
                            info.frontDoor = findDoorBelow(level, m.immutable());
                        } else {
                            info.cryPos = bedCenter(level, m.above());
                            Direction toFoot = lastBedDir.getOpposite();
                            info.cryYaw = (float) (Math.atan2(-toFoot.getStepX(), toFoot.getStepZ()) * (180.0D / Math.PI));
                        }
                    }
                }
            }
        }
        if (info.frontDoor != null) {
            BlockState d = level.getBlockState(info.frontDoor);
            info.doorFacing = d.getBlock() instanceof DoorBlock ? d.getValue(DoorBlock.FACING) : Direction.NORTH;
        }
        if (complete && info.frontDoor != null && info.cryPos != null) {
            CACHE.put(key, info);
        }
        return info;
    }

    private static BlockPos findDoorBelow(ServerLevel level, BlockPos marker) {
        for (int dy = 1; dy <= 5; dy++) {
            BlockPos p = marker.below(dy);
            BlockState s = level.getBlockState(p);
            if (s.getBlock() instanceof DoorBlock && s.getValue(DoorBlock.HALF) == net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER) {
                return p;
            }
        }
        return marker.below(3);
    }

    private static Direction lastBedDir = Direction.EAST;

    private static Vec3 bedCenter(ServerLevel level, BlockPos foot) {
        BlockState s = level.getBlockState(foot);
        double x = foot.getX() + 0.5;
        double z = foot.getZ() + 0.5;
        if (s.getBlock() instanceof BedBlock) {
            for (Direction d : Direction.Plane.HORIZONTAL) {
                BlockState n = level.getBlockState(foot.relative(d));
                if (n.getBlock() instanceof BedBlock && n.getValue(BedBlock.PART) == BedPart.HEAD) {
                    x += d.getStepX() * 0.5;
                    z += d.getStepZ() * 0.5;
                    lastBedDir = d;
                }
            }
        }
        return new Vec3(x, foot.getY() + 0.5625, z);
    }
}
