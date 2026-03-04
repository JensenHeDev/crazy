import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.ExecutionException;
import java.nio.charset.Charset;
import java.io.FileWriter;
import java.io.BufferedWriter;
import java.io.OutputStreamWriter;
import java.io.IOException;

//java 25.0.2
//给出两种执行序列 Runnable和Callable, 给个线程执行它们,
//发现, 虽然主线程等待了每个前台线程执行完毕, 但是, 打印callableTask.isDone(), 发现为false, 为什么?
//因为没有调用callableTask.get()?
//最后一个问题, 为什么文件没有交替出现"Runnable"和"Callable", 每次都是其中一个出现10次, 另外一个出现10次
//出现顺序不固定, 这个倒是对的
//对于上述问题, DeepSeek给出的解释是: 因为缓冲流会缓冲, 一次flush会将所有的10行内容一次写入
//那我如果更改缓冲区大小呢, 比如设置为1? 不行
//手动调用flush呢? 可以, 发现文件交替写入
public class MyClass {

    private static class MyRunnable implements Runnable {
        @Override
        public void run() {
            System.out.println("runnable线程开始");
            //FileWriter的构造函数会报checkedException
            try (var bufferedWriter = new BufferedWriter(new FileWriter("temp", Charset.forName("UTF-8"), true), 1)) {
                for (var i = 0; i < 10; i++) {
                    bufferedWriter.write("Runnable");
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
            var bufferedWriter = new BufferedWriter(fileWriter, 1);
            try (bufferedWriter) {
                for (var i = 0; i < 10; i++) {
                    bufferedWriter.write("Callable");
                    bufferedWriter.newLine();
                }
            }
            System.out.println("callable线程结束");
            return "Hello, World!";
        }
    }



    public static void main(String... args) throws Exception {
        System.out.println("main线程开始");
        var runnableTask = new MyRunnable();
        var callableTask = new FutureTask<String>(new MyCallable());


        var runnableThread = Thread.ofPlatform().unstarted(runnableTask);
        var callableThread = Thread.ofPlatform().unstarted(callableTask);



        runnableThread.setPriority(Thread.MIN_PRIORITY);
        callableThread.setPriority(Thread.MAX_PRIORITY);
        runnableThread.start();
        callableThread.start();
        callableThread.join(); //join也会导致callableTask done
        System.out.println("callableTask是否完成" + callableTask.isDone());
        System.out.println("callableTask的返回值:\t" + callableTask.get());
        System.out.println("main线程结束");
    }
}
