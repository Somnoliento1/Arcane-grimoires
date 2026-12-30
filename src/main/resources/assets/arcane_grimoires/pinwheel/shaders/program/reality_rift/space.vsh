layout(location = 0) in vec3 Position;
layout(location = 1) in vec4 Color;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec3 sight;
out float beat;

void main() {
    // Vertices arrive relative to the eye, so the position is also the direction it is seen in.
    sight = Position;
    beat = Color.r;
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
}
