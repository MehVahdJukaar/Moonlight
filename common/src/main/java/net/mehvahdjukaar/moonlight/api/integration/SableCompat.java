package net.mehvahdjukaar.moonlight.api.integration;

import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.companion.SubLevelAccess;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import net.mehvahdjukaar.moonlight.api.util.math.MthUtils;
import net.mehvahdjukaar.moonlight.core.CompatHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Position;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.List;

///shared sable compat class. Since we bundle sable helper so we dont need to copy paste this in every mod
///still need to import the JIJ tho
public class SableCompat {

    public static Vec3 projectOutOfSubLevel(Level level, Vec3 pos) {
        if (!CompatHandler.SABLE) {
            return pos;
        }
        return SableCompanion.INSTANCE.projectOutOfSubLevel(level, (Position) pos);
    }

    public static boolean isOnSubLevel(Level level, BlockPos pos) {
        return CompatHandler.SABLE && SableCompanion.INSTANCE.isInPlotGrid(level, pos);
    }

    /**
     * Bridges a block entity and an entity that might not share the same space, like a block on a ship and a mob
     * standing outside of it. Their raw coordinates are in different frames so you can't compare them directly
     */
    public static SubLevelTransform subLevelsBetween(BlockEntity blockEntity, Entity entity) {
        if (!CompatHandler.SABLE) {
            return SubLevelTransform.SAME_SPACE;
        }
        SableCompanion sable = SableCompanion.INSTANCE;
        return new SubLevelTransform(sable.getContaining(blockEntity), sable.getContaining(entity));
    }

    public static SubLevelTransform subLevelsBetween(Level level, BlockPos blockPos, Entity entity) {
        if (!CompatHandler.SABLE) {
            return SubLevelTransform.SAME_SPACE;
        }
        SableCompanion sable = SableCompanion.INSTANCE;
        return new SubLevelTransform(sable.getContaining(level, blockPos), sable.getContaining(entity));
    }

    public static final class SubLevelTransform {
        private static final SubLevelTransform SAME_SPACE = new SubLevelTransform(null, null);

        @Nullable
        private final SubLevelAccess blockSubLevel;
        @Nullable
        private final SubLevelAccess entitySubLevel;
        private final boolean sameSpace;

        private SubLevelTransform(@Nullable SubLevelAccess blockSubLevel, @Nullable SubLevelAccess entitySubLevel) {
            this.blockSubLevel = blockSubLevel;
            this.entitySubLevel = entitySubLevel;
            this.sameSpace = blockSubLevel == entitySubLevel ||
                    (blockSubLevel != null && entitySubLevel != null &&
                            blockSubLevel.getUniqueId().equals(entitySubLevel.getUniqueId()));
        }

        public AABB entityBoxToBlockSpace(AABB entityBox) {
            if (sameSpace) return entityBox;
            BoundingBox3d box = new BoundingBox3d(entityBox);
            if (entitySubLevel != null) box.transform(entitySubLevel.logicalPose());
            if (blockSubLevel != null) box.transformInverse(blockSubLevel.logicalPose());
            return new AABB(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ);
        }

        public Vec3 entityPointToBlockSpace(Vec3 point) {
            if (sameSpace) return point;
            Vector3d p = new Vector3d(point.x, point.y, point.z);
            if (entitySubLevel != null) entitySubLevel.logicalPose().transformPosition(p);
            if (blockSubLevel != null) blockSubLevel.logicalPose().transformPositionInverse(p);
            return new Vec3(p.x, p.y, p.z);
        }

        public Vec3 directionToEntitySpace(Vec3 direction) {
            if (sameSpace) return direction;
            Vector3d dir = new Vector3d(direction.x, direction.y, direction.z);
            if (blockSubLevel != null) blockSubLevel.logicalPose().transformNormal(dir);
            if (entitySubLevel != null) entitySubLevel.logicalPose().transformNormalInverse(dir);
            return new Vec3(dir.x, dir.y, dir.z);
        }
    }

    public static BlockHitResult sweepIncludingSubLevels(Entity entity, Vec3 movement, double maxStep,
                                                         BlockHitResult ownSpaceHit) {
        double length = movement.length();
        if (length < 1.0E-7) return ownSpaceHit;

        SableCompanion sable = SableCompanion.INSTANCE;
        Level level = entity.level();
        Vec3 start = entity.position();
        Vec3 end = start.add(movement);

        SubLevelAccess origin = sable.getContaining(entity);
        Pose3dc originPose = origin == null ? null : origin.logicalPose();
        Vec3 worldStart = originPose == null ? start : originPose.transformPosition(start);
        Vec3 worldEnd = originPose == null ? end : originPose.transformPosition(end);

        AABB box = entity.getBoundingBox();
        double margin = Math.max(box.getXsize(), Math.max(box.getYsize(), box.getZsize()));
        BoundingBox3d sweptArea = new BoundingBox3d(worldStart, (Position) worldEnd).expand(margin);

        List<Pose3dc> frames = new ArrayList<>();
        if (originPose != null) frames.add(null);
        for (SubLevelAccess subLevel : sable.getAllIntersecting(level, sweptArea)) {
            if (!isSameSubLevel(subLevel, origin)) frames.add(subLevel.logicalPose());
        }

        BlockHitResult best = ownSpaceHit;
        double bestFraction = hitFraction(start, length, ownSpaceHit);

        for (Pose3dc pose : frames) {
            Vec3 frameStart = pose == null ? worldStart : pose.transformPositionInverse(worldStart);
            Vec3 frameEnd = pose == null ? worldEnd : pose.transformPositionInverse(worldEnd);
            Vec3 frameMovement = frameEnd.subtract(frameStart);
            AABB frameBox = box.move(frameStart.subtract(start));

            BlockHitResult hit = MthUtils.collideWithSweptAABB(frameStart, frameBox, frameMovement, level, maxStep);
            if (hit.getType() == HitResult.Type.MISS) continue;

            double fraction = hitFraction(frameStart, frameMovement.length(), hit);
            if (fraction < bestFraction) {
                bestFraction = fraction;
                best = new BlockHitResult(start.add(movement.scale(fraction)), hit.getDirection(),
                        hit.getBlockPos(), hit.isInside());
            }
        }
        return best;
    }

    private static double hitFraction(Vec3 start, double length, BlockHitResult hit) {
        if (hit.getType() == HitResult.Type.MISS || length < 1.0E-7) return 1;
        return Math.min(1, hit.getLocation().distanceTo(start) / length);
    }

    private static boolean isSameSubLevel(SubLevelAccess a, @Nullable SubLevelAccess b) {
        return b != null && (a == b || a.getUniqueId().equals(b.getUniqueId()));
    }
}
