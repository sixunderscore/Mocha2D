package net.sixunderscore.mocha2d.graphics.resources.text;

import net.sixunderscore.mocha2d.graphics.resources.textures.TextureRegion;

public record GlyphData(
        TextureRegion textureRegion,
        float descent, float advance
) {}
