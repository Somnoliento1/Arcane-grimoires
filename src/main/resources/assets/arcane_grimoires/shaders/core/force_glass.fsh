#version 150

// Something that cannot be seen: it shows what is behind it, bent, and only its edges take a bit of color.
// uv goes around and down the arm, in blocks. tint: whether it is an edge, how recently it closed, how big it is (nothing for a
// gauntlet, 1 for something six blocks wide), and how much of it there is.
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
    float time = GameTime * 24000.0;
    vec3 eye = normalize(-view);
    vec3 out_ = normalize(normal);
    if (dot(out_, eye) < 0.0) { out_ = -out_; }
    float rim = pow(1.0 - dot(out_, eye), 2.0);

    // Something runs down the arm towards the fist, all the time.
    float run = uv.y * 9.0 - time * 0.28;
    float beat = smoothstep(0.35, 1.0, sin(run));
    vec2 here = gl_FragCoord.xy / ScreenSize;
    float size = 1.0 + 9.0 * tint.b;
    vec2 push = size * (out_.xy * (0.17 + 0.16 * rim) + vec2(sin(run * 3.0 + view.x * 30.0), cos(run * 3.0 + view.y * 30.0)) * 0.011) * block * tint.a;
    vec3 seen = vec3(texture(Sampler0, inside(here + push)).r, texture(Sampler0, inside(here + push * (1.0 + 0.1 / size))).g, texture(Sampler0, inside(here + push * (1.0 + 0.2 / size))).b);

    // Thin veins that wander over it.
    vec2 p = uv * 15.0;
    float drift = 0.6 * sin(p.x * 1.7 + time * 0.07 + 1.8 * sin(p.y * 1.1 - time * 0.11)) + 0.4 * sin(p.y * 2.3 - time * 0.16 + 1.5 * sin(p.x * 1.3 + time * 0.06));
    float vein = smoothstep(0.13, 0.0, abs(drift)) * (0.35 + 0.65 * beat);

    seen = mix(seen * (1.0 - 0.16 * rim), vec3(0.58, 0.34, 0.95), clamp(0.07 + 0.8 * rim + 0.1 * beat, 0.0, 0.85));
    seen = mix(seen, vec3(0.90, 0.82, 1.0), clamp(tint.r * (0.06 + 0.55 * beat) + 0.42 * vein + 0.75 * tint.g, 0.0, 0.9));
    fragColor = vec4(mix(texture(Sampler0, inside(here)).rgb, seen, tint.a), 1.0);
}
