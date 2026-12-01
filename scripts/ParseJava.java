import javax.tools.*;
import com.sun.source.util.JavacTask;
import java.nio.file.*;
import java.util.*;
class ParseJava {
 public static void main(String[] args) throws Exception {
 var compiler=ToolProvider.getSystemJavaCompiler();var diag=new DiagnosticCollector<JavaFileObject>();
 try(var fm=compiler.getStandardFileManager(diag,null,null);var paths=Files.walk(Path.of(args[0]))) {
 var files=paths.filter(p->p.toString().endsWith(".java")).map(Path::toFile).toList();
 var task=(JavacTask)compiler.getTask(null,fm,diag,List.of("-proc:none"),null,fm.getJavaFileObjectsFromFiles(files));
 task.parse();for(var d:diag.getDiagnostics())System.out.println(d);if(diag.getDiagnostics().stream().anyMatch(d->d.getKind()==Diagnostic.Kind.ERROR))System.exit(1);System.out.println("Java syntax: "+files.size()+" source files parsed"); }
 }
}
