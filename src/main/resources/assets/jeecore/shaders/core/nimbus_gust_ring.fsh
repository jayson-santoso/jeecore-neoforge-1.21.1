#version 150

uniform sampler2D Sampler0;
uniform vec4 ColorModulator;
in vec2 texCoord0;
in vec4 vertexColor;
out vec4 fragColor;

void main() {
    // Preserve source sprite colors and faint fragments through their alpha fade.
    vec4 source = texture(Sampler0, texCoord0);
    vec4 color = source * vertexColor * ColorModulator;
    if (color.a < 0.003) discard;
    fragColor = color;
}
