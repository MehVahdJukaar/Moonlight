package net.mehvahdjukaar.moonlight.api.integration;

import dev.ryanhcode.sable.companion.ClientSubLevelAccess;
import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.companion.SubLevelAccess;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import dev.ryanhcode.sable.companion.math.Pose3d;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import net.mehvahdjukaar.moonlight.api.util.math.MthUtils;
import net.mehvahdjukaar.moonlight.core.CompatHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Position;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;

///shared sable compat class. Since we bundle sable helper so we dont need to copy paste this in every mod
///still need to import the JIJ tho
public class SableCompat {

    private static final Pose3dc WORLD = new Pose3d();

    public record WorldPose(Vec3 pos, Quaternionf orientation, float scale, boolean onSubLevel) {
    }

    public static boolean isOnSubLevel(Level level, BlockPos pos) {
        return CompatHandler.SABLE && SableCompanion.INSTANCE.isInPlotGrid(level, pos);
    }

    /**
     * True when sublevel that owns this pos is unloaded or gone.
     */
    public static boolean isUnresolvedPlot(Level level, BlockPos pos) {
        return isOnSubLevel(level, pos) && getContaining(level, pos.getCenter()) == null;
    }

    //current tick pose

    public static Vec3 projectOutOfSubLevel(Level level, Vec3 pos) {
        if (!CompatHandler.SABLE) {
            return pos;
        }
        return SableCompanion.INSTANCE.projectOutOfSubLevel(level, (Position) pos);
    }

    public static Vec3 rotateOutOfSubLevel(Level level, BlockPos pos, Vec3 dir) {
        return logicalPose(getContaining(level, pos.getCenter())).transformNormal(dir);
    }

    public static Quaternionf rotateOutOfSubLevel(Level level,BlockPos pos, Quaternionf rot) {
        return new Quaternionf(logicalPose(getContaining(level, pos.getCenter())).orientation()).mul(rot);
    }

    //interpolated pose, for rendering

    //client only
    public static WorldPose projectOutOfSubLevel(Vec3 pos) {
        ClientSubLevelAccess subLevel;
        if (CompatHandler.SABLE) {
            subLevel = SableCompanion.INSTANCE.getContainingClient(pos);
        } else {
            subLevel = null;
        }
        if (subLevel == null) {
            return new WorldPose(pos, new Quaternionf(), 1, false);
        }
        Pose3dc p = subLevel.renderPose();
        return new WorldPose(p.transformPosition(pos), new Quaternionf(p.orientation()), (float) p.scale().x(), true);
    }


    public static WorldPose projectOutOfSubLevel(BlockEntity be, Vec3 pos, Quaternionf orientation,
                                                 float partialTicks) {
        Pose3dc pose = renderPose(getContaining(be), partialTicks);
        return new WorldPose(pose.transformPosition(pos),
                new Quaternionf(pose.orientation()).mul(orientation), (float) pose.scale().x(), pose != WORLD);
    }

    public static Vec3 projectOutOfSubLevel(BlockEntity be, Vec3 pos, float partialTicks) {
        return renderPose(getContaining(be), partialTicks).transformPosition(pos);
    }

    public static Vec3 projectIntoSubLevel(BlockEntity be, Vec3 worldPos, float partialTicks) {
        return renderPose(getContaining(be), partialTicks).transformPositionInverse(worldPos);
    }

    public static Quaternionf rotateIntoSubLevel(BlockEntity be, Quaternionf worldRot, float partialTicks) {
        return new Quaternionf(renderPose(getContaining(be), partialTicks).orientation()).conjugate().mul(worldRot);
    }

    /**
     * Bridges a block entity and an entity that might not share the same space, like a block on a ship and a mob
     * standing outside of it. Their raw coordinates are in different frames so you can't compare them directly
     */
    public static SubLevelTransform subLevelsBetween(BlockEntity blockEntity, Entity entity) {
        return subLevelsBetween(blockEntity.getLevel(), blockEntity.getBlockPos(), entity);
    }

