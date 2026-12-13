package net.modificationstation.stationapi.api.util.math;

import com.google.common.collect.Iterators;
import com.google.gson.annotations.SerializedName;
import com.mojang.serialization.DataResult;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import lombok.RequiredArgsConstructor;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.BlockPos;
import net.modificationstation.stationapi.api.util.StringIdentifiable;
import net.modificationstation.stationapi.api.util.Util;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.joml.*;

import java.lang.Math;
import java.util.*;
import java.util.Random;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static net.modificationstation.stationapi.api.util.math.Direction.Axis.*;

@RequiredArgsConstructor
public enum Direction implements StringIdentifiable {
    @SerializedName("down")
    DOWN(0, 1, -1, "down", AxisDirection.NEGATIVE, Y, new Vec3i(0, -1, 0)),
    @SerializedName("up")
    UP(1, 0, -1, "up", AxisDirection.POSITIVE, Y, new Vec3i(0, 1, 0)),
    @SerializedName("north")
    NORTH(2, 3, 2, "north", AxisDirection.NEGATIVE, Z, new Vec3i(0, 0, -1)),
    @SerializedName("south")
    SOUTH(3, 2, 0, "south", AxisDirection.POSITIVE, Z, new Vec3i(0, 0, 1)),
    @SerializedName("west")
    WEST(4, 5, 1, "west", AxisDirection.NEGATIVE, X, new Vec3i(-1, 0, 0)),
    @SerializedName("east")
    EAST(5, 4, 3, "east", AxisDirection.POSITIVE, X, new Vec3i(1, 0, 0));

    public static final StringIdentifiable.Codec<Direction> CODEC;
    public static final com.mojang.serialization.Codec<Direction> VERTICAL_CODEC;
    private final int id;
    private final int idOpposite;
    private final int idHorizontal;
    private final String name;
    private final Axis axis;
    private final AxisDirection direction;
    private final Vec3i vector;
    private final Vector3f normal3f;
    private final int offsetX, offsetY, offsetZ;
    private static final Direction[] ALL;
    private static final Direction[] VALUES;
    private static final Direction[] HORIZONTAL;
    private static final Long2ObjectMap<Direction> VECTOR_TO_DIRECTION;

    Direction(int id, int idOpposite, int idHorizontal, String name, AxisDirection direction, Axis axis, Vec3i vector) {
        this.id = id;
        this.idHorizontal = idHorizontal;
        this.idOpposite = idOpposite;
        this.name = name;
        this.axis = axis;
        this.direction = direction;
        this.vector = vector;
        this.normal3f = new Vector3f(vector.getX(), vector.getY(), vector.getZ());
        offsetX = vector.getX();
        offsetY = vector.getY();
        offsetZ = vector.getZ();
    }

    public static Direction[] getEntityFacingOrder(Entity entity) {
        final float pitch = entity.pitch * ((float)Math.PI / 180);
        final float yaw = -entity.yaw * ((float)Math.PI / 180);
        final float pitchSin = MathHelper.sin(pitch);
        final float pitchCos = MathHelper.cos(pitch);
        final float yawSin = MathHelper.sin(yaw);
        final float yawCos = MathHelper.cos(yaw);
        final boolean isX = yawSin > 0.0f;
        final boolean isY = pitchSin < 0.0f;
        final boolean isZ = yawCos > 0.0f;
        final float xYaw = isX ? yawSin : -yawSin;
        final float yMag = isY ? -pitchSin : pitchSin;
        final float zYaw = isZ ? yawCos : -yawCos;
        final float xMag = xYaw * pitchCos;
        final float zMag = zYaw * pitchCos;
        final Direction facingX = isX ? EAST : WEST;
        final Direction facingY = isY ? UP : DOWN;
        final Direction facingZ = isZ ? SOUTH : NORTH;
        return xYaw > zYaw ? yMag > xMag ? Direction.listClosest(facingY, facingX, facingZ) : zMag > yMag ? Direction.listClosest(facingX, facingZ, facingY) : Direction.listClosest(facingX, facingY, facingZ) : yMag > zMag ? Direction.listClosest(facingY, facingZ, facingX) : xMag > yMag ? Direction.listClosest(facingZ, facingX, facingY) : Direction.listClosest(facingZ, facingY, facingX);
    }

