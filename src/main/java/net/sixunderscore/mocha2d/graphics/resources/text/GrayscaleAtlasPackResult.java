package net.sixunderscore.mocha2d.graphics.resources.text;

import org.lwjgl.stb.STBTTPackedchar;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;

public record GrayscaleAtlasPackResult(ByteBuffer pixels, STBTTPackedchar.Buffer charData, int side, int total) implements AutoCloseable {
    @Override
    public void close() {
        MemoryUtil.memFree(this.pixels);
        this.charData.close();
    }
}
