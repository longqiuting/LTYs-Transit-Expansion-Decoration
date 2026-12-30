#version 150

uniform sampler2D Sampler0;
uniform vec4 ColorModulator;

in vec4 vertexColor;
in vec2 texCoord0;

out vec4 fragColor;

void main() {
    // 不透明玻璃回退：只取玻璃贴图的 RGB（透明像素的 alpha 直接忽略，不做 discard、不开混合），
    // 乘上顶点色（灰蓝磨砂）后强制输出 alpha=1，整块镜面就是一块实心不透明玻璃板而不是空心框。
    vec3 glass = texture(Sampler0, texCoord0).rgb;
    fragColor = vec4(glass * vertexColor.rgb * ColorModulator.rgb, 1.0);
}