    /**
     * Helper function that returns the 3 directions given, followed by the 3 opposite given in opposite order.
     */
    private static Direction[] listClosest(Direction first, Direction second, Direction third) {
        return new Direction[]{first, second, third, third.getOpposite(), second.getOpposite(), first.getOpposite()};
    }

    public static Direction transform(Matrix4f matrix, Direction direction) {
        Vector3f vector3f = matrix.transformDirection(direction.getUnitVec3f(), new Vector3f());
        return Direction.getFacing(vector3f.x(), vector3f.y(), vector3f.z());
    }

    public static Collection<Direction> shuffle(Random random) {
        return Util.copyShuffled(Direction.values(), random);
    }

    public static Stream<Direction> stream() {
        return Stream.of(ALL);
    }

    public Quaternionf getRotationQuaternion() {
        return switch (this) {
            case DOWN -> new Quaternionf().rotationX((float) Math.PI);
            case UP -> new Quaternionf();
            case NORTH -> new Quaternionf().rotationXYZ((float) (Math.PI / 2), 0.0F, (float) Math.PI);
            case SOUTH -> new Quaternionf().rotationX((float) (Math.PI / 2));
            case WEST -> new Quaternionf().rotationXYZ((float) (Math.PI / 2), 0.0F, (float) (Math.PI / 2));
            case EAST -> new Quaternionf().rotationXYZ((float) (Math.PI / 2), 0.0F, (float) (-Math.PI / 2));
        };
    }

    public int getId() {
        return id;
    }

    public int getHorizontal() {
        return idHorizontal;
    }

    public AxisDirection getDirection() {
        return direction;
    }

    public static Direction getLookDirectionForAxis(Entity entity, Axis axis) {
        return switch (axis) {
            case X -> WEST.pointsTo(entity.yaw) ? WEST : EAST;
            case Z -> NORTH.pointsTo(entity.yaw) ? NORTH : SOUTH;
            case Y -> entity.pitch < 0.0f ? UP : DOWN;
        };
    }

    public Direction getOpposite() {
        return ALL[idOpposite];
    }

    public Direction rotateClockwise(Axis axis) {
        return switch (axis) {
            case X -> this == WEST || this == EAST ? this : rotateXClockwise();
            case Y -> this == UP || this == DOWN ? this : rotateYClockwise();
            case Z -> this == NORTH || this == SOUTH ? this : rotateZClockwise();
        };
    }

    public Direction rotateCounterclockwise(Axis axis) {
        return switch (axis) {
            case X -> this == WEST || this == EAST ? this : rotateXCounterclockwise();
            case Y -> this == UP || this == DOWN ? this : rotateYCounterclockwise();
            case Z -> this == NORTH || this == SOUTH ? this : rotateZCounterclockwise();
        };
    }

    public Direction rotateYClockwise() {
        return switch (this) {
            case WEST -> NORTH;
            case NORTH -> EAST;
            case EAST -> SOUTH;
            case SOUTH -> WEST;
            default -> throw new IllegalStateException("Unable to get Y-rotated facing of " + this);
        };
    }

    private Direction rotateXClockwise() {
        return switch (this) {
            case UP -> NORTH;
            case NORTH -> DOWN;
            case DOWN -> SOUTH;
            case SOUTH -> UP;
            default -> throw new IllegalStateException("Unable to get X-rotated facing of " + this);
        };
    }

    private Direction rotateXCounterclockwise() {
        return switch (this) {
            case UP -> SOUTH;
            case SOUTH -> DOWN;
            case DOWN -> NORTH;
            case NORTH -> UP;
            default -> throw new IllegalStateException("Unable to get X-rotated facing of " + this);
        };
    }

    private Direction rotateZClockwise() {
        return switch (this) {
            case UP -> WEST;
            case WEST -> DOWN;
            case DOWN -> EAST;
            case EAST -> UP;
            default -> throw new IllegalStateException("Unable to get Z-rotated facing of " + this);
        };
    }

    private Direction rotateZCounterclockwise() {
        return switch (this) {
            case UP -> EAST;
            case EAST -> DOWN;
            case DOWN -> WEST;
            case WEST -> UP;
            default -> throw new IllegalStateException("Unable to get Z-rotated facing of " + this);
        };
    }

