package net.sixunderscore.mocha2d.graphics.resources.text;

import org.lwjgl.system.MemoryUtil;

import java.nio.IntBuffer;

public class BakedCodepointsBuff implements AutoCloseable {
    private long capacity;
    private long ptr;
    private int offset;

    public BakedCodepointsBuff() {
        this.capacity = 256 * Integer.BYTES;
        this.ptr = MemoryUtil.nmemAllocChecked(this.capacity);
        this.offset = 0;
    }

    public void put(int c) {
        if (this.offset >= this.capacity) {
            long doubledCapacity = this.capacity * 2;
            long doubled = MemoryUtil.nmemAllocChecked(doubledCapacity);
            MemoryUtil.memCopy(this.ptr, doubled, this.capacity);
            MemoryUtil.nmemFree(this.ptr);
            this.capacity = doubledCapacity;
            this.ptr = doubled;
        }

        MemoryUtil.memPutInt(this.ptr + this.offset, c);
        this.offset += Integer.BYTES;
    }

    public int get(int i) {
        return MemoryUtil.memGetInt(this.ptr + (long) i * Integer.BYTES);
    }

    public int numCodepoints() {
        return this.offset / Integer.BYTES;
    }

    public IntBuffer getView() {
        return MemoryUtil.memByteBuffer(this.ptr, this.offset).asIntBuffer();
    }

    @Override
    public void close() {
        MemoryUtil.nmemFree(this.ptr);
    }
}