package cwydbdemo;

/**
 * 测试设置指南
 * 
 * 在运行任何测试之前，请按照以下步骤操作：
 */
public class TestSetupGuide {

  public static void main(String[] args) {
    System.out.println("==========================================");
    System.out.println("KV数据库测试设置指南");
    System.out.println("==========================================");
    System.out.println();
    System.out.println("步骤1: 启动服务端");
    System.out.println("  方式1 - IDE启动:");
    System.out.println("    1. 打开 src/main/java/cwydbdemo/controller/ServerMain.java");
    System.out.println("    2. 右键点击文件，选择 'Run ServerMain.main()'");
    System.out.println("    3. 或者运行 NioServerMain.java");
    System.out.println();
    System.out.println("  方式2 - 命令行启动:");
    System.out.println("    mvn compile");
    System.out.println("    java -cp target/classes cwydbdemo.controller.ServerMain");
    System.out.println();
    System.out.println("步骤2: 验证服务端启动成功");
    System.out.println("  应该看到类似输出:");
    System.out.println("    服务器启动，监听端口: 8888");
    System.out.println("    等待客户端连接...");
    System.out.println();
    System.out.println("步骤3: 运行测试");
    System.out.println("  方式1 - IDE运行:");
    System.out.println("    右键点击测试类，选择 'Run Test'");
    System.out.println();
    System.out.println("  方式2 - Maven运行:");
    System.out.println("    mvn test");
    System.out.println("    mvn test -Dtest=FunctionalTest");
    System.out.println();
    System.out.println("常见问题:");
    System.out.println("  1. 端口被占用: 修改 ServerMain.java 中的端口号");
    System.out.println("  2. 连接被拒绝: 确保服务端已启动");
    System.out.println("  3. 防火墙阻止: 检查防火墙设置");
    System.out.println();
    System.out.println("测试端口配置:");
    System.out.println("  - SimpleClient: 默认连接 localhost:8888");
    System.out.println("  - ClusterClient: 默认连接 localhost:8889");
    System.out.println("==========================================");
  }
}