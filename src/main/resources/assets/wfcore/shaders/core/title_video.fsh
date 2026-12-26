#version 150

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
uniform sampler2D Sampler2;

in vec2 texCoord0;

out vec4 fragColor;

// BT.709, limited range.
void main() {
    float y = (texture(Sampler0, texCoord0).r - 16.0 / 255.0) * (255.0 / 219.0);
    vec2 c = (vec2(texture(Sampler1, texCoord0).r, texture(Sampler2, texCoord0).r) - 128.0 / 255.0) * (255.0 / 224.0);
    fragColor = vec4(clamp(vec3(y + 1.5748 * c.y, y - 0.1873 * c.x - 0.4681 * c.y, y + 1.8556 * c.x), 0.0, 1.0), 1.0);
}
