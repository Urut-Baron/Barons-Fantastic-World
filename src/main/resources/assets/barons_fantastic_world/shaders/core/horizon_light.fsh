#version 150
in vec2 screen;
uniform vec3 Transition;
out vec4 fragColor;

void main() {
    float opening = Transition.y;
    float t = opening > 0.0 ? opening : Transition.x;
    vec2 p = screen - vec2(0.0, 0.24);
    p.x *= Transition.z;
    float r = length(p) / length(vec2(Transition.z, 1.24));
    float angle = atan(p.y, p.x + 0.000001);
    float rays = pow(max(0.0, 0.5 + 0.3*cos(13.0*angle) + 0.2*sin(23.0*angle)), 3.0);
    float reach = t*t*1.63;
    float feather = 0.065 + t*0.43;
    float edge = r - reach - rays*0.045*t;
    float halo = 1.0 - smoothstep(-feather, feather, edge);
    float streak = exp(-abs(p.y)*39.0 - abs(p.x)*2.4);
    float flare = exp(-r*5.0) * (0.38 + 0.34*rays) + streak*0.58;
    float fade = smoothstep(0.0,0.24,t);
    float a = fade * (halo + flare * (1.0-halo) * (1.0-t));
    if (opening > 0.0) a = 1.0 - fade*halo;
    vec3 tint = mix(vec3(1.0,0.932,0.81),vec3(1.0),smoothstep(0.15,0.96,a));
    fragColor = vec4(tint, clamp(a,0.0,1.0));
}
