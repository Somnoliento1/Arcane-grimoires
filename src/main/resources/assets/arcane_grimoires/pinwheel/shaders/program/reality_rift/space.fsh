// What lies between both halves. Everything depends only on the direction of sight, so it stays infinitely far away.
uniform float RiftTime;
uniform vec3 RiftForward;

in vec3 sight;
in float beat;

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

float clouds(vec3 p) {
    float sum = 0.0, weight = .5;
    for (int i = 0; i < 5; i++) {
        sum += weight * noise(p);
        p = p * 2.03 + 17.1;
        weight *= .5;
    }
    return sum;
}

vec3 stars(vec3 look, float pixel, float cells, float share, float size) {
    vec3 cell = floor(look * cells);
    float pick = hash(cell + 3.7);
    if (pick > share) { return vec3(0.0); }
    vec3 at = normalize(cell + .3 + .4 * vec3(hash(cell + 11.0), hash(cell + 23.0), hash(cell + 37.0)));
    float away = length(cross(look, at)) * cells, wide = max(size, pixel * cells);
    float power = pick / share;
    float twinkle = .7 + .3 * sin(RiftTime * (.1 + .3 * power) + power * 60.0);
    vec3 tint = mix(vec3(.70, .84, 1.0), vec3(1.0, .82, .62), step(.72, hash(cell + 51.0)));
    return tint * twinkle * (.35 + 1.9 * power * power * power) * exp(-away * away / (wide * wide));
}

void main() {
    vec3 look = normalize(sight);
    vec3 side = normalize(cross(RiftForward, vec3(0, 1, 0)));
    vec3 q = vec3(dot(look, side), look.y, dot(look, RiftForward));
    float drift = RiftTime * .004;
    vec3 p = q * 2.4;
    vec3 warp = vec3(clouds(p + drift), clouds(p + 5.2 - drift), clouds(p * 1.7 + 9.1));
    float gas = clouds(p * 1.4 + warp * 2.2);
    float river = exp(-pow((q.x + .32 * q.y - .10 + .5 * (warp.x - .5)) * 2.6, 2.0));

    vec3 color = vec3(.004, .003, .012);
    color += vec3(.30, .10, .82) * pow(gas, 2.6) * (.35 + 2.1 * river);
    color += vec3(.05, .24, .78) * pow(warp.y, 3.4) * 1.3;
    color += vec3(1.0, .50, .72) * pow(river * gas, 2.4) * 1.5;
    color *= mix(.22, 1.0, smoothstep(.34, .62, warp.z));

    float pixel = length(fwidth(look)) * .75;
    color += stars(look, pixel, 34.0, .10, .035);
    color += stars(look, pixel, 71.0, .11, .05) * .75;
    color += stars(look, pixel, 140.0, .05 + .22 * river, .07) * .45;

    color *= 1.0 + 1.1 * beat;
    fragColor = vec4(1.0 - exp(-color * 1.5), 1.0);
}
