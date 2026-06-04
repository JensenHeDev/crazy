package foo.bar;

//record允许的最小访问权限为包访问权限
public record Record(String one, String other) {
    /*
    我将其理解为实例初始化块.
    作用有两点:
        1. 实例初始化块, 所以, 可以算作canonical constructor的一部分
        2. 修改JVM提供的canonical constructor的访问权限(其默认的访问权限与record保持一致)
    */
    public Record {
        IO.println("canonical constructor");
        // this.one = one; //与instance initailizer不同, 会在canonical constructor调用后调用,所以, 这里报错: 试图修改final变量
        // this(one, other); //因为作为作为实例初始化块, 可以认为是canonical constructor的一部分, 所以不允许无限递归调用
    }

    /*
    non-canonical constructor
    其权限操作符可以是任意的
    因为是non-canonical constructor, 所以必须显式调用cononical constructor
    */
    public Record() {
        IO.println("bar");
        // this.one = "A"; //取消注释, 下一行会报错.error: variable one might already have been assigned
        this("A", "B");
    }

    //non-canonical constructor
    private Record(String one, String other, String foo) { //
        IO.println(foo);
        this(one, other); //因为是non-canonical constructor, 所以必须调用canonical constructor
    }

    //cononical constructor.JVM已经提供, 可以自己覆盖, 要求有三个:
    // 1. 参数名称要与类中参数列表一样
    // 2. 必须要在这个方法中初始化所有的参数
    // 3. 不能与上述类似对象初始化块同时出现
    // public Record(String one, String other) {
    //     IO.println("cononical constructor");
    //     this.one = one;
    //     this.other = other;
    // }
}
