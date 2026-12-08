package net.modificationstation.stationapi.impl.world.chunk;

import it.unimi.dsi.fastutil.Hash;
import it.unimi.dsi.fastutil.HashCommon;
import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.world.LightType;
import net.modificationstation.stationapi.api.block.BlockState;
import net.modificationstation.stationapi.api.block.States;
import net.modificationstation.stationapi.api.util.Util;
import org.jetbrains.annotations.Nullable;

import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.function.Consumer;

import static net.modificationstation.stationapi.impl.world.chunk.PackedIndices.*;

/**
 * One 16-block-high section of a chunk: its block states, metadata and light.
 *
 * <p>Block states are a palette and a packed array of palette indices, one per block, see {@link PackedIndices}.
 * Writes widen the array straight to 4 bits, then a bit at a time, and leave replaced states in the palette;
 * {@link #compact()} narrows both to what's in use.
 *
 * <p>A section goes global once that's smaller: its palette becomes {@link GlobalStates}' shared array of every
 * state, and its indices are global indices. Reads don't change, and writes need no palette search, growth or map.
 * See {@link #globalBeats} for the cost rule. Widening and {@link #compact()} apply it, but only {@link #compact()}
 * goes back to local, so a section can't flip between the two while it's being written. A global section is always
 * on the current numbering, see {@link #requireCurrentNumbering()}.
 *
 * <p>Metadata and light are stored per 16x16 layer, see {@link LayeredNibbles}: uniform layers, like open sky, unlit
 * stone or blocks without metadata, keep a single value.
 *
 * <p>Saving, sending and loading are {@link ChunkSectionCodec}'s, which reads the fields directly and hands what it
 * loads to {@link #setBlockStates}.
 */
public class ChunkSection {

    static final int META_BYTES = VOLUME / 2;
    /** past this many entries, palette lookups go through a map */
    static final int MAP_AT = 16;
    /**
     * The widest local index. Palette entries are distinct and a section has 4096 blocks, so a full palette at this
     * width has at least half its entries unused: compacting it always frees room, and it takes 4096 more new states
     * to fill it again. A 12-bit palette could be full of states in use.
     */
    static final int MAX_BITS = 13;
    /**
     * The widest index a 4-byte window holds at any shift: 32 minus the largest shift, 7. A registry whose global
     * width is past this never goes global, see {@link #globalBytes()}.
     */
    static final int WINDOW_BITS = 32 - 7;
    /** scratch for passes over every block, per thread so sections worked on by different threads don't share it */
    static final ThreadLocal<int[]> INDICES = ThreadLocal.withInitial(() -> new int[VOLUME]);
    static final BlockState AIR = States.AIR.get();
    /**
     * An all-air section with full sky light, for code that reads a section where {@link FlattenedChunk#sections} has
     * none ({@code null}), like the packets that send them. Never write to it.
     */
    public static final ChunkSection EMPTY = Util.make(new ChunkSection(0), ChunkSection::initSkyLight);

    private final short yOffset;
    private short nonEmptyBlockCount;
    /** the width of each block's palette index */
    int bits;
    /** palette indices at {@link #bits} each, block {@code y << 8 | z << 4 | x}, see {@link PackedIndices} */
    byte[] data = alloc(0);
    BlockState[] palette = {AIR};
    /**
     * {@link #palette}'s block IDs at the same indices, so {@link #getBlockId} reads one array instead of the state
     * and its block. Global sections share {@link GlobalStates#blockIds()}.
     */
    private int[] blockIds = {AIR.block.id};
    /** the fields reads use, swapped as one so a read on another thread never mixes two layouts */
    private volatile Layout layout = new Layout(bits, data, palette, blockIds);
    int paletteSize = 1;
    /** state to palette index, built once the palette passes {@link #MAP_AT} entries */
    private @Nullable Reference2IntOpenHashMap<BlockState> paletteLookup;
    /** {@link #palette} is the {@link GlobalStates#states()} array */
    boolean global;
    /**
     * Nothing was written since the last {@link #compact()}, so the next one has nothing to do. Cleared by every
     * write, and by the loads that can leave something to narrow: a packet's or a generator's.
     */
    boolean compacted = true;
    final LayeredNibbles meta = new LayeredNibbles();
    final LayeredNibbles skyLight = new LayeredNibbles();
    final LayeredNibbles blockLight = new LayeredNibbles();

    public ChunkSection(int chunkPos) {
        this.yOffset = (short) ChunkSection.blockCoordFromChunkCoord(chunkPos);
    }

    public static int blockCoordFromChunkCoord(int chunkPos) {
        return chunkPos << 4;
    }

    public int getYOffset() {
        return this.yOffset;
    }

    // ---- block states ----

