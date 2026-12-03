#!/bin/sh

glslc -O -fshader-stage=vertex src/main/resources/shaders/vertex.glsl -o src/main/resources/shaders/vertex.spv
glslc -O -fshader-stage=fragment src/main/resources/shaders/fragment.glsl -o src/main/resources/shaders/fragment.spv