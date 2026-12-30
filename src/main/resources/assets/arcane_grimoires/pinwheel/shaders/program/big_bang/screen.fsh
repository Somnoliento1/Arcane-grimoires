// Fin del Espacio: light falls around the black hole, its disk burns, and the blast sends one wave through the picture.
uniform sampler2D DiffuseSampler0;
uniform sampler2D DiffuseDepthSampler;

// The matrices of the world as the game drew it, sway of the walk included. Positions are relative to the point where
// every line of sight starts, which that sway moves away from the camera. HoleSize is the radius of the shadow and HoleFire the strength of the disk.
uniform mat4 SceneMatrix;
uniform mat4 SceneInverse;
uniform vec3 HoleCenter;
uniform vec3 HoleAxis;
uniform vec3 HoleEast;
uniform float HoleSize;
uniform float HoleFire;
uniform float HoleTime;
uniform float HoleFall;
uniform float HoleQuiet;
uniform float BangAge;
uniform float EffectPower;

in vec2 texCoord;

out vec4 fragColor;

const int STEPS = 110;

float hash(vec2 p) {
    vec3 q = fract(vec3(p.xyx) * .1031);
    q += dot(q, q.yzx + 33.33);
    return fract((q.x + q.y) * q.z);
}

/** Repeats every `turn` cells along x, so the disk closes without a seam. */
float noise(vec2 p, float turn) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = mod(i.x, turn), b = mod(i.x + 1.0, turn);
    return mix(mix(hash(vec2(a, i.y)), hash(vec2(b, i.y)), f.x), mix(hash(vec2(a, i.y + 1.0)), hash(vec2(b, i.y + 1.0)), f.x), f.y);
}

float streaks(float angle, float radius) {
    float turn = angle / 6.2831853 + .5;
    return .50 * noise(vec2(turn * 9.0, radius * 5.0), 9.0) + .30 * noise(vec2(turn * 21.0, radius * 13.0 + 7.0), 21.0)
            + .20 * noise(vec2(turn * 47.0, radius * 34.0 + 19.0), 47.0);
}

vec3 project(vec3 local) {
    vec4 clip = SceneMatrix * vec4(local, 1.0);
    return vec3(clip.xy / max(clip.w, .001) * .5 + .5, clip.w);
}

vec3 unproject(vec2 uv, float depth) {
    vec4 local = SceneInverse * vec4(vec3(uv, depth) * 2.0 - 1.0, 1.0);
    return local.xyz / local.w;
}

/** Light and cover of the disk at one point of its plane. `x` is the distance in shadow radii. */
vec4 disk(vec3 hit, vec3 heading, float x) {
    vec3 north = cross(HoleAxis, HoleEast);
    float angle = atan(dot(hit, north), dot(hit, HoleEast));
    float speed = .30 * pow(1.3 / x, 1.5) * (1.0 + 2.2 * HoleFall);
    // Two turns of the same gas take over from each other, so the inner edge never winds up into threads.
    float cycle = 34.0, first = mod(HoleTime, cycle), second = mod(HoleTime + cycle * .5, cycle);
    float share = abs(first / cycle * 2.0 - 1.0);
    float gas = mix(streaks(mod(angle - first * speed + 9.42477, 6.2831853) - 3.14159, x),
                    streaks(mod(angle - second * speed + 9.42477, 6.2831853) - 3.14159, x + 3.7), share);
    float inner = smoothstep(1.10, 1.32, x), outer = 1.0 - smoothstep(2.6, 4.9, x);
    float thick = inner * outer * smoothstep(.30, .72, gas + .16 * (1.0 - smoothstep(1.2, 2.6, x)));
    vec3 motion = normalize(cross(HoleAxis, hit));
    float toward = dot(motion, -heading), boost = pow(max(.15, 1.0 + .34 * toward), 2.0);
    float heat = clamp(1.35 / x - .20 + .12 * toward + .75 * (gas - .5), 0.0, 1.0);
    vec3 tint = heat < .34 ? mix(vec3(.10, .07, .62), vec3(.44, .15, 1.0), heat / .34)
            : heat < .64 ? mix(vec3(.44, .15, 1.0), vec3(1.0, .34, .52), (heat - .34) / .30)
            : mix(vec3(1.0, .34, .52), vec3(1.0, .80, .48), (heat - .64) / .36);
    float power = (.35 + 1.5 * heat * heat) * boost * (.15 + 1.9 * gas * gas) * HoleFire;
    return vec4(tint * power * thick, min(.94, thick * 1.05 * min(1.0, HoleFire)));
}

vec3 scene(vec2 uv) { return texture(DiffuseSampler0, clamp(uv, .001, .999)).rgb; }

