#version 150

in vec3 Position;
in vec2 UV0;
in vec4 Color;
in ivec2 UV2;

uniform sampler2D Sampler2;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform vec3 Daylight;

out vec2 texCoord0;
out vec4 vertexColor;
out float away;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    away = length(Position);
    texCoord0 = UV0;
    vec3 light = texelFetch(Sampler2, UV2 / 16, 0).rgb;
    // Only what the sky lights takes the colour of the sun or the moon, and there the violet nights of the game are left out.
    vec2 from = clamp(vec2(UV2) / 240.0, 0.0, 1.0);
    vec3 sky = mix(light, vec3(dot(light, vec3(0.3, 0.59, 0.11))), 1.0 - from.x) * Daylight;
    vertexColor = Color * vec4(mix(light, sky, from.y), 1.0);
}
