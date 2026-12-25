#version 150

// How far the ground is, and how far it is with the water before it.
uniform sampler2D Sampler0;
uniform sampler2D Sampler1;

out vec4 fragColor;

void main() {
    ivec2 at = ivec2(gl_FragCoord.xy);
    // Where there is no water, everything is brought so near that nothing can be drawn before it.
    if (texelFetch(Sampler1, at, 0).r < texelFetch(Sampler0, at, 0).r) {
        discard;
    }
    gl_FragDepth = 0.0;
    fragColor = vec4(0.0);
}
