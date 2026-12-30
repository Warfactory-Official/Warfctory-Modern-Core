#version 150

uniform sampler2D Sampler0;
uniform float GameTime;
uniform float Infrared;

in vec2 texCoord0;

out vec4 fragColor;

float grain(vec2 cell) {
    return fract(sin(dot(cell, vec2(12.9898, 78.233))) * 43758.5453);
}

void main() {
    vec3 seen = texture(Sampler0, texCoord0).rgb;
    float grey = dot(seen, vec3(0.299, 0.587, 0.114));
    vec3 day = pow(mix(vec3(grey), seen, 0.2) * vec3(0.94, 1.0, 0.96), vec3(0.8));
    vec3 night = vec3(0.92, 0.97, 1.0) * pow(grey, 0.75);
    vec3 color = mix(day, night, Infrared);
    color += (grain(floor(texCoord0 * vec2(240.0, 180.0)) + floor(GameTime * 6000.0)) - 0.5) * 0.05;
    float lines = texCoord0.y * 180.0;
    color *= 1.0 - 0.05 * (1.0 - smoothstep(0.2, 0.4, fwidth(lines))) * (1.0 - sin(lines * 6.2831853));
    vec2 off = texCoord0 - 0.5;
    color *= 1.0 - 0.9 * dot(off, off);
    fragColor = vec4(color, 1.0);
}
