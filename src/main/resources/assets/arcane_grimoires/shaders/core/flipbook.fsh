#version 150

// The shader of the game throws away everything under a tenth of opacity, which cuts thin gas into speckles.
uniform sampler2D Sampler0;

in vec2 at;
in vec4 tint;

out vec4 fragColor;

void main() {
    fragColor = texture(Sampler0, at) * tint;
}
