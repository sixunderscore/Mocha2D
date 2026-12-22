package net.sixunderscore.mocha2d.graphics.resources.text;

public class BitmapFont {
    private final String resourceKey;
    private final GlyphData[] glyphDataArr;
    private final int atlasImageIndex;
    private final int charPixelHeight;
    private final int firstChar;

    public BitmapFont(String resourceKey, int atlasImageIndex, int charPixelHeight, int firstChar, int lastChar) {
        this.resourceKey = resourceKey;
        this.atlasImageIndex = atlasImageIndex;
        this.glyphDataArr = new GlyphData[lastChar - firstChar + 1];
        this.charPixelHeight = charPixelHeight;
        this.firstChar = firstChar;
    }

    public GlyphData getGlyphData(int c) {
        return this.glyphDataArr[c - this.firstChar];
    }

    public int getAtlasImageIndex() {
        return this.atlasImageIndex;
    }

    public int getCharPixelHeight() {
        return this.charPixelHeight;
    }

    void putGlyphData(int i, GlyphData glyphData) {
        this.glyphDataArr[i - this.firstChar] = glyphData;
    }

    public String getResourceKey() {
        return this.resourceKey;
    }

    public float getTextWidth(String text, float charScale) {
        int strLength = text.length();
        float width = 0;
        int c;

        for (int i = 0; i < strLength; i += Character.charCount(c)) {
            c = text.codePointAt(i);

            switch (c) {
                case ' ' -> width += (this.charPixelHeight * charScale) / 2.5f;
                case '\t' -> width += (this.charPixelHeight * charScale) * 1.5f;
                case '\n' -> {
                    return width;
                }
                default -> width += this.getGlyphData(c).advance() * charScale;
            }
        }

        return width;
    }
}
