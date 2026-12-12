package net.sixunderscore.mocha2d.graphics.resources.text;

import net.sixunderscore.mocha2d.graphics.resources.textures.TextureAtlas;
import net.sixunderscore.mocha2d.graphics.resources.textures.TextureRegion;
import org.lwjgl.stb.*;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.HashSet;
import java.util.Set;

public class BakedBitmapFont implements AutoCloseable {
    private final BitmapFont bitmapFont;
    private final BakedCodepointsBuff bakedCodepointsBuff;
    private final Set<Integer> bakedCodepoints;
    private final STBTTFontinfo fontInfo;
    private final ByteBuffer ttfFileData;
    private int grayscaleAtlasSide;

    public BakedBitmapFont(BitmapFont bitmapFont, STBTTFontinfo fontInfo, ByteBuffer ttfFileData) {
        this.bitmapFont = bitmapFont;
        this.bakedCodepointsBuff = new BakedCodepointsBuff();
        this.bakedCodepoints = new HashSet<>(256);
        this.fontInfo = fontInfo;
        this.ttfFileData = ttfFileData;
        this.grayscaleAtlasSide = 256;
    }

    public GrayscaleAtlasPackResult packGrayscaleAtlas(MemoryStack stack) {
        int charPixelHeight = this.bitmapFont.getCharPixelHeight();
        int numCodepoints = this.bakedCodepointsBuff.numCodepoints();
        int grayscaleSide = this.grayscaleAtlasSide;
        int grayscaleTotal = grayscaleSide * grayscaleSide;
        ByteBuffer grayscalePixels = null;
        STBTTPackContext packContext = STBTTPackContext.malloc(stack);
        STBTTPackedchar.Buffer charData = STBTTPackedchar.malloc(numCodepoints);
        boolean packed = false;

        while (!packed) {
            grayscalePixels = MemoryUtil.memAlloc(grayscaleTotal);

            if (!STBTruetype.stbtt_PackBegin(packContext, grayscalePixels, grayscaleSide, grayscaleSide, 0, 1, MemoryUtil.NULL)) {
                throw new IllegalStateException("Failed to pack font");
            }

            STBTTPackRange.Buffer ranges = STBTTPackRange.malloc(1, stack);
            ranges.get(0)
                    .font_size(charPixelHeight)
                    .first_unicode_codepoint_in_range(0)
                    .num_chars(numCodepoints)
                    .chardata_for_range(charData)
                    .array_of_unicode_codepoints(this.bakedCodepointsBuff.getView());

            packed = STBTruetype.stbtt_PackFontRanges(packContext, this.ttfFileData, 0, ranges);

            STBTruetype.stbtt_PackEnd(packContext);

            if (!packed) {
                grayscaleSide *= 2;
                grayscaleTotal = grayscaleSide * grayscaleSide;
                MemoryUtil.memFree(grayscalePixels);

                if (grayscaleSide > 4096) {
                    throw new IllegalStateException("Failed to pack font");
                }
            }
        }

        this.grayscaleAtlasSide = grayscaleSide;
        return new GrayscaleAtlasPackResult(grayscalePixels, charData, grayscaleSide, grayscaleTotal);
    }

    public void loadTextureRegionsAndGlyphData(TextureAtlas fontAtlas, STBTTPackedchar.Buffer charsData) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            float fontScale = STBTruetype.stbtt_ScaleForPixelHeight(this.fontInfo, this.bitmapFont.getCharPixelHeight());

            for (int i = 0; i < this.bakedCodepointsBuff.numCodepoints(); ++i) {
                STBTTPackedchar charData = charsData.get(i);
                TextureRegion charTextureRegion = fontAtlas.getRegion(charData.x0(), charData.x1(), charData.y0(), charData.y1());
                int codepoint = this.bakedCodepointsBuff.get(i);

                this.bitmapFont.putGlyphData(codepoint, new GlyphData(charTextureRegion, this.getCharDescent(stack, this.fontInfo, codepoint, fontScale), charData.xadvance()));
            }
        }
    }

    private float getCharDescent(MemoryStack stack, STBTTFontinfo fontInfo, int codepoint, float fontScale) {
        IntBuffer x0 = stack.mallocInt(1);
        IntBuffer y0 = stack.mallocInt(1);
        IntBuffer x1 = stack.mallocInt(1);
        IntBuffer y1 = stack.mallocInt(1);

        STBTruetype.stbtt_GetCodepointBox(fontInfo, codepoint, x0, y0, x1, y1);

        return (float) y0.get(0) * fontScale;
    }

    public BitmapFont getBitmapFont() {
        return this.bitmapFont;
    }

    public void putNewChar(int c) {
        if (!this.bakedCodepoints.contains(c)) {
            this.bakedCodepointsBuff.put(c);
            this.bakedCodepoints.add(c);
        }
    }

    @Override
    public void close() {
        this.bakedCodepointsBuff.close();
        this.fontInfo.close();
        MemoryUtil.memFree(this.ttfFileData);
    }
}
