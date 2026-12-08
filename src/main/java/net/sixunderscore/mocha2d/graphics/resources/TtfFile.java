package net.sixunderscore.mocha2d.graphics.resources;

public record TtfFile(String path, int charPixelHeight, String resourceKey, int firstCharToBake, int lastCharToBake) {
    public int numCharsToBake() {
        return this.lastCharToBake - this.firstCharToBake + 1;
    }
}