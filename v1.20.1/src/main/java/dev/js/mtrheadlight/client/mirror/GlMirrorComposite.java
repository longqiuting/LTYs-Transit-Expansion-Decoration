// 倒影合成：移植自 Simply Mirrors Plus 1.20.1（MIT，malidev）client/GlMirrorComposite（去掉 SMP 的
// 网格合并缓存 MirrorPatch/MirrorFaceSet —— 我们的镜面全是整面、不做子面拼接）。
//
// 做法（SMP 原样）：给每个镜面面片画一个四边形（顶点 = 镜面四角 − 主相机眼位，属性 Capture =
// 「镜像 pass 的 view-projection」×（镜面四角 − 镜像眼位）的 (x, y, w)）。片元用
// texture(Reflection, vCapture.xy / vCapture.z * 0.5 + 0.5) 采样镜像 target：
//   - Capture 的 x/y/w 都是眼空间坐标的线性函数，GPU 的透视插值给出的 vCapture.x / vCapture.z 正好是
//     该片元处镜像 pass 的 NDC（逐像素精确），偏视角 / 斜看不会像「顶点 UV 线性插值」那样拉花；
//   - 目标 target 是按镜面在屏幕上的包围矩形裁剪（crop）出来的子画面，capture 的 view-projection
//     已经过 crop.apply + x 翻转，所以 Capture 坐标和 target 像素一一对应（见 MirrorEngine.capture）。
//
// 直接走 GL33（和 SMP 一样），进出时完整保存/恢复 program / VAO / VBO / 活动纹理单元 / 纹理绑定 /
// sampler / depthMask / depthFunc / 四个开关，Minecraft 的 GlStateManager 缓存状态不会被带偏。
package dev.js.mtrheadlight.client.mirror;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL33;

import java.nio.FloatBuffer;
import java.util.List;

final class GlMirrorComposite implements AutoCloseable {

    /** 深度范围是否反向（0..1 近→远 = false；MC 1.20.1 是标准 -1..1 近→远，所以 false）。 */
    boolean reversedDepth;
    private int program;
    private int vao;
    private int vbo;
    private FloatBuffer staging;
    private final double[] corners = new double[12];
    private static final int[] TRIANGLE_INDICES = {0, 1, 2, 0, 2, 3};

    private FloatBuffer vertices(int floats, boolean persistent) {
        if (!persistent) {
            return BufferUtils.createFloatBuffer(floats);
        }
        if (this.staging == null || this.staging.capacity() < floats) {
            int capacity = this.staging == null ? 128 : this.staging.capacity();
            while (capacity < floats) {
                capacity = Math.max(floats, capacity * 2);
            }
            this.staging = BufferUtils.createFloatBuffer(capacity);
        }
        this.staging.clear();
        return this.staging;
    }