    public BlockState getBlockState(int x, int y, int z) {
        // PackedIndices.get, written out: this is the hottest read
        Layout layout = this.layout;
        int bits = layout.bits;
        int bit = (y << 8 | z << 4 | x) * bits;
        int window = (int) INT_LE.get(layout.data, bit >>> 3);
        return layout.palette[(window >>> (bit & 7)) & ((1 << bits) - 1)];
    }

    /** {@return the block ID of the block's state}, {@link #getBlockState}'s read through {@link #blockIds} */
    public int getBlockId(int x, int y, int z) {
        Layout layout = this.layout;
        int bits = layout.bits;
        int bit = (y << 8 | z << 4 | x) * bits;
        int window = (int) INT_LE.get(layout.data, bit >>> 3);
        return layout.blockIds[(window >>> (bit & 7)) & ((1 << bits) - 1)];
    }

    private record Layout(int bits, byte[] data, BlockState[] palette, int[] blockIds) {}

    /**
     * @return the previous state
     */
    public BlockState setBlockState(int x, int y, int z, BlockState state) {
        int i = y << 8 | z << 4 | x;
        BlockState previous = palette[paletteIndexAt(i)];
        if (previous == state) {
            return previous;
        }
        int index = global ? globalIndexOf(state) : indexOf(state);
        if (index < 0) {
            index = addState(state);
        }
        setPaletteIndexAt(i, index);
        // after the write: addState may have compacted
        compacted = false;

        if (!previous.isAir()) --nonEmptyBlockCount;
        if (!state.isAir()) ++nonEmptyBlockCount;

        return previous;
    }

    public boolean isEmpty() {
        return this.nonEmptyBlockCount == 0;
    }

    public static boolean isEmpty(@Nullable ChunkSection section) {
        return section == null || section.isEmpty();
    }

    // ---- palette ----

    /** {@return the state's index in a local palette, or -1} */
    private int indexOf(BlockState state) {
        Reference2IntOpenHashMap<BlockState> lookup = paletteLookup;
        if (lookup == null) {
            if (paletteSize <= MAP_AT) {
                for (int i = 0; i < paletteSize; i++) {
                    if (palette[i] == state) return i;
                }
                return -1;
            }
            lookup = paletteLookup = new Reference2IntOpenHashMap<>(paletteSize * 2);
            lookup.defaultReturnValue(-1);
            for (int i = 0; i < paletteSize; i++) {
                lookup.put(palette[i], i);
            }
        }
        return lookup.getInt(state);
    }

    /** {@return the state's index in a global section} */
    private int globalIndexOf(BlockState state) {
        requireCurrentNumbering();
        return GlobalStates.indexOf(state);
    }

    /**
     * Throws if the section is global but encoded against an outdated {@link GlobalStates} numbering, whose indices
     * neither writes nor packets can use. Only clients renumber states, when they join or leave a server, and no
     * sections are loaded then, so this would be a bug.
     */
    void requireCurrentNumbering() {
        if (global && palette != GlobalStates.states())
            throw new IllegalStateException("Global section encoded against an outdated numbering");
    }

    /**
     * Adds a state that isn't in the local palette yet, widening the section if it no longer fits.
     *
     * @return the state's index, which is global if widening made the section global
     */
    private int addState(BlockState state) {
        if (paletteSize == 1 << MAX_BITS) {
            // the palette is full of replaced states; drop them and look again
            compact();
            int index = global ? globalIndexOf(state) : indexOf(state);
            if (index >= 0) return index;
        }
        if (paletteSize == palette.length) {
            palette = Arrays.copyOf(palette, paletteSize * 2);
            blockIds = Arrays.copyOf(blockIds, paletteSize * 2);
        }
        int index = paletteSize++;
        palette[index] = state;
        blockIds[index] = state.block.id;
        layout = new Layout(bits, data, palette, blockIds);
        if (paletteLookup != null) paletteLookup.put(state, index);
        if (paletteSize > 1 << bits) {
            // under 4 bits, go straight to 4: sections pass 2-8 states while they're generated, and compaction
            // narrows them to the exact width after
            int newBits = Math.max(4, bits + 1);
            if (globalBeats(newBits, palette.length, paletteSize)) {
                toGlobal();
                return GlobalStates.indexOf(state);
            }
            relayout(newBits);
        }
        return index;
    }

    /** rewrites the indices at a new width */
    private void relayout(int newBits) {
        int[] indices = INDICES.get();
        for (int i = 0; i < VOLUME; i++) {
            indices[i] = paletteIndexAt(i);
        }
        setLayout(palette, paletteSize, false, newBits, indices);
    }

    /** re-encodes a local section as a global one */
    private void toGlobal() {
        int[] indices = INDICES.get();
        for (int i = 0; i < VOLUME; i++) {
            indices[i] = GlobalStates.indexOf(palette[paletteIndexAt(i)]);
        }
        BlockState[] states = GlobalStates.states();
        setLayout(states, states.length, true, GlobalStates.bits(), indices);
    }

