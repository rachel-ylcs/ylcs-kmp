# Redis Client

`:ylcs-module:cs:redis-client` 提供单机 Redis 的 RESP2 TCP 客户端。JVM、Android、iOS、桌面 Native、OpenHarmony 以及 Node.js 下的 JS 和 Wasm JS 使用同一套接口。普通浏览器调用 `connect` 会收到 `RedisUnsupportedPlatformException`。

```kotlin
val redis = RedisClient.connect(RedisClientOptions(host = "127.0.0.1"))
try {
    redis.set("session:example", "42", ttl = 5.minutes)
    val value = redis.get("session:example")
    val replies = redis.pipeline {
        set("session:example", "43")
        get("session:example")
        del("session:example")
    }
} finally {
    redis.close()
}
```

连接池按需建连并复用最近归还的连接，启动时按 `minIdleConnections` 预热。排队数、获取连接时间、建连时间、命令时间和请求体积都可以配置。无凭据时启动只建立 TCP 连接，提供密码时每条新连接都先进行 `AUTH`。普通 `SET` 和 pipeline 的 TTL 使用毫秒精度，`setEx` 使用整秒。二进制键值使用 `ByteArray`，传入的数组在调用完成前应保持内容稳定。

Windows Native 使用 Ktor 建连和等待 socket 就绪，在请求协程内调用非阻塞 Winsock 收发。其他目标使用 Ktor 的读写 channel。

Pipeline 返回顺序与提交顺序一致，单条命令失败以 `RedisReply.Error` 返回。命令发送后发生超时或断连时，服务端可能已经执行操作。客户端会淘汰该连接，调用方可按业务语义决定是否重试。

Windows Native 测试通过 `./gradlew :ylcs-module:cs:redis-client:windowsTest` 运行。设置 `RACHEL_REDIS_TEST_PORT` 后会同时执行真实 Redis 集成测试，主机默认是 `127.0.0.1`，可用 `RACHEL_REDIS_TEST_HOST` 和 `RACHEL_REDIS_TEST_PASSWORD` 指定主机和密码。