    /**
     * 把一组镜面面的倒影画到当前绑定的帧缓冲（主帧缓冲）。
     *
     * @param texture     镜像 target 的颜色贴图
     * @param viewProjection 主相机 view-projection（float[16] 列主序），配 eye 生成顶点位置（裁剪空间）
     * @param captureViewProjection 镜像 pass 的 view-projection（crop + 翻转后），配 capture 眼位生成采样坐标
     */
    void draw(int texture, float[] viewProjection, double eyeX, double eyeY, double eyeZ,
              float[] captureViewProjection, double captureX, double captureY, double captureZ,
              List<MirrorSurface> surfaces) {
        if (surfaces.isEmpty()) {
            return;
        }
        if (this.program == 0) {
            this.initialize();
        }
        int oldProgram = GL33.glGetInteger(35725);
        int oldVao = GL33.glGetInteger(34229);
        int oldBuffer = GL33.glGetInteger(34964);
        int oldActive = GL33.glGetInteger(34016);
        GL33.glActiveTexture(33984);
        int oldTexture = GL33.glGetInteger(32873);
        boolean samplers = GL.getCapabilities().OpenGL33 || GL.getCapabilities().GL_ARB_sampler_objects;
        int oldSampler = samplers ? GL33.glGetInteger(35097) : 0;
        if (samplers) {
            GL33.glBindSampler(0, 0);
        }
        boolean depth = GL33.glIsEnabled(2929);
        boolean cull = GL33.glIsEnabled(2884);
        boolean blend = GL33.glIsEnabled(3042);
        boolean scissor = GL33.glIsEnabled(3089);
        boolean depthMask = GL33.glGetBoolean(2930);
        int depthFunc = GL33.glGetInteger(2932);
        try {
            FloatBuffer vertices = this.vertices(Math.multiplyExact(surfaces.size(), 42), true);
            for (MirrorSurface surface : surfaces) {
                surface.writeCorners(this.corners);
                for (int index : TRIANGLE_INDICES) {
                    int at = index * 3;
                    double x = this.corners[at] - eyeX;
                    double y = this.corners[at + 1] - eyeY;
                    double z = this.corners[at + 2] - eyeZ;
                    double cx = (double) viewProjection[0] * x + (double) viewProjection[4] * y
                            + (double) viewProjection[8] * z + (double) viewProjection[12];
                    double cy = (double) viewProjection[1] * x + (double) viewProjection[5] * y
                            + (double) viewProjection[9] * z + (double) viewProjection[13];
                    double cz = (double) viewProjection[2] * x + (double) viewProjection[6] * y
                            + (double) viewProjection[10] * z + (double) viewProjection[14];
                    double cw = (double) viewProjection[3] * x + (double) viewProjection[7] * y
                            + (double) viewProjection[11] * z + (double) viewProjection[15];
                    // 注意：SMP 在这里做了 cz ± cw * 1e-5 的前后微调，把合成层推到玻璃面前面（他们自己的
                    // 镜框是单独一层后画的）。我们的倒影层放在玻璃正面之后 0.02 模型像素（见
                    // MirrorSurface.MIRROR_DEPTH），要靠玻璃 cutout 边框/磨制安山岩边框压在前面，所以
                    // 不做这个微调（它在远处相当于 0.05~0.08 格，会把倒影推到边框前面）。
                    vertices.put((float) cx).put((float) cy).put((float) cz).put((float) cw);
                    double sx = this.corners[at] - captureX;
                    double sy = this.corners[at + 1] - captureY;
                    double sz = this.corners[at + 2] - captureZ;
                    vertices.put(captureViewProjection[0] * (float) sx + captureViewProjection[4] * (float) sy
                            + captureViewProjection[8] * (float) sz + captureViewProjection[12]);
                    vertices.put(captureViewProjection[1] * (float) sx + captureViewProjection[5] * (float) sy
                            + captureViewProjection[9] * (float) sz + captureViewProjection[13]);
                    vertices.put(captureViewProjection[3] * (float) sx + captureViewProjection[7] * (float) sy
                            + captureViewProjection[11] * (float) sz + captureViewProjection[15]);
                }
            }
            vertices.flip();
            GL33.glEnable(2929);
            GL33.glDepthFunc(this.reversedDepth ? 518 : 515);
            // 写深度：多个镜面/叠放镜子时，靠前的镜面写入深度后，后面的镜面会被 LEQUAL 挡掉，
            // 避免背面镜面的倒影穿透前面的镜面；仍然只吃主场景已有深度（镜框/玻璃按原深度遮挡）。
            GL33.glDepthMask(true);
            GL33.glDisable(2884);
            GL33.glDisable(3042);
            GL33.glDisable(3089);
            GL33.glUseProgram(this.program);
            GL33.glUniform1i(GL33.glGetUniformLocation(this.program, "Reflection"), 0);
            GL33.glBindTexture(3553, texture);
            GL33.glBindVertexArray(this.vao);
            GL33.glBindBuffer(34962, this.vbo);
            GL33.glBufferData(34962, vertices, 35040);
            GL33.glDrawArrays(4, 0, Math.multiplyExact(surfaces.size(), 6));
        } finally {
            GL33.glBindBuffer(34962, oldBuffer);
            GL33.glBindVertexArray(oldVao);
            GL33.glUseProgram(oldProgram);
            GL33.glBindTexture(3553, oldTexture);
            if (samplers) {
                GL33.glBindSampler(0, oldSampler);
            }
            GL33.glActiveTexture(oldActive);
            GL33.glDepthMask(depthMask);
            GL33.glDepthFunc(depthFunc);
            set(2929, depth);
            set(2884, cull);
            set(3042, blend);
            set(3089, scissor);
        }
    }

    private static void set(int state, boolean enabled) {
        if (enabled) {
            GL33.glEnable(state);
        } else {
            GL33.glDisable(state);
        }
    }

