import org.objectweb.asm.*;
import java.net.*;
import java.io.*;
import java.util.*;
import net.fabricmc.loader.impl.transformer.PackageAccessFixer;
class TestLaunch extends URLClassLoader {
 TestLaunch(URL[]cp){super(cp,ClassLoader.getPlatformClassLoader());}
 @Override protected Class<?> findClass(String n)throws ClassNotFoundException{
  if(!n.startsWith("net.minecraft."))return super.findClass(n);
  try(var in=getResourceAsStream(n.replace('.','/')+".class")){
   if(in==null)throw new ClassNotFoundException(n);
   ClassReader r=new ClassReader(in);ClassWriter w=new ClassWriter(r,0);r.accept(new PackageAccessFixer(Opcodes.ASM9,w),0);byte[] b=w.toByteArray();return defineClass(n,b,0,b.length);
  }catch(IOException e){throw new ClassNotFoundException(n,e);}
 }
 public static void main(String[]args)throws Exception{
  ArrayList<URL> cp=new ArrayList<>();for(var s:System.getProperty("java.class.path").split(";"))cp.add(new File(s).toURI().toURL());
  var loader=new TestLaunch(cp.toArray(new URL[0]));var err=System.err;try{Thread.currentThread().setContextClassLoader(loader);loader.loadClass("dev.js.mtrheadlight.xiamen.fangsu.PairTest").getMethod("main",String[].class).invoke(null,(Object)args);}catch(Throwable ex){ex.printStackTrace(err);System.exit(1);}
 }
}