    /**
     * {@return whether the global layout takes no more memory than a local one}
     * A local layout costs its indices, 4 bytes per palette slot and, past {@link #MAP_AT} entries, about 8 bytes
     * per map slot; a global one costs only its indices.
     *
     * @param paletteLength palette slots allocated
     * @param paletteSize palette entries, which decide whether there's a map
     */
    static boolean globalBeats(int bits, int paletteLength, int paletteSize) {
        int local = VOLUME / 8 * bits + 4 * paletteLength;
        // a Reference2IntOpenHashMap slot: a compressed reference and an int
        if (paletteSize > MAP_AT) local += 8 * HashCommon.arraySize(paletteSize, Hash.DEFAULT_LOAD_FACTOR);
        return globalBytes() <= local;
    }

    /**
     * {@return the bytes of a global layout, or {@link Integer#MAX_VALUE} if the registry is too wide for a 4-byte
     * window, so such a registry's sections stay local}
     */
    private static int globalBytes() {
        int bits = GlobalStates.bits();
        return bits > WINDOW_BITS ? Integer.MAX_VALUE : VOLUME / 8 * bits;
    }

    /**
     * Narrows the palette to the states in use and the index width to the narrowest that fits them, or makes the
     * section global if that's smaller; and compacts metadata and light to their non-uniform layers.
     */
    public void compact() {
        if (compacted) return;
        compacted = true;
        meta.compact();
        compactLight();
        // one state at width 0, like the sections that only exist for light: nothing to narrow
        if (bits == 0) return;
        int[] indices = INDICES.get();
        BlockState[] used = usedStates(indices);
        int n = used.length;
        int exactBits = widthFor(n);
        if (globalBeats(exactBits, n, n)) {
            if (!global) toGlobal();
            return;
        }
        // every entry still in use at the exact width, as after a load: nothing to narrow
        if (!global && n == paletteSize && bits == exactBits) {
            if (palette.length != n) {
                palette = Arrays.copyOf(palette, n);
                blockIds = Arrays.copyOf(blockIds, n);
                layout = new Layout(bits, data, palette, blockIds);
            }
            return;
        }
        setLayout(used, n, false, exactBits, indices);
    }

    /**
     * {@return the states some block uses, each once, in order of first use}
     *
     * @param indices filled with every block's index into the returned array
     */
    BlockState[] usedStates(int[] indices) {
        int[] remap = new int[paletteSize];
        Arrays.fill(remap, -1);
        BlockState[] used = new BlockState[Math.min(paletteSize, VOLUME)];
        int n = 0;
        for (int i = 0; i < VOLUME; i++) {
            int index = paletteIndexAt(i);
            if (remap[index] < 0) {
                remap[index] = n;
                used[n++] = palette[index];
            }
            indices[i] = remap[index];
        }
        return Arrays.copyOf(used, n);
    }

    /**
     * Lays the same blocks out again: {@code indices} as every block's index at {@code bits}, into a palette that
     * holds the states they had, so the count stays.
     */
    private void setLayout(BlockState[] palette, int paletteSize, boolean global, int bits, int[] indices) {
        byte[] data = alloc(bits);
        PackedIndices.write(data, bits, indices);
        setBlockStates(palette, paletteSize, global, bits, data, nonEmptyBlockCount);
    }

    /**
     * Replaces the block states with a layout packed elsewhere. Every change of layout ends up here. A new palette
     * drops the lookup map, which is rebuilt when it's next needed.
     *
     * @param data every block's index at {@code bits}, in an array from {@link PackedIndices#alloc}
     * @param nonEmpty how many blocks aren't air
     */
    void setBlockStates(BlockState[] palette, int paletteSize, boolean global, int bits, byte[] data, int nonEmpty) {
        if (palette != this.palette) {
            this.paletteLookup = null;
            this.blockIds = blockIdsOf(palette, paletteSize, global);
        }
        this.palette = palette;
        this.paletteSize = paletteSize;
        this.global = global;
        this.bits = bits;
        this.data = data;
        this.nonEmptyBlockCount = (short) nonEmpty;
        this.layout = new Layout(bits, data, palette, this.blockIds);
    }

    /** replaces the block states with {@code state} in every block */
    void setUniform(BlockState state) {
        setBlockStates(new BlockState[] {state}, 1, false, 0, alloc(0), state.isAir() ? 0 : VOLUME);
    }

    /**
     * {@return the block IDs of a palette's first {@code size} states, in an array as long as the palette}
     *
     * @param global {@code palette} is the current {@link GlobalStates#states()}
     */
    private static int[] blockIdsOf(BlockState[] palette, int size, boolean global) {
        if (global) return GlobalStates.blockIds();
        int[] ids = new int[palette.length];
        for (int i = 0; i < size; i++) ids[i] = palette[i].block.id;
        return ids;
    }

