#version 150

in vec3 Position;
in vec2 UV0;
in vec4 Color;
in vec3 Normal;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec3 view;
out vec3 normal;
out vec2 uv;
out vec4 tint;
// How much of the screen a block takes at this distance.
out vec2 block;
flat out float wave;

void main() {
    vec4 at = ModelViewMat * vec4(Position, 1.0);
    gl_Position = ProjMat * at;
    view = at.xyz;
    normal = mat3(ModelViewMat) * Normal;
    uv = UV0;
    tint = Color;
    block = vec2(ProjMat[0][0], ProjMat[1][1]) * 0.5 / max(0.2, -at.z);
    wave = Normal.x;
}