void main() {
    float depth = texture(DiffuseDepthSampler, texCoord).r;
    bool solid = depth < .99999;
    vec3 place = unproject(texCoord, depth);
    vec3 look = normalize(unproject(texCoord, .5));
    float wall = solid ? length(place) : 1e6;
    float gap = length(HoleCenter);

    vec2 uv = texCoord;
    vec3 front = vec3(0.0);
    float covered = 0.0, halo = 0.0, night = 0.0;
    bool swallowed = false;

    if (HoleSize > .01) {
        float bound = HoleSize * 6.2 + 1.0, mass = HoleSize * .385;
        float along = dot(HoleCenter, look), miss = gap * gap - along * along;
        float chord = bound * bound - miss;
        float start = chord > 0.0 ? max(0.0, along - sqrt(chord)) : 1e9;
        if (chord > 0.0 && along + sqrt(chord) > 0.0 && start < wall) {
            float walked = start, nearest = 1e9;
            vec3 p = look * start - HoleCenter, v = look;
            float side = dot(p, HoleAxis);
            bool inside = true;
            for (int i = 0; i < STEPS && inside; i++) {
                float r = length(p);
                nearest = min(nearest, r);
                if (r < mass * 1.03) { swallowed = true; break; }
                if (r > bound && dot(p, v) > 0.0) { break; }
                float dt = clamp(r * .085, mass * .05, bound * .09);
                if (walked + dt > wall) { dt = max(0.0, wall - walked); inside = false; }
                vec3 spin = cross(p, v);
                // The pull fades out towards the bound, so the bent picture joins the straight one.
                float reach = 1.0 - smoothstep(bound * .45, bound * .98, r);
                v += -1.5 * mass * dot(spin, spin) * p / pow(r, 5.0) * dt * reach;
                vec3 q = p + v * dt;
                float next = dot(q, HoleAxis);
                if (side * next < 0.0 && covered < .985) {
                    vec3 hit = mix(p, q, side / (side - next));
                    float x = length(hit) / HoleSize;
                    if (x > 1.1 && x < 4.95) {
                        vec4 gas = disk(hit, normalize(v), x);
                        front += (1.0 - covered) * gas.rgb;
                        covered += (1.0 - covered) * gas.a;
                    }
                }
                // A thin haze keeps the disk visible when it is seen from its edge.
                float x = r / HoleSize, high = next / HoleSize;
                float haze = exp(-high * high * 90.0) * smoothstep(1.1, 1.5, x) * (1.0 - smoothstep(2.0, 4.4, x));
                front += (1.0 - covered) * vec3(.62, .40, 1.0) * haze * HoleFire * dt / HoleSize * .8;
                p = q;
                side = next;
                walked += dt;
            }
            float ring = nearest / (mass * 1.5);
            halo = exp(-abs(ring - 1.0) * 5.0) * HoleFire * (swallowed ? .25 : 1.0);
            // Space gets dark around the hole, so its light also reads at noon.
            night = (1.0 - smoothstep(HoleSize * .9, bound * .92, nearest)) * min(1.0, HoleFire);
            if (!swallowed) {
                vec3 seen = p + HoleCenter + (inside ? v * 400.0 : vec3(0.0));
                vec3 bent = project(seen);
                vec2 shift = bent.z > .05 ? bent.xy - texCoord : vec2(0.0);
                for (int i = 0; i < 4; i++) {
                    vec2 at = texCoord + shift;
                    // Whoever stands in front of the hole must not be smeared around it.
                    vec2 safe = clamp(at, .001, .999);
                    float met = texture(DiffuseDepthSampler, safe).r;
                    if (met > .99999 || length(unproject(safe, met)) > gap - bound) { break; }
                    shift *= .55;
                }
                uv += shift;
            }
        }
    }

    float wave = 0.0, blast = 0.0;
    if (BangAge >= 0.0) {
        blast = exp(-BangAge * .11);
        // A shell of bent air: strongest where the line of sight only touches it.
        float shell = 2.0 + 52.0 * (1.0 - exp(-BangAge * .085));
        float nearby = max(0.0, dot(HoleCenter, look));
        float edge = length(HoleCenter - look * min(nearby, wall));
        wave = exp(-pow((edge - shell) / (1.4 + BangAge * .10), 2.0)) * exp(-BangAge * .075);
        vec3 heart = project(HoleCenter);
        if (heart.z > .1) { uv += (heart.xy - texCoord) * wave * .10 * EffectPower; }
    }

    vec3 focus = project(HoleCenter);
    vec2 heart = focus.z > .1 ? clamp(focus.xy, vec2(.05), vec2(.95)) : vec2(.5);
    float punch = (.010 * HoleFall + .10 * (BangAge >= 0.0 ? exp(-BangAge * .30) : 0.0) + .02 * HoleQuiet) * EffectPower;
    vec3 color = vec3(0.0);
    if (punch > .0005 || wave > .01) {
        vec2 pull = (texCoord - heart) * (punch + wave * .02 * EffectPower);
        vec3 total = vec3(0.0);
        for (int i = 0; i < 9; i++) {
            float t = float(i) / 8.0;
            vec3 weight = max(vec3(0.0), 1.0 - abs(vec3(t) - vec3(0.0, .5, 1.0)) * 2.0) + .06;
            color += scene(uv - pull * t) * weight;
            total += weight;
        }
        color /= total;
    } else {
        color = scene(uv);
    }

    if (solid) {
        float reach = distance(place, HoleCenter);
        vec3 glow = vec3(.60, .42, 1.0) * HoleFire * HoleSize * .30 / (1.0 + reach * reach * .012);
        glow += vec3(1.0, .82, .92) * blast * 1.1 / (1.0 + reach * reach * .0016) + vec3(.80, .72, 1.0) * wave * .4;
        color += (color * glow * 1.5 + glow * .03) * EffectPower;
    }
    // The beat of nothing before the blast takes every colour away.
    float grey = dot(color, vec3(.2126, .7152, .0722));
    color = mix(color, grey * vec3(.50, .48, .66), .85 * HoleQuiet * EffectPower);

    color *= mix(vec3(1.0), vec3(.05, .035, .10), night * .92);
    if (swallowed) { color = vec3(0.0); }
    front += vec3(.86, .74, 1.0) * halo * .55 * (1.0 - covered);
    color = color * (1.0 - covered) + 1.0 - exp(-front * 1.25);
    fragColor = vec4(color, 1.0);
}
