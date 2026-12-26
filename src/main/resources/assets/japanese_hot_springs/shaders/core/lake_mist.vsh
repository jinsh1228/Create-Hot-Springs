#version 150

in vec3 Position;
in vec2 UV0;
in vec4 Color;
in ivec2 UV2;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec3 mistCoords;
flat out vec2 mistPhase;
flat out int mistMode;
out vec4 vertexColor;

const float TWO_PI = 6.28318530718;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    int kind = UV2.x & 3;
    float roll = float(UV2.x >> 2) * (TWO_PI / 8192.0);
    float beat = float(UV2.y) * (TWO_PI / 16384.0);
    if (kind < 2) {
        float pv = kind == 0 ? -1.15 : 1.15;
        mistCoords = vec3(UV0.x, pv, UV0.y);
        mistMode = 0;
    } else {
        mistCoords = vec3(UV0.x, UV0.y, 0.0);
        mistMode = kind - 1;
    }
    mistPhase = vec2(roll, beat);
    vertexColor = Color;
}
