#version 150

// The puffs of vapour, how far the ground is, and how far whatever was drawn first is, the hand and glass with it.
uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
uniform sampler2D Sampler3;

uniform vec2 ScreenSize;
uniform float DepthScale;
uniform float Far;
uniform float Reach;

in vec2 texCoord0;
in vec4 vertexColor;
in float away;

out vec4 fragColor;

// The hand is drawn into the nearest part of the depth, where nothing of the world can be.
const float HAND = 0.5626;
const float NEAR = 0.05;
const float SOFT = 0.45;

float blocks(float depth) {
    return 2.0 * NEAR * Far / (Far + NEAR - (depth * 2.0 - 1.0) * (Far - NEAR));
}

void main() {
    vec2 at = gl_FragCoord.xy / ScreenSize * DepthScale;
    if (texture(Sampler3, at).r < HAND) {
        discard;
    }
    float ground = texture(Sampler1, at).r;
    float room = ground >= 1.0 ? SOFT : blocks(ground) - 1.0 / gl_FragCoord.w;
    if (room <= 0.0) {
        discard;
    }
    vec4 color = texture(Sampler0, texCoord0) * vertexColor;
    color.a *= smoothstep(0.0, SOFT, room) * (1.0 - smoothstep(0.7, 1.0, away / Reach));
    fragColor = color;
}
