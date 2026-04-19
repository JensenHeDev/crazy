package com.example;

import java.util.Properties;
import java.nio.file.Files;
import java.nio.file.Path;
import java.io.InputStream;
import java.io.IOException;

public class MyMain {
    public static void main(String... args) throws IOException {
        Properties prop = new Properties();

        /*InputStream inputStream = MyMain.class
            //.getClassLoader()
            .getResourceAsStream("resources/foo/application.properties");
        if (inputStream != null) {
            prop.load(inputStream);
            System.out.println(prop.getProperty("welcome.message"));
        } else {
            System.out.println("找不到资源文件");
        }
        */

        prop.load(Files.newBufferedReader(Path.of("resources/application.properties")));
        System.out.println(prop.getProperty("welcome.message"));
    }
}