    public static SubLevelTransform subLevelsBetween(Level level, BlockPos blockPos, Entity entity) {
        return new SubLevelTransform(getContaining(level, blockPos.getCenter()), getContaining(entity));
    }

    public static final class SubLevelTransform {
        private final Pose3dc blockPose;
        private final Pose3dc entityPose;
        private final boolean sameSpace;

        private SubLevelTransform(@Nullable SubLevelAccess blockSubLevel, @Nullable SubLevelAccess entitySubLevel) {
            this.blockPose = logicalPose(blockSubLevel);
            this.entityPose = logicalPose(entitySubLevel);
            sameSpace = isSameSubLevel(blockSubLevel, entitySubLevel);
        }

        public AABB entityBoxToBlockSpace(AABB entityBox) {
            if (sameSpace) return entityBox;
            return new BoundingBox3d(entityBox).transform(entityPose).transformInverse(blockPose).toMojang();
        }

        public Vec3 entityPointToBlockSpace(Vec3 point) {
            if (sameSpace) return point;
            return blockPose.transformPositionInverse(entityPose.transformPosition(point));
        }

        public Vec3 directionToEntitySpace(Vec3 direction) {
            if (sameSpace) return direction;
            return entityPose.transformNormalInverse(blockPose.transformNormal(direction)).normalize().scale(direction.length());
        }
    }

    public static <T extends Entity> List<T> getEntitiesIncludingSubLevels(Level level, Class<T> type, AABB box,
                                                                           Predicate<? super T> filter) {
        //if (!CompatHandler.SABLE) return level.getEntitiesOfClass(type, box, filter);

        List<T> found = new ArrayList<>(level.getEntitiesOfClass(type, box, filter));
        SubLevelAccess own = getContaining(level, box.getCenter());
        BoundingBox3d worldBox = new BoundingBox3d(box).transform(logicalPose(own));

        for (Pose3dc pose : getOtherSpaces(level, own, worldBox, SableCompat::logicalPose)) {
            AABB localBox = new BoundingBox3d(worldBox).transformInverse(pose).toMojang();
            found.addAll(level.getEntitiesOfClass(type, localBox, filter));
        }
        return found;
    }

    public static HitResult clipIncludingSubLevels(BlockGetter level, Entity entity, Vec3 start, Vec3 end,
                                                   float partialTicks) {
        SubLevelAccess own = getContaining(entity.level(), start);
        Pose3dc ownPose = renderPose(own, partialTicks);
        Vec3 worldStart = ownPose.transformPosition(start);
        Vec3 worldEnd = ownPose.transformPosition(end);

        BlockHitResult best = clipInSpace(level, entity, start, end);
        Vec3 bestWorldPos = ownPose.transformPosition(best.getLocation());

        for (Pose3dc pose : getOtherSpaces(entity.level(), own, new BoundingBox3d(worldStart, (Position) worldEnd),
                s -> renderPose(s, partialTicks))) {
            BlockHitResult hit = clipInSpace(level, entity,
                    pose.transformPositionInverse(worldStart), pose.transformPositionInverse(worldEnd));
            if (hit.getType() == HitResult.Type.MISS) continue;

            Vec3 worldPos = pose.transformPosition(hit.getLocation());
            if (best.getType() == HitResult.Type.MISS ||
                    worldPos.distanceToSqr(worldStart) < bestWorldPos.distanceToSqr(worldStart)) {
                best = hit;
                bestWorldPos = worldPos;
            }
        }
        Vec3 localPos = ownPose.transformPositionInverse(bestWorldPos);
        if (best.getType() == HitResult.Type.MISS) {
            return BlockHitResult.miss(localPos, best.getDirection(), best.getBlockPos());
        }
        return new BlockHitResult(localPos, best.getDirection(), best.getBlockPos(), best.isInside());
    }

