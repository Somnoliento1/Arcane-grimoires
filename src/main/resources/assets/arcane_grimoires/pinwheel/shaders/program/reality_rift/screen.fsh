// The picture bends with every beat: a wave runs over the ground away from the cut, colours split, and the edges light the land.
#include veil:space_helper

uniform sampler2D DiffuseSampler0;
uniform sampler2D DiffuseDepthSampler;

// Positions are relative to the camera. Half width, near end and length of the strip come in RiftShape.
uniform vec3 RiftOrigin;
uniform vec3 RiftForward;
uniform vec4 RiftShape;
uniform float RiftOpening;
uniform float RiftBeat;
uniform float RiftForce;
uniform float RiftLight;
uniform float RiftCharge;
uniform float RiftPower;
uniform float RiftTime;
uniform vec4 RiftHand;

in vec2 texCoord;

out vec4 fragColor;

float profile(float along) {
    if (along <= 0.0 || along >= 1.0) { return 0.0; }
    float widest = RiftShape.w;
    if (along <= widest) { return pow(along / widest, .85); }
    float t = (along - widest) / (1.0 - widest);
    return sqrt(max(0.0, 1.0 - t * t));
}

vec3 project(vec3 local) {
    vec4 clip = VeilCamera.ProjMat * VeilCamera.ViewMat * vec4(local, 1.0);
    return vec3(clip.xy / max(clip.w, .001) * .5 + .5, clip.w);
}

void main() {
    float depth = texture(DiffuseDepthSampler, texCoord).r;
    bool solid = depth < .99999;
    vec3 place = screenToLocalSpace(texCoord, depth).xyz, offset = place - RiftOrigin;
    vec3 side = vec3(-RiftForward.z, 0.0, RiftForward.x);
    float ahead = dot(offset, RiftForward), beside = dot(offset, side);
    float nearEnd = RiftShape.y, span = RiftShape.z;
    float width = RiftShape.x * profile((ahead - nearEnd) / span) * RiftOpening;
    float beyond = max(0.0, max(nearEnd - ahead, ahead - nearEnd - span));
    float away = length(vec2(max(abs(beside) - width, 0.0), beyond));

    vec2 uv = texCoord;
    float wave = 0.0;
    if (solid && RiftForce > 0.0) {
        float front = RiftBeat * 2.8;
        wave = exp(-pow((away - front) / (1.2 + RiftBeat * .12), 2.0)) * exp(-RiftBeat * .13) * RiftForce * smoothstep(.4, 1.6, away);
        // It rises past the caster, so their body is never smeared.
        wave *= smoothstep(4.0, 10.0, length(offset.xz));
        vec3 moved = project(place + side * sign(beside) * wave * 1.1 + vec3(0.0, wave * .7, 0.0));
        if (moved.z > .1) { uv -= clamp(moved.xy - texCoord, -.06, .06) * RiftPower; }
    }

    float aspect = getAspectRatio();
    vec3 hand = project(RiftHand.xyz);
    if (RiftHand.w > 0.0 && hand.z > .1) {
        vec2 from = (texCoord - hand.xy) * vec2(aspect, 1.0);
        float heat = exp(-dot(from, from) * 26.0) * RiftHand.w * RiftPower;
        uv += heat * .0011 * vec2(sin(texCoord.y * 90.0 + RiftTime * 1.3), cos(texCoord.x * 80.0 - RiftTime * 1.1));
        // Space is drawn towards the palm while it feeds.
        uv += (texCoord - hand.xy) * heat * RiftCharge * .04;
    }

    vec3 focus = project(RiftOrigin + RiftForward * (nearEnd + span * RiftShape.w) + vec3(0.0, 10.0, 0.0));
    vec2 heart = focus.z > .1 ? clamp(focus.xy, vec2(.1), vec2(.9)) : vec2(.5);
    float punch = (.055 * RiftForce * exp(-RiftBeat * .42) + .0035 * RiftLight) * RiftPower;
    vec2 pull = (texCoord - heart) * punch;
    vec3 color = vec3(0.0), total = vec3(0.0);
    for (int i = 0; i < 9; i++) {
        float t = float(i) / 8.0;
        vec3 weight = max(vec3(0.0), 1.0 - abs(vec3(t) - vec3(0.0, .5, 1.0)) * 2.0) + .06;
        color += texture(DiffuseSampler0, clamp(uv - pull * t, .001, .999)).rgb * weight;
        total += weight;
    }
    color /= total;

    float grey = dot(color, vec3(.2126, .7152, .0722));
    color = mix(color, grey * vec3(.86, .88, 1.12), .45 * RiftCharge * RiftPower);
    if (solid) {
        float ground = smoothstep(.5, 1.3, away);
        vec3 glow = vec3(.62, .46, 1.0) * RiftLight * ground / (1.0 + away * away * .035);
        glow += vec3(.86, .78, 1.0) * wave * .8;
        float reach = distance(place, RiftHand.xyz);
        glow += vec3(.74, .68, 1.0) * RiftHand.w * .40 / (1.0 + reach * reach * .9);
        color += (color * glow * 1.7 + glow * .045) * RiftPower;
    }
    fragColor = vec4(color, 1.0);
}
