package net.mehvahdjukaar.moonlight.api.util.math;

import com.mojang.serialization.Codec;
import net.minecraft.util.Util;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector2f;
import org.joml.Vector3f;

import java.util.List;

// Degrees.
// These apply first yaw then pitch. Used to convert from and to quaternion
// These hold pitch and yaw in an entity like fashion. so yaw is inverted. pitch is inverted too...
public record EntityAngles(float pitch, float yaw) {

    private static final Codec<Vector2f> VEC2 = Codec.FLOAT.listOf()
            .comapFlatMap((list) -> Util.fixedSize(list, 2).map((listx) -> new Vector2f(listx.getFirst(), listx.get(1))), (vector3f) -> List.of(vector3f.x(), vector3f.y()));

    private static final Codec<EntityAngles> CODEC = VEC2.xmap(
            vector2f -> new EntityAngles(vector2f.x, vector2f.y),
            eulerAnglesYX -> new Vector2f(eulerAnglesYX.pitch, eulerAnglesYX.yaw));

    /**
     * Create angles from radians
     */
    public static EntityAngles fromRadians(float pitchRad, float yawRad) {
        return new EntityAngles(
                (float) Math.toDegrees(pitchRad),
                (float) Math.toDegrees(yawRad)
        );
    }

    public static EntityAngles fromDirection(Direction dir){
        return switch (dir) {
            case SOUTH -> new EntityAngles(0, 0);
            case WEST -> new EntityAngles(0, 90);
            case NORTH -> new EntityAngles(0, 180);
            case EAST -> new EntityAngles(0, -90);
            case UP -> new EntityAngles(-90, 0);
            case DOWN -> new EntityAngles(90, 0);
        };
    }

    public Direction closestDirection(){
        // Vertical dominates if pitch is steep enough
        if (pitch <= -45) return Direction.UP;
        if (pitch >= 45) return Direction.DOWN;

        // Normalize yaw to [-180, 180)
        float y = Mth.wrapDegrees(yaw);

        if (y >= -45 && y < 45) return Direction.SOUTH;
        if (y >= 45 && y < 135) return Direction.WEST;
        if (y >= -135 && y < -45) return Direction.EAST;
        return Direction.NORTH;
    }

    /**
     * Extract yaw/pitch from quaternion (roll ignored)
     */
    public static EntityAngles fromQuaternion(Quaternionf q) {
        // Forward vector along canonical +Z
        Vector3f forward = new Vector3f(0, 0, 1);
        q.transform(forward);
        forward.normalize();

        // Standard JOML right-handed convention: +Y up
        // Yaw = rotation around Y, counterclockwise looking from above
        float horizontal = Mth.sqrt(forward.x * forward.x + forward.z * forward.z);
        float yawRad;
        if (horizontal < 0.0001f) {
            //gimball
            Vector3f right = q.transform(new Vector3f(1, 0, 0));
            yawRad = (float) Mth.atan2(right.z, right.x);
        } else {
            yawRad = (float) -Mth.atan2(forward.x, forward.z);
        }
        float pitchRad = (float) -Mth.atan2(forward.y, horizontal);

        return fromRadians(pitchRad, yawRad);
    }

    public static EntityAngles of(float pitch, float yaw) {
        return new EntityAngles(pitch, yaw);
    }

    /**
     * Convert to quaternion using standard JOML: Yaw (Y) then Pitch (X)
     */
    public Quaternionf toQuaternion() {
        float pitchRad = (float) Math.toRadians(pitch);
        float yawRad = (float) Math.toRadians(yaw);
        return new Quaternionf().rotateY(-yawRad).rotateX(pitchRad);
    }

    public float yawRad() {
        return (float) Math.toRadians(yaw);
    }

    public float pitchRad() {
        return (float) Math.toRadians(pitch);
    }

    public EntityAngles withYaw(float yaw) {
        return new EntityAngles(pitchRad(), yaw);
    }

    public  EntityAngles withPitch(float pitch) {
        return new EntityAngles(pitch, yawRad());
    }

    /**
     * Apply pitch/yaw clamping
     */
    public EntityAngles clamped(float minPitch, float maxPitch, float minYaw, float maxYaw) {
        return EntityAngles.of(Mth.clamp(pitch, minPitch, maxPitch), Mth.clamp(yaw, minYaw, maxYaw));
    }

    @Override
    public String toString() {
        return "[pitch=" + pitch + ", yaw=" + yaw + "]";
    }
}