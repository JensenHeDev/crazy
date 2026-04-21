# compile-run-package-java

#### 编译, 运行, 打包java项目

#### 安装教程

```
cp EntrypointFinder.java WriteArgumentFile.java runj <任意Path路径>
chomod u+x <任意Path路径>/runj
```

#### 使用说明

要求: 资源文件必须保存在项目根目录下的resources文件夹下, 否则不会被打包到jar中
项目根目录下:

```
runj [-c|-compile|--compile] #编译项目
runj -r|-run|--run [args...] #运行项目
runj -p|-package|--package #打jar包
```

