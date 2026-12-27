#version 150
uniform vec4 ColorModulator;
uniform float GameTime;
in vec2 texCoord0;
in vec4 vertexColor;
out vec4 fragColor;
void main() {
    float a = vertexColor.a * ColorModulator.a * (1.0 - smoothstep(0.0, 1.0, texCoord0.x)) * (0.65 + 0.35 * sin(GameTime * 3141.59265));
    if (a < 0.004) discard;
    fragColor = vec4(vertexColor.rgb * ColorModulator.rgb, a);
}
