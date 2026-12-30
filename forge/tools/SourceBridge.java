import com.sun.source.tree.*;
import com.sun.source.util.*;
import javax.lang.model.element.*;
import javax.lang.model.type.*;
import javax.lang.model.util.*;
import javax.tools.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;
import java.io.*;

/** Translate Java symbols, including inherited members and overrides, before ForgeGradle compiles them.
 * Uses javac's attributed AST; comments, string constants and local names are not remapped. */
public final class SourceBridge extends TreePathScanner<Void, Void> {
    record Member(String name, String desc, String target) {}
    static final Map<String,String> classes = new HashMap<>();
    static final Map<String,List<Member>> members = new HashMap<>();
    static final Pattern OBJECT = Pattern.compile("L([^;]+);");
    static void mappings(Path yarn, Path moj) throws IOException {
        var official = new HashMap<String,String>();
        var names = new HashMap<String,String>();
        String owner = "";
        for (var file : List.of(moj, yarn)) {
            for (String line : Files.readAllLines(file)) {
                if (line.startsWith("c\t")) {
                    String[] c = line.split("\t");
                    owner = c[1];
                    if (file == moj) names.put(owner,c[3]);
                    else {
                        official.put(owner,c[3]);
                        String target = names.get(owner);
                        if (target != null) classes.put(c[3],target.replace('/','.').replace('$','.'));
                    }
                } else if (line.startsWith("\tm\t") || line.startsWith("\tf\t")) {
                    String[] m = line.split("\t");
                    String id = owner+"#"+m[1]+m[3]+":"+m[2];
                    if (file == moj) names.put(id,m[5]);
                    else if (names.containsKey(id)) {
                        members.computeIfAbsent(official.get(owner)+"#"+m[5], k->new ArrayList<>())
                            .add(new Member(m[5],m[2],names.get(id)));
                    }
                }
            }
        }
        members.replaceAll((k,v)->v.stream().map(m->new Member(m.name,
            OBJECT.matcher(m.desc).replaceAll(r->Matcher.quoteReplacement("L"+official.getOrDefault(r.group(1),r.group(1))+";")),m.target)).toList());
    }
    final Trees trees;
    final Elements elements;
    final Types types;
    final CompilationUnitTree unit;
    final String source;
    final NavigableMap<Integer,Edit> edits = new TreeMap<>();
    record Edit(int end,String text) {}
    SourceBridge(JavacTask task, CompilationUnitTree unit) throws IOException {
        trees = Trees.instance(task);
        elements = task.getElements();
        types = task.getTypes();
        this.unit = unit;
        source = unit.getSourceFile().getCharContent(true).toString();
    }
    String binary(TypeElement c) {return elements.getBinaryName(c).toString().replace('.','/');}
    String descriptor(TypeMirror t) {
        return switch (t.getKind()) {
            case ARRAY -> "[" + descriptor(((ArrayType)t).getComponentType());
            case DECLARED -> "L"+binary((TypeElement)((DeclaredType)t).asElement())+";";
            case TYPEVAR -> descriptor(types.erasure(t));
            case EXECUTABLE -> {
                var fn = (ExecutableType)t;
                StringBuilder out = new StringBuilder("(");
                for(var p : fn.getParameterTypes()) out.append(descriptor(p));
                yield out.append(")").append(descriptor(fn.getReturnType())).toString();
            }
            case VOID -> "V"; case LONG -> "J"; case BOOLEAN -> "Z";
            default -> t.getKind().name().substring(0,1);
        };
    }
    String lookup(TypeElement owner,String name,String desc) {
        var list = members.get(binary(owner)+"#"+name);
        if(list!=null) for(var m:list) if(m.desc.equals(desc)) return m.target;
        return null;
    }
    String mapped(Element el) {
        if (el instanceof TypeElement t) return classes.get(binary(t));
        if (el == null || !(el.getEnclosingElement() instanceof TypeElement owner)) return null;
        String name=el.getSimpleName().toString();
        if (el.getKind().isField()) return lookup(owner,name,descriptor(el.asType()));
        if (!(el instanceof ExecutableElement fn) || el.getKind()!=ElementKind.METHOD) return null;
        String desc=descriptor(fn.asType());
        String direct=lookup(owner,name,desc);
        if(direct!=null || fn.getModifiers().contains(Modifier.STATIC)) return direct;
        var queue=new ArrayDeque<TypeMirror>(types.directSupertypes(owner.asType()));
        var seen=new HashSet<Element>();
        while(!queue.isEmpty()) {
            TypeMirror base=queue.remove();
            if(!(types.asElement(base) instanceof TypeElement t) || !seen.add(t)) continue;
            var list=members.get(binary(t)+"#"+name);
            if(list!=null) {
                for (var candidate: ElementFilter.methodsIn(t.getEnclosedElements())) {
                    if(candidate.getSimpleName().contentEquals(name) && elements.overrides(fn,candidate,owner)) {
                        String result=lookup(t,name,descriptor(candidate.asType()));
                        if(result!=null) return result;
                    }
                }
            }
            queue.addAll(types.directSupertypes(base));
        }
        return null;
    }
    int start(Tree t) { return (int)trees.getSourcePositions().getStartPosition(unit,t); }
    int end(Tree t) { return (int)trees.getSourcePositions().getEndPosition(unit,t); }
    void change(int a,int b,String value) {
        if(a>=0 && b>a && value!=null && !source.substring(a,b).equals(value)) edits.put(a,new Edit(b,value));
    }
    @Override public Void visitImport(ImportTree t,Void v) {
        if(!t.isStatic() && t.getQualifiedIdentifier().toString().startsWith("net.minecraft.")) {
            change(start(t),end(t),"");
            return null;
        }
        return super.visitImport(t,v);
    }
    @Override public Void visitIdentifier(IdentifierTree t,Void v) {
        if(end(t)>=0 && !Set.of("super","this").contains(t.getName().toString()))
            change(start(t),end(t),mapped(trees.getElement(getCurrentPath())));
        return null;
    }
    @Override public Void visitMemberSelect(MemberSelectTree t,Void v) {
        var el=trees.getElement(getCurrentPath());
        String value=mapped(el);
        if(value!=null && el instanceof TypeElement) {
            change(start(t),end(t),value);
            return null;
        }
        int last=end(t);
        if(value!=null) change(last-t.getIdentifier().length(),last,value);
        return super.visitMemberSelect(t,v);
    }
    @Override public Void visitMemberReference(MemberReferenceTree t,Void v) {
        if(t.getMode()==MemberReferenceTree.ReferenceMode.INVOKE)
            change(end(t)-t.getName().length(),end(t),mapped(trees.getElement(getCurrentPath())));
        return super.visitMemberReference(t,v);
    }
    @Override public Void visitMethod(MethodTree t,Void v) {
        if(t.getReturnType()!=null && end(t)>0) {
            String value=mapped(trees.getElement(getCurrentPath()));
            if(value!=null && !value.contentEquals(t.getName())) {
                var match=Pattern.compile("\\b"+Pattern.quote(t.getName().toString())+"\\s*\\(").matcher(source);
                if(!match.find(end(t.getReturnType()))) throw new IllegalStateException(t.toString());
                change(match.start(),match.start()+t.getName().length(),value);
            }
        }
        return super.visitMethod(t,v);
    }
    String translate() {
        scan(unit,null);
        StringBuilder out=new StringBuilder(source);
        for(var entry:edits.descendingMap().entrySet()) out.replace(entry.getKey(),entry.getValue().end,entry.getValue().text);
        return out.toString();
    }
    public static void main(String[] args) throws Exception {
        mappings(Path.of(args[0]),Path.of(args[1]));
        var cp=Files.readString(Path.of(args[2])).strip();
        Path out=Path.of(args[3]);
        var paths=new ArrayList<Path>();
        for(int i=4;i<args.length;i++) try(var s=Files.walk(Path.of(args[i]))) {
            paths.addAll(s.filter(p->p.toString().endsWith(".java")).toList());
        }
        JavaCompiler compiler=ToolProvider.getSystemJavaCompiler();
        try(var fm=compiler.getStandardFileManager(null,Locale.ROOT,StandardCharsets.UTF_8)) {
            var diagnostics=new DiagnosticCollector<JavaFileObject>();
            var task=(JavacTask)compiler.getTask(null,fm,diagnostics,List.of("-proc:none","-classpath",cp,"--release","17"),null,fm.getJavaFileObjectsFromPaths(paths));
            var units=task.parse();
            task.analyze();
            var errors=diagnostics.getDiagnostics().stream().filter(d->d.getKind()==Diagnostic.Kind.ERROR).toList();
            if(!errors.isEmpty()) {
                errors.forEach(System.err::println);
                throw new IllegalStateException("Source attribution failed, check the Loom compile classpath");
            }
            for(var unit:units) {
                String src=new SourceBridge(task,unit).translate();
                var dst=out.resolve(unit.getPackageName().toString().replace('.','/')).resolve(Path.of(unit.getSourceFile().toUri()).getFileName());
                Files.createDirectories(dst.getParent());
                Files.writeString(dst,src);
            }
        }
        System.out.println("LTED source bridge: "+paths.size()+" sources");
    }
}