    private static BlockHitResult clipInSpace(BlockGetter level, Entity entity, Vec3 start, Vec3 end) {
        return level.clip(new ClipContext(start, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.ANY, entity));
    }

    public static BlockHitResult sweepIncludingSubLevels(Entity entity, Vec3 movement, double maxStep,
                                                         BlockHitResult ownSpaceHit) {
        double length = movement.length();
        if (length < 1.0E-7) return ownSpaceHit;

        Level level = entity.level();
        Vec3 start = entity.position();
        SubLevelAccess own = getContaining(entity);
        Pose3dc ownPose = logicalPose(own);
        Vec3 worldStart = ownPose.transformPosition(start);
        Vec3 worldEnd = ownPose.transformPosition(start.add(movement));

        AABB box = entity.getBoundingBox();
        double margin = Math.max(box.getXsize(), Math.max(box.getYsize(), box.getZsize()));
        BoundingBox3d sweptArea = new BoundingBox3d(worldStart, (Position) worldEnd).expand(margin);

        BlockHitResult best = ownSpaceHit;
        double bestFraction = hitFraction(start, length, ownSpaceHit);

        for (Pose3dc pose : getOtherSpaces(level, own, sweptArea, SableCompat::logicalPose)) {
            Vec3 frameStart = pose.transformPositionInverse(worldStart);
            Vec3 frameMovement = pose.transformPositionInverse(worldEnd).subtract(frameStart);
            //sublevels can be resized by pym
            double scale = frameMovement.length() / length;
            AABB frameBox = new AABB(box.getMinPosition().subtract(start).scale(scale).add(frameStart),
                    box.getMaxPosition().subtract(start).scale(scale).add(frameStart));

            BlockHitResult hit = MthUtils.collideWithSweptAABB(frameStart, frameBox, frameMovement, level, maxStep * scale);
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

    //the world and all sublevels touching that area minus one we are already in
    private static List<Pose3dc> getOtherSpaces(Level level, @Nullable SubLevelAccess own, BoundingBox3d worldArea,
                                                Function<SubLevelAccess, Pose3dc> poseGetter) {
        if (!CompatHandler.SABLE) {
            return List.of();
        }
        List<Pose3dc> poses = new ArrayList<>();
        if (own != null) {
            poses.add(WORLD);
        }
        for (SubLevelAccess s : SableCompanion.INSTANCE.getAllIntersecting(level, worldArea)) {
            if (!isSameSubLevel(s, own)) {
                poses.add(poseGetter.apply(s));
            }
        }
        return poses;
    }

    private static Pose3dc logicalPose(@Nullable SubLevelAccess subLevel) {
        if (subLevel == null) {
            return WORLD;
        }
        return subLevel.logicalPose();
    }

    private static Pose3dc renderPose(@Nullable SubLevelAccess subLevel, float partialTicks) {
        if (subLevel == null) return WORLD;
        if (subLevel instanceof ClientSubLevelAccess c) {
            return c.renderPose(partialTicks);
        }
        return subLevel.lastPose().lerp(subLevel.logicalPose(), partialTicks, new Pose3d());
    }

    @Nullable
    private static SubLevelAccess getContaining(Level level, Vec3 pos) {
        return CompatHandler.SABLE ? SableCompanion.INSTANCE.getContaining(level, (Position) pos) : null;
    }

    @Nullable
    private static SubLevelAccess getContaining(BlockEntity be) {
        return getContaining(be.getLevel(), be.getBlockPos().getCenter());
    }

    @Nullable
    private static SubLevelAccess getContaining(Entity entity) {
        if (CompatHandler.SABLE) {
            return SableCompanion.INSTANCE.getContaining(entity);
        } else {
            return null;
        }
    }

    private static boolean isSameSubLevel(@Nullable SubLevelAccess a, @Nullable SubLevelAccess b) {
        return a == b || (a != null && b != null && a.getUniqueId().equals(b.getUniqueId()));
    }
}
