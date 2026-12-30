#version 150

// The space around that much gravity. uv goes from -1 to 1, tint.a is how strong it is.
// wave is 0 for what is always pulling towards the middle, and 1 for a blow that goes outwards.
uniform sampler2D Sampler0;
uniform vec2 ScreenSize;
uniform float GameTime;

in vec3 view;
in vec3 normal;
in vec2 uv;
in vec4 tint;
in vec2 block;
flat in float wave;

out vec4 fragColor;

vec2 inside(vec2 at) { return clamp(at, vec2(0.002), vec2(0.998)); }

void main() {
    float far = length(uv);
    if (far >= 1.0) { discard; }
    float time = GameTime * 24000.0;
    float calm = 1.0 - far * far;
    float fold = sin(far * 19.0 + time * 0.55);
    float pull = far * calm * calm * (1.6 + 0.9 * fold);
    float ring = exp(-pow((far - 0.8) / 0.11, 2.0)) * smoothstep(1.0, 0.93, far);
    float bend = mix(pull, -ring * 1.4, step(0.5, wave)) * tint.a;
    vec2 here = gl_FragCoord.xy / ScreenSize;
    vec2 push = uv / max(far, 0.001) * bend * min(0.2 * block, vec2(0.06));
    vec3 seen = vec3(texture(Sampler0, inside(here + push)).r, texture(Sampler0, inside(here + push * 1.06)).g, texture(Sampler0, inside(here + push * 1.12)).b);
    float hue = mix(calm * calm * far * max(0.0, fold) * 0.5, ring * 0.28, step(0.5, wave)) * tint.a;
    fragColor = vec4(mix(seen, vec3(0.68, 0.47, 0.93), hue), 1.0);
}
