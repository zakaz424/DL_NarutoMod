#version 150

// Бьякуган (Дизайн.md, «Чакра внутри тела»): мир чёрно-белый, холодный; включается кругом от центра экрана.
uniform sampler2D DiffuseSampler;
uniform vec2 OutSize;
uniform float Spread;
uniform float Amount;

in vec2 texCoord;
out vec4 fragColor;

void main() {
    vec3 c = texture(DiffuseSampler, texCoord).rgb;
    float l = dot(c, vec3(0.3, 0.55, 0.15));
    vec3 gray = mix(vec3(l), vec3(0.86, 0.89, 0.94), 0.2 * l) * 0.95;
    vec2 d = (texCoord - 0.5) * vec2(OutSize.x / OutSize.y, 1.0);
    float r = length(d) / 0.95; // 1 — угол экрана
    float inside = 1.0 - smoothstep(Spread - 0.06, Spread, r);
    fragColor = vec4(mix(c, gray, Amount * inside), 1.0);
}