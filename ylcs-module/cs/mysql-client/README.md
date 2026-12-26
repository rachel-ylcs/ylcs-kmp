# MySQL Client

`:ylcs-module:cs:mysql-client` 提供单库客户端、连接池和事务。Native 使用 MariaDB Connector/C，JVM 与 Android 使用 MariaDB Connector/J。JS 和 Wasm JS 保留同一套 API，调用 `connect` 时抛出 `MysqlUnsupportedPlatformException`。

```kotlin
val mysql = MysqlClient.connect(options)
try {
    val accounts = mysql.query("SELECT uid, name FROM user WHERE uid = ?", uid)
    val execution = mysql.transaction {
        execute("UPDATE user_data SET coin = coin + ? WHERE uid = ?", amount, uid)
    }
} finally {
    mysql.close()
}
```

- `MysqlExecutor` 同时用于客户端和事务。事务块独占一个连接，正常结束提交，抛出异常时回滚。通过池直接执行的 SQL 应避免修改连接级状态。会话时区可在 `MysqlClientOptions.sessionTimeZone` 设置。
- `query` 返回有序的列元数据和结果行。整数、定点数、日期时间与 JSON 以文本保留原始精度，二进制列返回字节，SQL NULL 返回 Kotlin `null`。MySQL 的 `BOOL` 是 `TINYINT` 别名，应用可按自己的字段语义转换。
- `execute` 返回影响行数和可空的无符号生成键。服务器错误保留错误码和 SQLSTATE，`MysqlServerException.isDuplicateKey` 可判断重复键。带参数的语句使用服务端预编译，支持空值、字符串、二进制、布尔和 Kotlin 数字类型。无参数的执行语句使用文本协议，兼容事务控制和部分 DDL。
- 连接池支持获取连接时限、空闲回收和最长使用时间。驱动 I/O 在线程池运行，连接和读写都受驱动超时限制。查询有行数和结果字节上限。

Native 运行时需要为相应架构提供 MariaDB Connector/C 3.x（3.3 或更新），可通过 `nativeLibraryPath` 指定动态库的绝对路径。需要单独分发认证插件时设置 `nativePluginDirectory`。iOS 和 OpenHarmony 由消费应用按平台规则提供可加载的 Connector/C 产物。模块构建不需要安装 Connector/C SDK，也不打包平台驱动二进制。

TLS 默认校验服务端身份，可通过 `caFile` 提供 CA。只有在明确选择 `REQUIRED` 时才接受仅加密而未校验身份的连接。

Windows Native 和桌面 JVM 的集成测试读取 `RACHEL_MYSQL_TEST_HOST`、`RACHEL_MYSQL_TEST_PORT`、`RACHEL_MYSQL_TEST_USER`、`RACHEL_MYSQL_TEST_PASSWORD`，并固定在 `rachel_test` 的只读事务中查询 `test` 表。Windows Native 另可通过 `RACHEL_MYSQL_TEST_LIBRARY`、`RACHEL_MYSQL_TEST_PLUGINS` 指定测试驱动与插件路径。