    private int paletteIndexAt(int i) {
        return PackedIndices.get(data, bits, i);
    }

    private void setPaletteIndexAt(int i, int index) {
        PackedIndices.set(data, bits, i, index);
    }

    // ---- saved and sent formats, see ChunkSectionCodec ----

    /**
     * {@return the section's block states as saved: a {@code palette} list and, past one state, {@code data}}
     * Writes a local palette as it is: compact first to leave out replaced states.
     */
    public NbtCompound writeBlockStates() {
        return ChunkSectionCodec.writeBlockStates(this);
    }

    /**
     * Replaces the section's block states with saved ones, as {@link #writeBlockStates()} writes them.
     *
     * @param onError reports palette entries that don't load, which load as air
     * @throws IllegalStateException if {@code data} doesn't hold the palette's indices
     */
    public void readBlockStates(NbtCompound tag, Consumer<String> onError) {
        ChunkSectionCodec.readBlockStates(this, tag, onError);
    }

    /**
     * Replaces the section with one sent by {@link #toPacket}. Available on both sides, so servers can check the
     * format.
     */
    public void readDataPacket(ByteBuffer buf) {
        ChunkSectionCodec.readDataPacket(this, buf);
    }

    public void toPacket(ByteBuffer buf) {
        ChunkSectionCodec.toPacket(this, buf);
    }

    public int getPacketSize() {
        return ChunkSectionCodec.getPacketSize(this);
    }

    /**
     * {@return the section's blocks in a box, bounds inclusive, encoded for the section packets} See
     * {@link SectionBox}.
     */
    public byte[] writeBox(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        return SectionBox.write(this, minX, minY, minZ, maxX, maxY, maxZ);
    }

    /**
     * Writes a box that {@link #writeBox} encoded with the same bounds into the section. {@code buf} must hold just
     * that box.
     */
    public void readBox(int minX, int minY, int minZ, int maxX, int maxY, int maxZ, ByteBuffer buf) {
        SectionBox.read(this, minX, minY, minZ, maxX, maxY, maxZ, buf);
    }

    // ---- metadata ----

    public int getMeta(int x, int y, int z) {
        return meta.get(x, y, z);
    }

    public void setMeta(int x, int y, int z, int meta) {
        this.meta.set(x, y, z, meta);
        compacted = false;
    }

    /**
     * Copies the metadata in the flat format, {@code x << 8 | y << 4 | z} order, to {@code out}.
     *
     * @param out 2048 bytes
     */
    public void copyMetadata(byte[] out) {
        meta.copyTo(out);
    }

    /**
     * Replaces the metadata from the flat format; arrays of another length are ignored.
     */
    public void setMetadata(byte[] data) {
        if (data.length != META_BYTES) return;
        meta.setAll(data);
    }

    // ---- light ----

    public int getLight(LightType type, int x, int y, int z) {
        return (type == LightType.BLOCK ? blockLight : skyLight).get(x, y, z);
    }

    public void setLight(LightType type, int x, int y, int z, int light) {
        (type == LightType.BLOCK ? blockLight : skyLight).set(x, y, z, light);
        compacted = false;
    }

    /**
     * Copies a light type in the flat format, {@code x << 8 | y << 4 | z} order, to {@code out}.
     *
     * @param out 2048 bytes
     */
    public void copyLight(LightType type, byte[] out) {
        (type == LightType.BLOCK ? blockLight : skyLight).copyTo(out);
    }

    /**
     * Replaces a light type from the flat format; arrays of another length are ignored.
     */
    public void setLight(LightType type, byte[] data) {
        if (data.length != LayeredNibbles.BYTES) return;
        (type == LightType.BLOCK ? blockLight : skyLight).setAll(data);
    }

    /** sets every block of layers {@code from} to {@code to} to full sky light */
    void fillSkyLightLayers(int from, int to) {
        for (int y = from; y <= to; y++) skyLight.setLayer(y, LightType.SKY.lightValue);
        compacted = false;
    }

    public void initSkyLight() {
        skyLight.fill(LightType.SKY.lightValue);
    }

    /**
     * {@return whether every block has this sky light and block light}
     * Exact after {@link #compact()}.
     */
    public boolean hasUniformLight(int skyLight, int blockLight) {
        return this.skyLight.isUniform(skyLight) && this.blockLight.isUniform(blockLight);
    }

    /** compacts light; light writes only ever add stored layers */
    public void compactLight() {
        skyLight.compact();
        blockLight.compact();
    }

    @Override
    public String toString() {
        return "ChunkSection[y=" + yOffset + (global ? " global" : " states=" + paletteSize) + " bits=" + bits + "]";
    }
}