    public Direction rotateYCounterclockwise() {
        return switch (this) {
            case WEST -> SOUTH;
            case NORTH -> WEST;
            case EAST -> NORTH;
            case SOUTH -> EAST;
            default -> throw new IllegalStateException("Unable to get CCW facing of " + this);
        };
    }

    public int getOffsetX() {
        return offsetX;
    }

    public int getOffsetY() {
        return offsetY;
    }

    public int getOffsetZ() {
        return offsetZ;
    }

    public Vector3f getUnitVector() {
        return new Vector3f(getOffsetX(), getOffsetY(), getOffsetZ());
    }

    public String getName() {
        return name;
    }

    public Axis getAxis() {
        return axis;
    }

    @Nullable
    public static Direction byName(@Nullable String name) {
        return CODEC.byId(name);
    }

    public static Direction byId(int id) {
        return VALUES[Math.abs(id % VALUES.length)];
    }

    public static Direction fromHorizontal(int value) {
        return HORIZONTAL[Math.abs(value % HORIZONTAL.length)];
    }

    @Nullable
    public static Direction fromVector(BlockPos pos) {
        return VECTOR_TO_DIRECTION.get(pos.asLong());
    }

    @Nullable
    public static Direction fromVector(int x, int y, int z) {
        return VECTOR_TO_DIRECTION.get(StationBlockPos.asLong(x, y, z));
    }

    public static Direction fromRotation(double rotation) {
        return Direction.fromHorizontal(net.minecraft.util.math.MathHelper.floor(rotation / 90.0 + 0.5) & 3);
    }

    public static Direction from(Axis axis, AxisDirection direction) {
        return switch (axis) {
            case X -> direction == AxisDirection.POSITIVE ? EAST : WEST;
            case Y -> direction == AxisDirection.POSITIVE ? UP : DOWN;
            case Z -> direction == AxisDirection.POSITIVE ? SOUTH : NORTH;
        };
    }

    public float asRotation() {
        return (idHorizontal & 3) * 90;
    }

    public static Direction random(Random random) {
        return ALL[random.nextInt(ALL.length)];
    }

    public static Direction getFacing(double x, double y, double z) {
        return Direction.getFacing((float)x, (float)y, (float)z);
    }

    public static Direction getFacing(float x, float y, float z) {
        Direction result = WEST;
        float lastHighestDot = Float.MIN_VALUE;
        for (Direction facing : ALL) {
            float dot = facing.normal3f.dot(x, y, z);
            if (!(dot > lastHighestDot)) continue;
            lastHighestDot = dot;
            result = facing;
        }
        return result;
    }

    public String toString() {
        return name;
    }

    @Override
    public String asString() {
        return name;
    }

    private static DataResult<Direction> validateVertical(Direction direction) {
        return direction.getAxis().isVertical() ? DataResult.success(direction) : DataResult.error(() -> "Expected a vertical direction");
    }

    public static Direction get(AxisDirection direction, Axis axis) {
        for (Direction dir : ALL) {
            if (dir.getDirection() != direction || dir.getAxis() != axis) continue;
            return dir;
        }
        throw new IllegalArgumentException("No such direction: " + direction + " " + axis);
    }

    public Vec3i getUnitVec3i() {
        return vector;
    }

    public Vector3fc getUnitVec3f() {
        return normal3f;
    }

    /**
     * {@return whether the given yaw points to the direction}
     *
     * @implNote This returns whether the yaw can make an acute angle with the direction.
     *
     * <p>This always returns {@code false} for vertical directions.
     */
    public boolean pointsTo(float yaw) {
        float angle = yaw * MathHelper.DEGREES_TO_RADIANS;
        float dx = -MathHelper.sin(angle);
        float dz = MathHelper.cos(angle);
        // Compute fma
        return (float) vector.getX() * dx + (float) vector.getZ() * dz > 0.0f;
    }

