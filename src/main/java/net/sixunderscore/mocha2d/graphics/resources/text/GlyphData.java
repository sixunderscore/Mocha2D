package net.sixunderscore.mocha2d.graphics.resources.text;

public record GlyphData(
        int width,
        int height,
        float topLeftU, float topLeftV,
        float topRightU, float topRightV,
        float bottomLeftU, float bottomLeftV,
        float bottomRightU, float bottomRightV,
        float descent, float advance
) {}
