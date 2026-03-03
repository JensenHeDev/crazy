import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.ExecutionException;
import java.nio.charset.Charset;
import java.io.FileWriter;
import java.io.BufferedWriter;
import java.io.IOException;

//java 25.0.2
//给出两种执行序列 Runnable和Callable, 给个线程执行它们,
//发现, 虽然主线程等待了每个前台线程执行完毕, 但是, 打印callableTask.isDone(), 发现为false, 为什么?
//因为没有调用callableTask.get()?
//最后一个问题, 为什么文件没有交替出现"Runnalbe"和"Callable", 每次都是其中一个出现10次, 另外一个出现10次
//出现顺序不固定, 这个倒是对的
public class MyClass {

    private static class MyRunnable implements Runnable {
        @Override
        public void run() {
            System.out.println("runnable线程开始");
            FileWriter fileWriter;
            //问题1: 因为这里用了resouce declaration, 所以BufferedWriter和FileWriter的flush/close方法是否被调用?
            try (var bufferedWriter = new BufferedWriter(fileWriter = new FileWriter("temp", Charset.forName("UTF-8"), true))) {
                for (var i = 0; i < 10; i++) {
                    bufferedWriter.write("Runnalbe");
                    bufferedWriter.newLine();
                }
            } catch(IOException e) {
                System.out.println(e.getMessage());
            }
            System.out.println("runnable线程结束");
        }
    }

    private static class MyCallable implements Callable<String> {
        @Override
        public String call() throws IOException {
            System.out.println("callable线程开始");
            var fileWriter = new FileWriter("temp", Charset.forName("UTF-8"), true);
            try (var bufferedWriter = new BufferedWriter(fileWriter)) {
                for (var i = 0; i < 10; i++) {
                    bufferedWriter.write("Callable");
                    bufferedWriter.newLine();
                }
            } //发现, 如果在方法上throws了checked 异常, 这里就不用catch了
            System.out.println("callable线程结束");
            return "Hello, World!";
        }
    }



    public static void main(String... args) throws Exception {
        System.out.println("main线程开始");
        var runnableTask = new MyRunnable();
        var callableTask = new FutureTask<String>(new MyCallable());


        var runnableThread = Thread.ofPlatform().start(runnableTask);
        var callableThread = Thread.ofPlatform().start(callableTask);
        System.out.println("callableTask is Done? " + callableTask.isDone());
        System.out.println("main线程结束");
    }
}
