package dev.js.mtrheadlight.railing;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.util.concurrent.TimeUnit;

public final class RopeNetImageLoader {
   public static final int MAX_BYTES = 8388608;
   private static final int CONNECT_TIMEOUT_MS = 5000;
   private static final int READ_TIMEOUT_MS = 5000;
   private static final int MAX_REDIRECTS = 5;
   private static final long TOTAL_TIMEOUT_MS = 20000L;

   private RopeNetImageLoader() {
   }

   public static boolean isHttpUrl(String path) {
      if (path == null) {
         return false;
      } else {
         String s = path.trim();
         return s.regionMatches(true, 0, "http://", 0, 7) || s.regionMatches(true, 0, "https://", 0, 8);
      }
   }

   public static byte[] download(String rawUrl) throws IOException {
      if (rawUrl != null && !rawUrl.isBlank()) {
         URI uri;
         try {
            uri = URI.create(rawUrl.trim());
         } catch (IllegalArgumentException var26) {
            throw new IOException("\u94fe\u63a5\u683c\u5f0f\u65e0\u6548");
         }

         long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(20000L);

         for(int redirects = 0; redirects <= 5; ++redirects) {
            checkDeadline(deadline);
            validate(uri);

            HttpURLConnection connection;
            try {
               connection = (HttpURLConnection)uri.toURL().openConnection();
            } catch (Throwable var25) {
               throw new IOException("\u65e0\u6cd5\u8fde\u63a5\u56fe\u5e8a", var25);
            }

            try {
               connection.setInstanceFollowRedirects(false);
               connection.setConnectTimeout(5000);
               connection.setReadTimeout(5000);
               connection.setRequestProperty("Accept", "image/*");
               connection.setRequestProperty("User-Agent", "LTED-RopeIcon/1.0");

               int status;
               try {
                  status = connection.getResponseCode();
               } catch (IOException var24) {
                  throw new IOException("\u56fe\u5e8a\u65e0\u54cd\u5e94", var24);
               }

               if (status != 301 && status != 302 && status != 303 && status != 307 && status != 308) {
                  if (status != 200) {
                     throw new IOException("HTTP " + status);
                  }

                  long contentLength = connection.getContentLengthLong();
                  if (contentLength > 8388608L) {
                     throw new IOException("\u56fe\u7247\u8d85\u8fc7 8MB \u4e0a\u9650");
                  }

                  InputStream input = connection.getInputStream();

                  byte[] var13;
                  try {
                     ByteArrayOutputStream output = new ByteArrayOutputStream();
                     byte[] buffer = new byte[8192];

                     int count;
                     while((count = input.read(buffer)) != -1) {
                        checkDeadline(deadline);
                        if (output.size() + count > 8388608) {
                           throw new IOException("\u56fe\u7247\u8d85\u8fc7 8MB \u4e0a\u9650");
                        }

                        output.write(buffer, 0, count);
                     }

                     var13 = output.toByteArray();
                  } catch (Throwable var27) {
                     if (input != null) {
                        try {
                           input.close();
                        } catch (Throwable var22) {
                           var27.addSuppressed(var22);
                        }
                     }

                     throw var27;
                  }

                  if (input != null) {
                     input.close();
                  }

                  return var13;
               }

               String target = connection.getHeaderField("Location");
               if (target == null || target.isBlank()) {
                  throw new IOException("\u91cd\u5b9a\u5411\u7f3a\u5c11 Location");
               }

               try {
                  uri = uri.resolve(target.trim());
               } catch (IllegalArgumentException var23) {
                  throw new IOException("\u91cd\u5b9a\u5411\u5730\u5740\u65e0\u6548");
               }
            } finally {
               connection.disconnect();
            }
         }

         throw new IOException("\u91cd\u5b9a\u5411\u6b21\u6570\u8fc7\u591a");
      } else {
         throw new IOException("\u94fe\u63a5\u4e3a\u7a7a");
      }
   }

   private static void validate(URI uri) throws IOException {
      if (uri == null) {
         throw new IOException("\u94fe\u63a5\u683c\u5f0f\u65e0\u6548");
      } else {
         String scheme = uri.getScheme();
         if (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme)) {
            throw new IOException("\u53ea\u652f\u6301 http/https \u94fe\u63a5");
         } else {
            String host = uri.getHost();
            if (host != null && !host.isBlank()) {
               if (uri.getUserInfo() != null) {
                  throw new IOException("\u94fe\u63a5\u4e0d\u80fd\u5e26\u7528\u6237\u540d/\u5bc6\u7801");
               }
            } else {
               throw new IOException("\u94fe\u63a5\u7f3a\u5c11\u4e3b\u673a\u540d");
            }
         }
      }
   }

   private static void checkDeadline(long deadline) throws IOException {
      if (Thread.currentThread().isInterrupted()) {
         throw new IOException("\u4e0b\u8f7d\u5df2\u53d6\u6d88");
      } else if (System.nanoTime() - deadline >= 0L) {
         throw new IOException("\u4e0b\u8f7d\u8d85\u65f6\uff0820 \u79d2\uff09");
      }
   }
}
