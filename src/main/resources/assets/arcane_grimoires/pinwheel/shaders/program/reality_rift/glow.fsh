in vec4 light;

out vec4 fragColor;

void main() {
    // Alpha stays at 0: Veil's bloom would otherwise brighten the scene behind the light a second time.
    fragColor = vec4(light.rgb * light.a * .45, 0.0);
}
