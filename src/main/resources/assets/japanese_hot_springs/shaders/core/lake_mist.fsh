#version 150

in vec3 mistCoords;
flat in vec2 mistPhase;
flat in int mistMode;
in vec4 vertexColor;

uniform vec4 ColorModulator;

out vec4 fragColor;

void main() {
    float alpha;
    if (mistMode == 0) {
        float roll = mistPhase.x;
        float pu = mistCoords.x;
        float pv = mistCoords.y;
        float u0 = pu - 0.13 * sin(roll + 3.0 * pv);
        float v = pv - 0.14 * cos(5.0 * u0 - roll);
        float u = pu - 0.13 * sin(roll + 3.0 * v);
        float a = max(0.0, 1.0 - u * u - v * v);
        float base = vertexColor.a * a * a;
        if (base < 1.0 / 255.0) {
            discard;
        }
        float bend = 1.4 * cos(6.0 * u - roll);
        float beat = sin(7.0 * v + mistPhase.y);
        float fold = sin(roll + v * 5.0 + u * 3.0 + bend);
        float eddy = cos(8.0 * u + 3.0 * v + roll) * beat;
        float density = clamp(0.62 + 0.27 * fold + 0.36 * eddy, 0.05, 1.0);
        alpha = base * density * clamp(mistCoords.z * 2.0, 0.0, 1.0);
    } else if (mistMode == 1) {
        float u = mistCoords.x;
        float v = mistCoords.y;
        float curl = sin(mistPhase.x + 3.0 * u + cos(v * 4.0 + mistPhase.y));
        float billow = cos(2.0 * v + mistPhase.y + 1.3 * curl);
        alpha = clamp(vertexColor.a * (0.83 + 0.18 * curl + 0.16 * billow), 0.0, 1.0);
    } else {
        alpha = vertexColor.a;
    }
    if (alpha < 1.0 / 255.0) {
        discard;
    }
    fragColor = vec4(vertexColor.rgb, alpha) * ColorModulator;
}
