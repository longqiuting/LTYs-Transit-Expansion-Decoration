// 隔离栏绳索的网络图床下载器：只接受 http/https、禁 userInfo、最多 5 次重定向、
// 连接/读各 5 秒、总 20 秒截止、最大 8MB、Accept: image/*（对齐方速 NetworkImageLoader 的安全约束）。
// 不引用任何 net.minecraft.client.* / 服务端类：纯 JDK，只在客户端后台线程调用。
package dev.js.mtrheadlight.railing;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.util.concurrent.TimeUnit;

/** 网络图床图片下载（http/https only）。 */
public final class RopeNetImageLoader {

    /** 单张网络图片最大字节数（8MB）。 */
    public static final int MAX_BYTES = 8 * 1024 * 1024;
    /** 连接超时（毫秒）。 */
    private static final int CONNECT_TIMEOUT_MS = 5000;
    /** 读超时（毫秒）。 */
    private static final int READ_TIMEOUT_MS = 5000;
    /** 最多跟随的重定向次数。 */
    private static final int MAX_REDIRECTS = 5;
    /** 整次下载（含重定向 / 读完）的总截止（毫秒）。 */
    private static final long TOTAL_TIMEOUT_MS = 20000L;

    private RopeNetImageLoader() {
    }

    /** 是否是 http:// 或 https:// 开头（大小写不敏感）。 */
    public static boolean isHttpUrl(final String path) {
        if (path == null) {
            return false;
        }
        final String s = path.trim();
        return s.regionMatches(true, 0, "http://", 0, 7) || s.regionMatches(true, 0, "https://", 0, 8);
    }

    /**
     * 下载图片字节。失败抛 {@link IOException}，message 可直接给玩家看（中文短句）。
     */
    public static byte[] download(final String rawUrl) throws IOException {
        if (rawUrl == null || rawUrl.isBlank()) {
            throw new IOException("链接为空");
        }
        URI uri;
        try {
            uri = URI.create(rawUrl.trim());
        } catch (final IllegalArgumentException e) {
            throw new IOException("链接格式无效");
        }
        final long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(TOTAL_TIMEOUT_MS);
        for (int redirects = 0; redirects <= MAX_REDIRECTS; redirects++) {
            checkDeadline(deadline);
            validate(uri);
            final HttpURLConnection connection;
            try {
                connection = (HttpURLConnection) uri.toURL().openConnection();
            } catch (final Throwable t) {
                throw new IOException("无法连接图床", t);
            }
            try {
                connection.setInstanceFollowRedirects(false);
                connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
                connection.setReadTimeout(READ_TIMEOUT_MS);
                connection.setRequestProperty("Accept", "image/*");
                connection.setRequestProperty("User-Agent", "LTED-RopeIcon/1.0");
                final int status;
                try {
                    status = connection.getResponseCode();
                } catch (final IOException e) {
                    throw new IOException("图床无响应", e);
                }
                if (status == 301 || status == 302 || status == 303 || status == 307 || status == 308) {
                    final String target = connection.getHeaderField("Location");
                    if (target == null || target.isBlank()) {
                        throw new IOException("重定向缺少 Location");
                    }
                    try {
                        uri = uri.resolve(target.trim());
                    } catch (final IllegalArgumentException e) {
                        throw new IOException("重定向地址无效");
                    }
                    continue;
                }
                if (status != 200) {
                    throw new IOException("HTTP " + status);
                }
                final long contentLength = connection.getContentLengthLong();
                if (contentLength > MAX_BYTES) {
                    throw new IOException("图片超过 8MB 上限");
                }
                try (InputStream input = connection.getInputStream()) {
                    final ByteArrayOutputStream output = new ByteArrayOutputStream();
                    final byte[] buffer = new byte[8192];
                    int count;
                    while ((count = input.read(buffer)) != -1) {
                        checkDeadline(deadline);
                        if (output.size() + count > MAX_BYTES) {
                            throw new IOException("图片超过 8MB 上限");
                        }
                        output.write(buffer, 0, count);
                    }
                    return output.toByteArray();
                }
            } finally {
                connection.disconnect();
            }
        }
        throw new IOException("重定向次数过多");
    }

    private static void validate(final URI uri) throws IOException {
        if (uri == null) {
            throw new IOException("链接格式无效");
        }
        final String scheme = uri.getScheme();
        if (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme)) {
            throw new IOException("只支持 http/https 链接");
        }
        final String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw new IOException("链接缺少主机名");
        }
        if (uri.getUserInfo() != null) {
            throw new IOException("链接不能带用户名/密码");
        }
    }

    private static void checkDeadline(final long deadline) throws IOException {
        if (Thread.currentThread().isInterrupted()) {
            throw new IOException("下载已取消");
        }
        if (System.nanoTime() - deadline >= 0L) {
            throw new IOException("下载超时（20 秒）");
        }
    }
}
