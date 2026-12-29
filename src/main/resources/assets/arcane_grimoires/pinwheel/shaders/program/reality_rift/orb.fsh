// The light in the palm: a white core, a halo, and threads of electricity that keep crawling outwards.
uniform float RiftTime;

in vec2 at;
in vec4 light;

out vec4 fragColor;

float hash(vec3 p) {
    p = fract(p * vec3(.1031, .1030, .0973));
    p += dot(p, p.yxz + 33.33);
    return fract((p.x + p.y) * p.z);
}

float noise(vec3 p) {
    vec3 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(mix(hash(i), hash(i + vec3(1, 0, 0)), f.x), mix(hash(i + vec3(0, 1, 0)), hash(i + vec3(1, 1, 0)), f.x), f.y),
               mix(mix(hash(i + vec3(0, 0, 1)), hash(i + vec3(1, 0, 1)), f.x), mix(hash(i + vec3(0, 1, 1)), hash(i + vec3(1, 1, 1)), f.x), f.y), f.z);
}

void main() {
    float reach = length(at);
    if (reach >= 1.0) { discard; }
    vec2 way = at / max(reach, .001);
    float edge = 1.0 - smoothstep(.45, 1.0, reach);
    float core = exp(-reach * reach * 260.0) * 1.5;
    float halo = .010 / (reach * reach + .012) * edge;
    float threads = 0.0;
    for (int i = 0; i < 3; i++) {
        float layer = float(i) * 19.7;
        float value = noise(vec3(way * (2.2 + float(i)) + layer, reach * 5.0 - RiftTime * .22 + layer));
        threads += pow(1.0 - abs(value * 2.0 - 1.0), 26.0);
    }
    threads *= edge * exp(-reach * 2.6);
    float rays = pow(noise(vec3(way * 7.0, RiftTime * .05)), 5.0) * exp(-reach * 4.5) * edge * 1.6;
    vec3 color = light.rgb * (halo + threads * .75 + rays) + vec3(core);
    fragColor = vec4(color * light.a, 0.0);
}
