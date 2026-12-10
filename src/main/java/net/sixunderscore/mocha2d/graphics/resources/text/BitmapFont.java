package net.sixunderscore.mocha2d.graphics.resources.text;

import net.sixunderscore.mocha2d.graphics.resources.TtfFile;
import net.sixunderscore.mocha2d.graphics.resources.textures.TextureAtlas;
import net.sixunderscore.mocha2d.graphics.resources.textures.TextureRegion;
import org.lwjgl.stb.STBTTFontinfo;
import org.lwjgl.stb.STBTTPackedchar;
import org.lwjgl.stb.STBTruetype;
import org.lwjgl.system.MemoryStack;

import java.nio.IntBuffer;

public class BitmapFont {
    private final GlyphData[] glyphDataArr;
    private final int charPixelHeight;
    private final int firstChar;

    public BitmapFont(TextureAtlas fontAtlas, int charPixelHeight, STBTTPackedchar.Buffer charsData, STBTTFontinfo fontInfo, TtfFile file) {
        this.glyphDataArr = new GlyphData[file.numCharsToBake()];
        this.charPixelHeight = charPixelHeight;
        this.firstChar = file.firstCharToBake();
        this.loadTextureRegionsAndGlyphData(fontAtlas, charsData, fontInfo, charPixelHeight, file.lastCharToBake());
    }

    private void loadTextureRegionsAndGlyphData(TextureAtlas fontAtlas, STBTTPackedchar.Buffer charsData, STBTTFontinfo fontInfo, int charPixelHeight, int lastChar) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            float fontScale = STBTruetype.stbtt_ScaleForPixelHeight(fontInfo, charPixelHeight);

            for (int c = this.firstChar; c <= lastChar; ++c) {
                int index = c - this.firstChar;
                STBTTPackedchar charData = charsData.get(index);
                TextureRegion charTextureRegion = fontAtlas.getRegion(charData.x0(), charData.x1(), charData.y0(), charData.y1());

                this.glyphDataArr[index] = new GlyphData(charTextureRegion, this.getCharDescent(stack, fontInfo, c, fontScale), charData.xadvance());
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

    public GlyphData getGlyphData(int c) {
        return this.glyphDataArr[c - this.firstChar];
    }

    public float getTextWidth(String text, float charScale) {
        int strLength = text.length();
        float width = 0;

        for (int i = 0; i < strLength;) {
            int c = text.codePointAt(i);

            switch (c) {
                case ' ' -> width += (this.charPixelHeight * charScale) / 2.5f;
                case '\t' -> width += (this.charPixelHeight * charScale) * 1.5f;
                case '\n' -> {
                    return width;
                }
                default -> width += this.getGlyphData(c).advance() * charScale;
            }

            i += Character.charCount(c);
        }

        return width;
    }

    public int getCharPixelHeight() {
        return this.charPixelHeight;
    }
}
