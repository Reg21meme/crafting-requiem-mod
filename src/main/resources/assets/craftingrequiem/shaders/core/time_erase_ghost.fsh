#version 150

// Flat colour; the texture only says where the model is see-through (a villager's hat rim, ...).
uniform sampler2D Sampler0;
uniform vec4 ColorModulator;

in vec4 vertexColor;
in vec2 texCoord0;

out vec4 fragColor;

void main() {
    if (texture(Sampler0, texCoord0).a < 0.1) {
        discard;
    }
    fragColor = vertexColor * ColorModulator;
}
