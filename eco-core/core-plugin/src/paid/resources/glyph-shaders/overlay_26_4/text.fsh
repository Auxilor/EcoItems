#version 330
#extension GL_ARB_separate_shader_objects : require

// EcoItems animated glyph shader.
// Frames of an animated glyph are stacked at the same position; each frame
// is tagged with a magic text color (R=254, G=loop|fps, B=frame|count) and
// this shader shows only the frame matching the current GameTime.
//
// 26.4 replaced the IS_GUI and IS_SEE_THROUGH defines with
// AFFECTED_BY_FOG_AND_LIGHT and applies fog before the order-independent
// transparency accumulation, so the output side mirrors vanilla's text.fsh.

#ifdef AFFECTED_BY_FOG_AND_LIGHT
#include <minecraft:fog.glsl>
#endif

#include <minecraft:dynamictransforms.glsl>
#include <minecraft:oit.glsl>

uniform sampler2D Sampler0;

#ifdef AFFECTED_BY_FOG_AND_LIGHT
layout(location = 0) in float sphericalVertexDistance;
layout(location = 1) in float cylindricalVertexDistance;
#endif

layout(location = 2) in vec4 vertexColor;
layout(location = 3) in vec2 texCoord0;

#ifndef OIT_ALPHA_ONLY
layout(location = 0) out vec4 fragColor;
#endif

vec4 ecoitems_sample_text() {
    vec4 texel = texture(Sampler0, texCoord0);
#ifdef IS_GRAYSCALE
    return texel.rrrr;
#else
    return texel;
#endif
}

vec4 ecoitems_final_color(vec4 color) {
#ifdef AFFECTED_BY_FOG_AND_LIGHT
    color = apply_fog(color, sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, FogColor);
#endif

#ifdef OIT_ACCUMULATE
    color = sampleColorForAccumulation(color);
#endif

    return color;
}

void main() {
    vec4 color = ecoitems_sample_text() * vertexColor * ColorModulator;

    if (color.a < 0.1) {
        discard;
    }

#ifdef OIT_ALPHA_ONLY
    executeAlphaOnlyPhase(gl_FragCoord.z, color.a);
#else
    fragColor = ecoitems_final_color(color);
#endif
}
