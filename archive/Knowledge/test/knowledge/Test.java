package knowledge;


import java.io.File;
import java.nio.file.Path;
import java.nio.file.Paths;




public class Test {
    public static void main(String[] args) {
        final Path path = Paths.get("test\\Test.java");
        System.out.println(path);
        System.out.println(path.getFileName());
    }
}
