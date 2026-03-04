import java.nio.charset.Charset;
import java.io.IOException;
import java.io.FileWriter;
import java.io.BufferedWriter;

/*
给出继承链
java.lang.Object
    java.io.Writer
        java.io.BufferedWriter
        java.io.OutputStreamWriter: An OutputStreamWriter is a bridge from character streams to byte streams: Characters written to it are encoded into bytes using a specified charset.
            java.io.FileWriter
*/
public class MyClass {

    private static class MyFileWriter extends FileWriter {
        private MyFileWriter(String fileName,  Charset charset, boolean append) throws IOException {
            super(fileName, charset, append); //这个方法会报checked exception
        }

        @Override
        public void close() throws IOException {
            super.close();
            System.out.println("MyFileWriter.close被调用");
        }
    }

    private static class MyBufferedWriter extends BufferedWriter{
        private MyBufferedWriter(MyFileWriter writer) {
            super(writer); //这个方法不会报checked exception
        }

        @Override
        public void close() throws IOException {
            super.close();
            System.out.println("MyBufferWriter.close被调用");
        }
    }

    public static void main(String... args) throws IOException {
        var fw = new MyFileWriter("temp", Charset.forName("UTF-8"), true);
        var bw = new MyBufferedWriter(fw);
        try (bw) { //对包装流的resource declaration会调用其自身和其包装的节点流的close方法
            bw.write("test");
            bw.newLine();
        }
    }
}
