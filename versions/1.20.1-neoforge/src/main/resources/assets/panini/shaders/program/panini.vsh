#version 150

in vec4 Position;

uniform mat4 ProjMat;
uniform vec2 OutSize;

out vec2 texCoord;

void main() {
    vec4 outPos = ProjMat * vec4(Position.xy, 0.0, 1.0);
    gl_Position = vec4(outPos.xy, 0.2, 1.0);
    // PostChain draws a (0,0)-(width,height) quad; v=0 is the bottom of the target.
    texCoord = Position.xy / OutSize;
}