    /**
     * 创建 shader / program / VAO / VBO。全部对象先用局部变量建，<b>只有全部成功</b>才写进
     * {@code this.program/vao/vbo}；任一步失败（编译 / 链接 / 生成失败）都在 finally 里删掉已创建的
     * shader / program / VAO / VBO 并恢复绑定。这样失败后 {@code this.program} 仍是 0：
     * 本世界由调用方（MirrorEngine）标记降级不再重试，换世界 {@code releaseAll()} 之后下一帧会真正
     * 重新 {@link #initialize()}，不会因为残留的非零 program 被 {@code draw} 跳过。
     */
    private void initialize() {
        int vertex = 0;
        int fragment = 0;
        int newProgram = 0;
        int newVao = 0;
        int newVbo = 0;
        final int oldVao = GL33.glGetInteger(34229);
        final int oldBuffer = GL33.glGetInteger(34964);
        try {
            vertex = shader(35633, "#version 150\nin vec4 Position;\nin vec3 Capture;\nout vec3 vCapture;\n"
                    + "void main() {\n"
                    + "    gl_Position = Position;\n"
                    + "    vCapture = Capture;\n"
                    + "}\n");
            fragment = shader(35632, "#version 150\nuniform sampler2D Reflection;\nin vec3 vCapture;\nout vec4 FragColor;\n"
                    + "void main() {\n"
                    + "    FragColor = vec4(texture(Reflection, vCapture.xy / vCapture.z * 0.5 + 0.5).rgb, 1.0);\n"
                    + "}\n");
            newProgram = GL33.glCreateProgram();
            GL33.glAttachShader(newProgram, vertex);
            GL33.glAttachShader(newProgram, fragment);
            GL33.glBindAttribLocation(newProgram, 0, "Position");
            GL33.glBindAttribLocation(newProgram, 1, "Capture");
            GL33.glLinkProgram(newProgram);
            if (GL33.glGetProgrami(newProgram, 35714) == 0) {
                throw new IllegalStateException(GL33.glGetProgramInfoLog(newProgram));
            }
            newVao = GL33.glGenVertexArrays();
            newVbo = GL33.glGenBuffers();
            if (newVao == 0 || newVbo == 0) {
                throw new IllegalStateException("glGenVertexArrays/glGenBuffers returned 0");
            }
            GL33.glBindVertexArray(newVao);
            GL33.glBindBuffer(34962, newVbo);
            GL33.glVertexAttribPointer(0, 4, 5126, false, 28, 0L);
            GL33.glEnableVertexAttribArray(0);
            GL33.glVertexAttribPointer(1, 3, 5126, false, 28, 16L);
            GL33.glEnableVertexAttribArray(1);
            // 全部成功：把所有权交给实例字段（局部变量置 0，finally 不再删）。
            this.program = newProgram;
            this.vao = newVao;
            this.vbo = newVbo;
            newProgram = 0;
            newVao = 0;
            newVbo = 0;
        } finally {
            if (vertex != 0) {
                GL33.glDeleteShader(vertex);
            }
            if (fragment != 0) {
                GL33.glDeleteShader(fragment);
            }
            if (newProgram != 0) {
                GL33.glDeleteProgram(newProgram);
            }
            if (newVao != 0) {
                GL33.glDeleteVertexArrays(newVao);
            }
            if (newVbo != 0) {
                GL33.glDeleteBuffers(newVbo);
            }
            GL33.glBindBuffer(34962, oldBuffer);
            GL33.glBindVertexArray(oldVao);
        }
    }

    private static int shader(int type, String source) {
        int shader = GL33.glCreateShader(type);
        GL33.glShaderSource(shader, source);
        GL33.glCompileShader(shader);
        if (GL33.glGetShaderi(shader, 35713) == 0) {
            String log = GL33.glGetShaderInfoLog(shader);
            GL33.glDeleteShader(shader);
            throw new IllegalStateException(log);
        }
        return shader;
    }

    @Override
    public void close() {
        if (this.vbo != 0) {
            GL33.glDeleteBuffers(this.vbo);
        }
        if (this.vao != 0) {
            GL33.glDeleteVertexArrays(this.vao);
        }
        if (this.program != 0) {
            GL33.glDeleteProgram(this.program);
        }
        this.program = 0;
        this.vao = 0;
        this.vbo = 0;
        this.staging = null;
    }
}