    static {
        CODEC = StringIdentifiable.createCodec(Direction::values);
        VERTICAL_CODEC = CODEC.flatXmap(Direction::validateVertical, Direction::validateVertical);
        ALL = Direction.values();
        VALUES = Arrays.stream(ALL).sorted(Comparator.comparingInt(direction -> direction.id)).toArray(Direction[]::new);
        HORIZONTAL = Arrays.stream(ALL).filter(direction -> direction.getAxis().isHorizontal()).sorted(Comparator.comparingInt(direction -> direction.idHorizontal)).toArray(Direction[]::new);
        VECTOR_TO_DIRECTION = Arrays.stream(ALL).collect(Collectors.toMap(direction -> StationBlockPos.create(direction.getUnitVec3i()).asLong(), direction -> direction, (direction1, direction2) -> {
            throw new IllegalArgumentException("Duplicate keys");
        }, Long2ObjectOpenHashMap::new));
    }

    public enum Axis implements StringIdentifiable,
            Predicate<Direction>
    {
        X("x"){

            @Override
            public int choose(int x, int y, int z) {
                return x;
            }

            @Override
            public double choose(double x, double y, double z) {
                return x;
            }
        },
        Y("y"){

            @Override
            public int choose(int x, int y, int z) {
                return y;
            }

            @Override
            public double choose(double x, double y, double z) {
                return y;
            }
        },
        Z("z"){

            @Override
            public int choose(int x, int y, int z) {
                return z;
            }

            @Override
            public double choose(double x, double y, double z) {
                return z;
            }
        };

        public static final Axis[] VALUES;
        public static final StringIdentifiable.Codec<Axis> CODEC;
        private final String name;

        Axis(String name) {
            this.name = name;
        }

        @Nullable
        public static Axis fromName(String name) {
            return CODEC.byId(name);
        }

        public String getName() {
            return name;
        }

        public boolean isVertical() {
            return this == Y;
        }

        public boolean isHorizontal() {
            return this == X || this == Z;
        }

        public String toString() {
            return name;
        }

        public static Axis pickRandomAxis(Random random) {
            return Util.getRandom(VALUES, random);
        }

        @Override
        public boolean test(@Nullable Direction direction) {
            return direction != null && direction.getAxis() == this;
        }

        public Type getType() {
            return switch (this) {
                case X, Z -> Type.HORIZONTAL;
                case Y -> Type.VERTICAL;
            };
        }

        @Override
        public String asString() {
            return name;
        }

        public abstract int choose(int var1, int var2, int var3);

        public abstract double choose(double var1, double var3, double var5);

        static {
            VALUES = Axis.values();
            CODEC = StringIdentifiable.createCodec(Axis::values);
        }
    }

    public enum AxisDirection {
        POSITIVE(1, "Towards positive"),
        NEGATIVE(-1, "Towards negative");

        private final int offset;
        private final String description;

        AxisDirection(int offset, String description) {
            this.offset = offset;
            this.description = description;
        }

        public int offset() {
            return offset;
        }

        public String getDescription() {
            return description;
        }

        public String toString() {
            return description;
        }

        public AxisDirection getOpposite() {
            return this == POSITIVE ? NEGATIVE : POSITIVE;
        }
    }

    public enum Type implements Iterable<Direction>,
            Predicate<Direction>
    {
        HORIZONTAL(new Direction[]{WEST, NORTH, EAST, SOUTH}, new Axis[]{Axis.X, Axis.Z}),
        VERTICAL(new Direction[]{UP, DOWN}, new Axis[]{Axis.Y});

        private final Direction[] facingArray;
        private final Axis[] axisArray;

        Type(Direction[] facingArray, Axis[] axisArray) {
            this.facingArray = facingArray;
            this.axisArray = axisArray;
        }

        public Direction random(Random random) {
            return Util.getRandom(facingArray, random);
        }

        public Axis randomAxis(Random random) {
            return Util.getRandom(axisArray, random);
        }

        @Override
        public boolean test(@Nullable Direction direction) {
            return direction != null && direction.getAxis().getType() == this;
        }

        @Override
        public @NotNull Iterator<Direction> iterator() {
            return Iterators.forArray(facingArray);
        }

        public Stream<Direction> stream() {
            return Arrays.stream(facingArray);
        }

        public List<Direction> getShuffled(Random random) {
            return Util.copyShuffled(facingArray, random);
        }
    }
}
