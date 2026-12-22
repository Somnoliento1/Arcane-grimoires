#version 150
uniform sampler2D DiffuseSampler;
uniform sampler2D ImmuneSampler;
uniform vec2 OutSize;
uniform float Mode;
uniform float Pulse;
uniform float MaskReady;
in vec2 texCoord;
out vec4 fragColor;

void main() {
    vec3 color=texture(DiffuseSampler,texCoord).rgb;
    if(Mode>0.5){
        vec2 p=(texCoord-0.5)*vec2(OutSize.x/max(1.0,OutSize.y),1.0);
        float d=length(p);
        float radius=0.03+1.01*Pulse;
        float edge=1.0-smoothstep(0.04,0.18,abs(d-radius));
        float wave=sin(3.14159265*clamp(Pulse,0.0,1.0));
        vec3 inverted=vec3(1.0)-color;
        fragColor=vec4(mix(color,inverted,clamp(edge*0.92+wave*0.10,0.0,1.0)),1.0);
    }else{
        float luma=dot(color,vec3(0.2126,0.7152,0.0722));
        // Exactly zero saturation, with restrained contrast and no opaque white veil.
        vec3 monochrome=vec3(clamp((luma-0.5)*1.08+0.49,0.0,1.0)*0.93);
        float keep=smoothstep(0.12,0.72,texture(ImmuneSampler,texCoord).a)*MaskReady;
        fragColor=vec4(mix(monochrome,color,keep),1.0);
    }
}